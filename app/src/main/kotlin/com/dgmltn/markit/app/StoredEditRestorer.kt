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

/** The screen a launch restores, and the document in it that was exported, if any. */
internal class Restored(val state: ScreenState, val exported: EditorDocument? = null)

/** Brings back the edit stored in [documents] when the editor launches. */
internal class StoredEditRestorer(
    private val documents: DocumentWriter,
    private val source: ImageSource,
    private val access: PhotoAccess,
    private val swatches: suspend () -> List<ArgbColor>,
) {
    /**
     * An exported edit is restored clean, so Close leaves it without asking. A fresh launch skips
     * an edit that was exported and not changed since, and picks a new photo instead. A stored
     * photo that is gone or no longer allowed is forgotten, and a fresh launch then picks a new
     * one; any other read failure keeps the edit for the next launch.
     */
    suspend fun restore(freshLaunch: Boolean): Restored {
        val stored = documents.load()
        return when {
            stored == null -> Restored(ScreenState.Picking)
            freshLaunch && stored.exported -> {
                forget(stored.document.source)
                Restored(ScreenState.Picking)
            }
            else -> reopen(stored, freshLaunch)
        }
    }

    private suspend fun reopen(stored: StoredEdit, freshLaunch: Boolean): Restored {
        val ref = stored.document.source
        return try {
            val image = source.load(ref)
            val clean = if (stored.exported) stored.document else blankDocument(ref, image)
            Restored(
                ScreenState.Editing(
                    initialEditorState(stored.document, image.fullSize, clean, swatches()),
                    image,
                ),
                exported = stored.document.takeIf { stored.exported },
            )
        } catch (e: ImageUnreadableException) {
            log.w(e) { "The stored edit's photo can no longer be opened" }
            if (e.permanent) forget(ref)
            Restored(
                when {
                    !e.permanent -> ScreenState.Unreadable(ref, keepsEdit = true)
                    freshLaunch -> ScreenState.Picking
                    else -> ScreenState.Unreadable(ref)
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
