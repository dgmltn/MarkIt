package com.dgmltn.markit.app

import co.touchlab.kermit.Logger
import com.dgmltn.markit.data.redacted
import com.dgmltn.markit.domain.editor.ActionStatus
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.EditorState
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.ports.Clipboard
import com.dgmltn.markit.domain.ports.ExportFailedException
import com.dgmltn.markit.domain.ports.ExportedImage
import com.dgmltn.markit.domain.ports.ImageExporter
import com.dgmltn.markit.domain.ports.ImageSaver
import com.dgmltn.markit.domain.ports.ImageSharer
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import com.dgmltn.markit.domain.ports.SavedUri
import java.io.IOException
import kotlin.coroutines.cancellation.CancellationException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch

private val FeedbackDuration = 2.seconds
private val log = Logger.withTag("ShareActions")

/**
 * Runs the share sheet's export, share, save and copy in [scope], reporting each result back
 * through [dispatch]. One export serves every action on a document, and a document is saved to the
 * photo library at most once; any change to the document drops both.
 */
class ShareActions(
    private val exporter: ImageExporter,
    private val saver: ImageSaver,
    private val sharer: ImageSharer,
    private val clipboard: Clipboard,
    private val scope: CoroutineScope,
    private val dispatch: (EditorIntent) -> Unit,
) {
    private data class Export(
        val document: EditorDocument,
        val image: ExportedImage,
        val saved: SavedUri? = null,
    )

    private var export: Export? = null
    private var exportJob: Job? = null
    private var saveJob: Job? = null
    private var saveFeedback: Job? = null
    private var copyFeedback: Job? = null

    /** Starts whatever [intent] asks for, once [editor] has taken it in. */
    fun onReduced(intent: EditorIntent, editor: EditorState) {
        when (intent) {
            EditorIntent.OpenShare,
            EditorIntent.RetryExport -> startExport(editor)
            EditorIntent.SaveToPhotos -> save(editor)
            EditorIntent.CopyImage -> copy(editor)
            is EditorIntent.SaveFinished ->
                if (intent.ok) saveFeedback = endLater(saveFeedback, EditorIntent.SaveFeedbackEnded)
            is EditorIntent.CopyFinished ->
                if (intent.ok) copyFeedback = endLater(copyFeedback, EditorIntent.CopyFeedbackEnded)
            else -> Unit
        }
    }

    init {
        scope.launch { sharer.targetsChosen.collect { dispatch(EditorIntent.ShareTargetChosen) } }
    }

    /** The document last handed to the share sheet, while nothing has changed since. */
    var sharedDocument: EditorDocument? = null
        private set

    /** Opens the system share sheet with [editor]'s export; false when there is none yet. */
    fun share(editor: EditorState): Boolean {
        val current = exportOf(editor) ?: return false
        sharer.share(current.image)
        sharedDocument = current.document
        return true
    }

    /** Forgets the export and any save of it; a render or save still running reports nothing. */
    fun documentChanged() {
        exportJob?.cancel()
        exportJob = null
        saveJob = null
        export = null
        sharedDocument = null
    }

    private fun startExport(editor: EditorState) {
        when {
            editor.share.export != ActionStatus.Working -> Unit
            exportOf(editor) != null -> dispatch(EditorIntent.ExportFinished(true))
            exportJob?.isActive != true -> exportJob = launchExport(editor.history.present)
        }
    }

    private fun launchExport(document: EditorDocument): Job = scope.launch {
        val rendered = exporter.rendered(document)
        ensureActive()
        rendered.image?.let { export = Export(document, it) }
        dispatch(rendered.finished)
    }

    private fun save(editor: EditorState) {
        val current = exportOf(editor)
        when {
            editor.share.save != ActionStatus.Working -> Unit
            current == null -> dispatch(EditorIntent.SaveFinished(false))
            current.saved != null -> dispatch(EditorIntent.SaveFinished(true))
            saveJob?.isActive != true -> saveJob = launchSave(current)
        }
    }

    /** A save that finishes after the document changed reports nothing. */
    private fun launchSave(current: Export): Job = scope.launch {
        val saved = saver.saveOrNull(current.image)
        if (export == current) {
            if (saved != null) export = current.copy(saved = saved)
            dispatch(EditorIntent.SaveFinished(saved != null))
        }
    }

    /** With no export of [editor]'s document the copy fails. */
    private fun copy(editor: EditorState) {
        if (editor.share.copy != ActionStatus.Working) return
        val image = exportOf(editor)?.image
        dispatch(EditorIntent.CopyFinished(image != null && clipboard.copied(image)))
    }

    private fun exportOf(editor: EditorState): Export? = export?.takeIf {
        it.document == editor.history.present
    }

    /** Sends [ended] after [FeedbackDuration], replacing the [pending] one. */
    private fun endLater(pending: Job?, ended: EditorIntent): Job {
        pending?.cancel()
        return scope.launch {
            delay(FeedbackDuration)
            dispatch(ended)
        }
    }
}

/** [image] is null when the export failed; [finished] reports how it ended. */
private class Rendered(val image: ExportedImage?, val finished: EditorIntent.ExportFinished)

/** Any exception other than cancellation ends the export as failed, so Retry can try again. */
private suspend fun ImageExporter.rendered(document: EditorDocument): Rendered {
    val image = runCatching {
        render(document)
    }
        .getOrElse {
            return failedRender(it)
        }
    return Rendered(image, EditorIntent.ExportFinished(true))
}

/** Cancellation and anything that is not an [Exception], such as an [Error], go on. */
private fun failedRender(failure: Throwable): Rendered =
    when (failure) {
        is CancellationException,
        !is Exception -> throw failure
        is ExportFailedException -> {
            log.e(failure) { "Could not export the photo" }
            Rendered(null, EditorIntent.ExportFinished(false))
        }
        is ImageUnreadableException -> {
            log.w(failure) { "The photo could not be read for export" }
            Rendered(null, EditorIntent.ExportFinished(false, sourceUnreadable = failure.permanent))
        }
        else -> {
            log.e(redacted(failure)) { "The export failed unexpectedly" }
            Rendered(null, EditorIntent.ExportFinished(false))
        }
    }

/** Below API 29 a missing storage permission can surface as a [SecurityException]. */
private suspend fun ImageSaver.saveOrNull(image: ExportedImage): SavedUri? =
    try {
        saveToGallery(image)
    } catch (e: IOException) {
        log.e(e) { "Could not save the photo" }
        null
    } catch (e: SecurityException) {
        log.e(e) { "Not allowed to save the photo" }
        null
    }

private fun Clipboard.copied(image: ExportedImage): Boolean =
    try {
        copy(image)
        true
    } catch (e: SecurityException) {
        log.e(e) { "Could not copy the photo" }
        false
    } catch (e: IllegalArgumentException) {
        log.e(e) { "Could not copy the photo" }
        false
    }
