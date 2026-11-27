package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.CropBox
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class CropHistoryTest : EditorTestBase() {
    private val full = ImageTransform.full(imageSize)
    private val noPan = Point(0f, 0f)

    /** The box left by dragging the top-left corner from (0, 0) to (300, 300). */
    private val shrunkBox = CropBox(Point(650f, 550f), 700f, 500f)

    private val EditorState.session: CropSession
        get() = checkNotNull(crop)

    private val EditorState.committed: ImageTransform
        get() = history.present.transform

    private fun EditorState.steps(): Int = history.past.size

    @Test
    fun aFinishedFrameDragIsOneStepThatUndoAndRedoFollow() {
        val start = initial(Tool.Crop)

        val dragged = start.drag(Point(0f, 0f), Point(300f, 300f))
        val undone = dragged.apply(EditorIntent.Undo)
        val redone = undone.apply(EditorIntent.Redo)

        assertTrue(dragged.history.canUndo)
        assertEquals(start.steps() + 1, dragged.steps())
        assertEquals(shrunkBox, dragged.committed.crop)
        assertEquals(dragged.committed, dragged.session.transform)
        assertEquals(full, undone.committed)
        assertEquals(full, undone.session.transform)
        assertEquals(dragged.committed, redone.committed)
        assertEquals(dragged.committed, redone.session.transform)
    }

    @Test
    fun aDragInFlightLeavesHistoryAlone() {
        val start = initial(Tool.Crop)

        val moving =
            start.apply(
                EditorIntent.DragStart(Point(0f, 0f)),
                EditorIntent.DragMove(Point(300f, 300f)),
            )

        assertEquals(start.history, moving.history)
        assertEquals(shrunkBox, moving.session.transform.crop)
    }

    @Test
    fun settlingTheCropCommitsADragInFlightAsOneStep() {
        val start = initial(Tool.Crop)
        val moving =
            start.apply(
                EditorIntent.DragStart(Point(0f, 0f)),
                EditorIntent.DragMove(Point(300f, 300f)),
            )

        val settled = moving.apply(EditorIntent.SettleCrop)

        assertNull(settled.gesture)
        assertEquals(start.steps() + 1, settled.steps())
        assertEquals(shrunkBox, settled.committed.crop)
    }

    @Test
    fun settlingTheCropWithNothingInFlightAddsNoStep() {
        val start = initial(Tool.Crop)

        val settled = start.apply(EditorIntent.SettleCrop)

        assertEquals(start.history, settled.history)
        assertEquals(start.crop, settled.crop)
    }

    @Test
    fun aWholeTwoFingerGestureIsOneStep() {
        val start = initial(Tool.Crop)

        val pinching =
            start.apply(
                EditorIntent.Pinch(1.5f, 0f, noPan),
                EditorIntent.Pinch(1.2f, 10f, noPan),
                EditorIntent.Pinch(1f, 0f, Point(20f, -10f)),
            )
        val pinched = pinching.apply(EditorIntent.PinchEnd)

        assertEquals(start.history, pinching.history)
        assertEquals(start.steps() + 1, pinched.steps())
        assertEquals(pinching.session.transform, pinched.committed)
        assertEquals(full, pinched.apply(EditorIntent.Undo).session.transform)
    }

    @Test
    fun eachTrayActionIsOneStep() {
        val start = initial(Tool.Crop)

        val rotated = start.apply(EditorIntent.CropRotate)
        val flipped = rotated.apply(EditorIntent.CropFlip)
        val squared = flipped.apply(EditorIntent.CropSetAspect(CropAspect.Square))
        val reset = squared.apply(EditorIntent.CropReset)

        assertEquals(start.steps() + 1, rotated.steps())
        assertEquals(start.steps() + 2, flipped.steps())
        assertEquals(start.steps() + 3, squared.steps())
        assertEquals(start.steps() + 4, reset.steps())
        assertEquals(rotated.session.transform, rotated.committed)
        assertTrue(flipped.committed.flipH)
        assertEquals(squared.session.transform, squared.committed)
        assertEquals(full, reset.committed)
    }

    @Test
    fun resetOnAnUncroppedPhotoAddsNoStepAndKeepsRedo() {
        val withRedo = initial(Tool.Crop).apply(EditorIntent.CropRotate, EditorIntent.Undo)

        val reset = withRedo.apply(EditorIntent.CropReset)

        assertTrue(withRedo.history.canRedo)
        assertEquals(withRedo.history, reset.history)
    }

    @Test
    fun anAspectThatKeepsTheBoxAddsNoStepAndKeepsRedo() {
        val withRedo =
            initial(Tool.Crop)
                .apply(EditorIntent.CropSetAspect(CropAspect.Square), EditorIntent.CropRotate)
                .apply(EditorIntent.Undo)

        val square = withRedo.apply(EditorIntent.CropSetAspect(CropAspect.Square))
        val free = withRedo.apply(EditorIntent.CropSetAspect(CropAspect.Free))

        assertTrue(withRedo.history.canRedo)
        assertEquals(withRedo.history, square.history)
        assertEquals(withRedo.history, free.history)
        assertEquals(CropAspect.Free, free.session.aspect)
    }

    @Test
    fun aDragEndingWhereItBeganAddsNoStep() {
        val free = initial(Tool.Crop)
        val locked = free.apply(EditorIntent.CropSetAspect(CropAspect.FourThree))

        val freeDrag = free.drag(Point(0f, 0f), Point(300f, 300f), Point(0f, 0f))
        val lockedDrag = locked.drag(Point(1000f, 775f), Point(800f, 600f), Point(1000f, 775f))

        assertEquals(free.history, freeDrag.history)
        assertEquals(locked.history, lockedDrag.history)
        assertEquals(locked.committed, lockedDrag.session.transform)
    }

    @Test
    fun aCancelledDragAddsNoStep() {
        val start = initial(Tool.Crop)

        val cancelled =
            start.apply(
                EditorIntent.DragStart(Point(0f, 0f)),
                EditorIntent.DragMove(Point(300f, 300f)),
                EditorIntent.DragCancel,
            )

        assertEquals(start.history, cancelled.history)
        assertEquals(full, cancelled.session.transform)
    }

    @Test
    fun undoWhileCroppingGoesBackPastTheCropsIntoEarlierMarks() {
        val blank = initial(Tool.Pen, document(marks = emptyList()))
        val drawn = blank.drag(Point(100f, 100f), Point(200f, 200f))
        val cropped =
            drawn
                .apply(EditorIntent.SelectTool(Tool.Crop), EditorIntent.CropRotate)
                .drag(Point(0f, 0f), Point(100f, 100f))

        val pastCrops = cropped.apply(EditorIntent.Undo, EditorIntent.Undo)
        val pastStroke = pastCrops.apply(EditorIntent.Undo)
        val backToCrop = pastStroke.apply(EditorIntent.Redo, EditorIntent.Redo)

        assertEquals(drawn.history.present, pastCrops.history.present)
        assertEquals(full, pastCrops.session.transform)
        assertEquals(blank.history.present, pastStroke.history.present)
        assertEquals(full, pastStroke.session.transform)
        assertEquals(Tool.Crop, pastStroke.tool)
        assertEquals(90f, backToCrop.session.transform.rotationDegrees)
        assertEquals(backToCrop.committed, backToCrop.session.transform)
    }

    @Test
    fun anUndoneRotateKeepsALockedAspectAsItsTurnedTwin() {
        val turned =
            initial(Tool.Crop)
                .apply(EditorIntent.CropSetAspect(CropAspect.FourThree), EditorIntent.CropRotate)

        val undone = turned.apply(EditorIntent.Undo)
        val redone = undone.apply(EditorIntent.Redo)

        assertEquals(CropAspect.ThreeFour, turned.session.aspect)
        assertEquals(CropAspect.FourThree, undone.session.aspect)
        assertEquals(CropAspect.ThreeFour, redone.session.aspect)
    }

    @Test
    fun undoDuringAFrameDragEndsTheDragAndUndoesTheLastStep() {
        val cropped = initial(Tool.Crop).drag(Point(0f, 0f), Point(300f, 300f))
        val dragging =
            cropped.apply(
                EditorIntent.DragStart(Point(1000f, 800f)),
                EditorIntent.DragMove(Point(900f, 700f)),
            )

        val undone = reduce(dragging, EditorIntent.Undo)
        val after = undone.apply(EditorIntent.DragMove(Point(800f, 600f)), EditorIntent.DragEnd)

        assertNull(undone.gesture)
        assertEquals(full, undone.session.transform)
        assertEquals(full, after.session.transform)
        assertEquals(undone.history, after.history)
        assertTrue(after.history.canRedo)
    }

    @Test
    fun aDragEndingWhereItBeganKeepsRedo() {
        val withRedo =
            initial(Tool.Crop).drag(Point(0f, 0f), Point(300f, 300f)).apply(EditorIntent.Undo)

        val dragged = withRedo.drag(Point(0f, 0f), Point(300f, 300f), Point(0f, 0f))

        assertTrue(withRedo.history.canRedo)
        assertEquals(withRedo.history, dragged.history)
    }

    @Test
    fun anAspectIsKeptAfterUndoWhileTheBoxStillHasItsRatio() {
        val square =
            initial(Tool.Crop)
                .apply(EditorIntent.CropSetAspect(CropAspect.Square))
                .drag(Point(900f, 800f), Point(800f, 700f))

        val undone = square.apply(EditorIntent.Undo)

        assertEquals(CropAspect.Square, undone.session.aspect)
        assertEquals(800f, undone.session.transform.crop.width)
    }

    @Test
    fun anAspectBecomesFreeAfterUndoWhenTheBoxLosesItsRatio() {
        val square = initial(Tool.Crop).apply(EditorIntent.CropSetAspect(CropAspect.Square))

        val undone = square.apply(EditorIntent.Undo)

        assertEquals(CropAspect.Square, square.session.aspect)
        assertEquals(CropAspect.Free, undone.session.aspect)
        assertEquals(full, undone.session.transform)
    }

    @Test
    fun changingToolMidDragCommitsWhatTheFrameShows() {
        val start = initial(Tool.Crop)

        val left =
            start.apply(
                EditorIntent.DragStart(Point(0f, 0f)),
                EditorIntent.DragMove(Point(300f, 300f)),
                EditorIntent.SelectTool(Tool.Pen),
            )

        assertEquals(start.steps() + 1, left.steps())
        assertEquals(shrunkBox, left.committed.crop)
        assertEquals(Tool.Pen, left.tool)
        assertNull(left.crop)
        assertNull(left.gesture)
    }

    @Test
    fun changingToolMidPinchCommitsWhatTheFrameShows() {
        val start = initial(Tool.Crop)
        val pinching = start.apply(EditorIntent.Pinch(2f, 0f, noPan))

        val left = pinching.apply(EditorIntent.SelectTool(Tool.Arrow))

        assertEquals(start.steps() + 1, left.steps())
        assertEquals(pinching.session.transform, left.committed)
    }

    @Test
    fun changingToolAfterCroppingKeepsTheCropAndAddsNoStep() {
        val cropped = initial(Tool.Crop).drag(Point(0f, 0f), Point(300f, 300f))

        val left = cropped.apply(EditorIntent.SelectTool(Tool.Pen))

        assertEquals(cropped.history, left.history)
        assertEquals(shrunkBox, left.document.transform.crop)
    }

    @Test
    fun aCropEditResetsTheShareState() {
        val exported = initial(Tool.Crop).copy(share = ShareState(export = ActionStatus.Done))

        val rotated = exported.apply(EditorIntent.CropRotate)
        val dragged = exported.drag(Point(0f, 0f), Point(300f, 300f))
        val unchanged = exported.apply(EditorIntent.CropReset)

        assertEquals(ShareState(), rotated.share)
        assertEquals(ShareState(), dragged.share)
        assertEquals(ActionStatus.Done, unchanged.share.export)
        assertFalse(unchanged.history.canUndo)
    }
}
