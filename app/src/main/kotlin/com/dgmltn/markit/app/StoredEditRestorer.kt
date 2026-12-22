package com.dgmltn.markit.app

import co.touchlab.kermit.Logger
import com.dgmltn.markit.domain.editor.initialEditorState
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.DecodedImage
import com.dgmltn.markit.domain.ports.ImageSource
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import com.dgmltn.markit.domain.ports.PhotoAccess
import com.dgmltn.markit.domain.ports.StoredEdit

private val log = Logger.withTag("StoredEditRestorer")

/** The screen a launch restores, and the edit in it when that was exported. */
internal class Restored(val state: ScreenState, val exported: StoredEdit? = null)

/** Brings back the edit stored in [documents] when the editor launches. */
internal class StoredEditRestorer(
    private val documents: DocumentWriter,
    private val source: ImageSource,
    private val access: PhotoAccess,
    private val swatches: suspend () -> List<ArgbColor>,
) {
    /**
     * An exported edit is restored clean, so Close leaves it without asking. A fresh launch only
     * offers it, as the last edit, and with [offering] false or its photo unreadable for now picks
     * a new photo and leaves it stored. A stored photo that is gone or no longer allowed is
     * forgotten, and a fresh launch then picks a new one; any other read failure keeps the edit for
     * the next launch.
     */
    suspend fun restore(freshLaunch: Boolean, offering: Boolean = true): Restored {
        val stored = documents.load()
        access.keepOnly(stored?.document?.source)
        return when {
            stored == null -> Restored(ScreenState.Picking)
            freshLaunch && stored.exported && !offering -> Restored(ScreenState.Picking)
            else -> reopen(stored, freshLaunch)
        }
    }

    private suspend fun reopen(stored: StoredEdit, freshLaunch: Boolean): Restored {
        val ref = stored.document.source
        return try {
            val image = source.load(ref)
            val clean = if (stored.exported) stored.document else blankDocument(ref, image)
            val editing =
                ScreenState.Editing(
                    initialEditorState(stored.document, image.fullSize, clean, swatches()),
                    image,
                )
            Restored(
                if (freshLaunch && stored.exported) ScreenState.LastEdit(editing, stored.stamp)
                else editing,
                exported = stored.takeIf { it.exported },
            )
        } catch (e: ImageUnreadableException) {
            log.w(e) { "The stored edit's photo can no longer be opened" }
            if (e.permanent) forget(ref)
            Restored(
                when {
                    freshLaunch && (e.permanent || stored.exported) -> ScreenState.Picking
                    e.permanent -> ScreenState.Unreadable(ref)
                    else -> ScreenState.Unreadable(ref, keepsEdit = true)
                },
            )
        }
    }

    /** Clears the stored edit of [ref] and gives up access to its photo. */
    private fun forget(ref: ImageRef) {
        documents.clear()
        access.release(ref)
    }
}

internal fun blankDocument(ref: ImageRef, image: DecodedImage) =
    EditorDocument(ref, ImageTransform.full(image.fullSize), emptyList())
