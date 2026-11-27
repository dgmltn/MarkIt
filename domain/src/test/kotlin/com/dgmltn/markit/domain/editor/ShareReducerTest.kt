package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.TextMark
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class ShareReducerTest : EditorTestBase() {
    private fun opened(): EditorState = reduce(initial(), EditorIntent.OpenShare)

    private fun exported(): EditorState = reduce(opened(), EditorIntent.ExportFinished(true))

    @Test
    fun openShareOpensTheSheetAndStartsTheExport() {
        val state = opened()

        assertEquals(Sheet.Share, state.sheet)
        assertEquals(ActionStatus.Working, state.share.export)
    }

    @Test
    fun aFinishedExportIsDone() {
        assertEquals(ActionStatus.Done, exported().share.export)
    }

    @Test
    fun aFailedExportCanBeRetried() {
        val failed = reduce(opened(), EditorIntent.ExportFinished(false))
        assertEquals(ActionStatus.Failed, failed.share.export)

        assertEquals(ActionStatus.Working, reduce(failed, EditorIntent.RetryExport).share.export)
    }

    @Test
    fun anExportFailingOnAnUnreadablePhotoSaysSo() {
        val failed = reduce(opened(), EditorIntent.ExportFinished(false, sourceUnreadable = true))

        assertEquals(ActionStatus.Failed, failed.share.export)
        assertTrue(failed.share.sourceUnreadable)
    }

    @Test
    fun anExportFailingForAnotherReasonDoesNotBlameThePhoto() {
        assertFalse(reduce(opened(), EditorIntent.ExportFinished(false)).share.sourceUnreadable)
    }

    @Test
    fun reopeningTheSheetAfterAnUnreadablePhotoTriesAgain() {
        val reopened =
            reduce(opened(), EditorIntent.ExportFinished(false, sourceUnreadable = true))
                .apply(EditorIntent.DismissSheet, EditorIntent.OpenShare)

        assertEquals(ActionStatus.Working, reopened.share.export)
        assertFalse(reopened.share.sourceUnreadable)
    }

    @Test
    fun choosingAShareTargetMarksTheDocumentClean() {
        val dirty = exported().copy(cleanDocument = document(marks = emptyList()))

        assertFalse(reduce(dirty, EditorIntent.ShareTargetChosen).isDirty)
    }

    @Test
    fun aShareTargetChosenWithNoExportLeavesTheDocumentAsItWas() {
        val dirty = opened().copy(cleanDocument = document(marks = emptyList()))

        assertEquals(dirty, reduce(dirty, EditorIntent.ShareTargetChosen))
    }

    @Test
    fun reopeningTheSheetOnAnExportedDocumentKeepsTheExport() {
        val reopened = exported().apply(EditorIntent.DismissSheet, EditorIntent.OpenShare)

        assertEquals(Sheet.Share, reopened.sheet)
        assertEquals(ActionStatus.Done, reopened.share.export)
    }

    @Test
    fun aDocumentChangeResetsTheShareState() {
        val saved =
            exported()
                .apply(
                    EditorIntent.SaveToPhotos,
                    EditorIntent.SaveFinished(true),
                    EditorIntent.DismissSheet,
                )

        val edited = saved.drag(emptyPoint, Point(700f, 700f), Point(600f, 700f))

        assertEquals(ShareState(), edited.share)
    }

    @Test
    fun aSelectionOrToolChangeKeepsTheShareState() {
        val state =
            exported()
                .apply(
                    EditorIntent.DismissSheet,
                    EditorIntent.Tap(squareEdge),
                    EditorIntent.SelectTool(Tool.Arrow),
                )

        assertEquals(ActionStatus.Done, state.share.export)
    }

    @Test
    fun aSuccessfulSaveShowsSavedAndMarksTheDocumentClean() {
        val edited = initial().drag(emptyPoint, Point(700f, 700f), Point(600f, 700f))
        assertTrue(edited.isDirty)
        val saving =
            edited.apply(
                EditorIntent.OpenShare,
                EditorIntent.ExportFinished(true),
                EditorIntent.SaveToPhotos,
            )
        assertEquals(ActionStatus.Working, saving.share.save)
        assertTrue(saving.isDirty)

        val saved = reduce(saving, EditorIntent.SaveFinished(true))

        assertEquals(ActionStatus.Done, saved.share.save)
        assertFalse(saved.isDirty)
        assertEquals(ActionStatus.Idle, reduce(saved, EditorIntent.SaveFeedbackEnded).share.save)
    }

    @Test
    fun aFailedSaveFailsAndLeavesTheDocumentDirty() {
        val edited = initial().drag(emptyPoint, Point(700f, 700f), Point(600f, 700f))

        val state =
            edited.apply(
                EditorIntent.OpenShare,
                EditorIntent.ExportFinished(true),
                EditorIntent.SaveToPhotos,
                EditorIntent.SaveFinished(false),
            )

        assertEquals(ActionStatus.Failed, state.share.save)
        assertTrue(state.isDirty)
    }

    @Test
    fun aSuccessfulCopyShowsCopiedAndMarksTheDocumentClean() {
        val edited = initial().drag(emptyPoint, Point(700f, 700f), Point(600f, 700f))

        val copied =
            edited.apply(
                EditorIntent.OpenShare,
                EditorIntent.ExportFinished(true),
                EditorIntent.CopyImage,
                EditorIntent.CopyFinished(true),
            )

        assertEquals(ActionStatus.Done, copied.share.copy)
        assertFalse(copied.isDirty)
        assertEquals(ActionStatus.Idle, reduce(copied, EditorIntent.CopyFeedbackEnded).share.copy)
    }

    @Test
    fun aFailedCopyFails() {
        val state = exported().apply(EditorIntent.CopyImage, EditorIntent.CopyFinished(false))

        assertEquals(ActionStatus.Failed, state.share.copy)
    }

    @Test
    fun openingTheSystemShareSheetLeavesTheDocumentDirty() {
        val edited = initial().drag(emptyPoint, Point(700f, 700f), Point(600f, 700f))

        val sharing =
            edited.apply(
                EditorIntent.OpenShare,
                EditorIntent.ExportFinished(true),
                EditorIntent.ShareNow,
            )

        assertTrue(sharing.isDirty)
        assertFalse(reduce(sharing, EditorIntent.ShareTargetChosen).isDirty)
    }

    @Test
    fun saveAndCopyWaitForTheExport() {
        val state = opened().apply(EditorIntent.SaveToPhotos, EditorIntent.CopyImage)

        assertEquals(ShareState(export = ActionStatus.Working), state.share)
    }

    @Test
    fun aLateExportResultAfterAnEditIsIgnored() {
        val edited =
            opened()
                .apply(EditorIntent.DismissSheet)
                .drag(
                    emptyPoint,
                    Point(700f, 700f),
                    Point(600f, 700f),
                )

        val state = reduce(edited, EditorIntent.ExportFinished(true))

        assertEquals(ShareState(), state.share)
    }

    @Test
    fun anExportResultKeepsATextEditGoing() {
        val editing =
            opened()
                .apply(EditorIntent.DismissSheet, EditorIntent.SelectTool(Tool.Text))
                .apply(EditorIntent.Tap(emptyPoint))
        val textId = editing.editingText
        checkNotNull(textId)

        val state = reduce(editing, EditorIntent.ExportFinished(true))

        assertEquals(textId, state.editingText)
    }

    @Test
    fun openShareFinishesATextEdit() {
        val editing =
            initial(Tool.Text).apply(EditorIntent.Tap(emptyPoint), EditorIntent.TextChanged("Hey"))

        val state = reduce(editing, EditorIntent.OpenShare)

        assertNull(state.editingText)
        assertEquals("Hey", (state.document.marks.last() as TextMark).text)
        assertEquals(Sheet.Share, state.sheet)
        assertEquals(ActionStatus.Working, state.share.export)
    }
}
