package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.geometry.assertPointEquals
import com.dgmltn.markit.domain.marks.HandleKind
import com.dgmltn.markit.domain.marks.arrowMidpoint
import com.dgmltn.markit.domain.marks.localBounds
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class SelectionReducerTest : EditorTestBase() {
    private val arrowShaft = Point(200f, 150f)
    private val outlineMargin = 8f * pxPerDp

    @Test
    fun deselectClearsTheSelectionAndItsHintAndKeepsTheTool() {
        val selected = reduce(initial(Tool.Pen), EditorIntent.Tap(arrowShaft))
        assertEquals(Hint.Arrow, selected.hint)

        val state = reduce(selected, EditorIntent.Deselect)

        assertNull(state.selection)
        assertNull(state.hint)
        assertEquals(Tool.Arrow, state.tool)
        assertEquals(selected.history, state.history)
    }

    @Test
    fun aRestoredDocumentIsDirtyAgainstTheBlankPhoto() {
        val blank = document(marks = emptyList())

        val state = initialEditorState(document(), imageSize, cleanDocument = blank)

        assertTrue(state.isDirty)
        assertFalse(state.history.canUndo)
    }

    @Test
    fun tappingATextMarkWhileOnPenSelectsItAndSwitchesToText() {
        val state = reduce(initial(Tool.Pen), EditorIntent.Tap(text.transform.translation))

        assertEquals(text.id, state.selection)
        assertEquals(Tool.Text, state.tool)
    }

    @Test
    fun tappingEachKindOfMarkSwitchesToItsOwnTool() {
        val cases =
            listOf(
                squareEdge to Tool.Pen,
                arrowShaft to Tool.Arrow,
                sticker.transform.translation to Tool.Sticker,
            )
        for ((point, tool) in cases) {
            val state = reduce(initial(Tool.Text), EditorIntent.Tap(point))

            assertEquals(tool, state.tool)
            assertNull(state.sheet, "tapping a sticker does not open the picker")
        }
    }

    @Test
    fun tappingEmptyCanvasDeselects() {
        val selected = reduce(initial(), EditorIntent.Tap(squareEdge))

        val state = reduce(selected, EditorIntent.Tap(emptyPoint))

        assertNull(state.selection)
        assertEquals(selected.history, state.history)
    }

    @Test
    fun theFirstSelectionOfEachKindShowsItsHintOnce() {
        val first = reduce(initial(), EditorIntent.Tap(squareEdge))
        assertEquals(Hint.Shape, first.hint)

        val cleared = reduce(first, EditorIntent.Tap(emptyPoint))
        assertNull(cleared.hint)

        val again = reduce(cleared, EditorIntent.Tap(squareEdge))
        assertNull(again.hint)

        val arrowSelected = reduce(again, EditorIntent.Tap(arrowShaft))
        assertEquals(Hint.Arrow, arrowSelected.hint)
        assertEquals(setOf(Hint.Shape, Hint.Arrow), arrowSelected.seenHints)
    }

    @Test
    fun theNextDragStartClearsTheHint() {
        val hinted = reduce(initial(), EditorIntent.Tap(squareEdge))

        assertNull(reduce(hinted, EditorIntent.DragStart(emptyPoint)).hint)
    }

    @Test
    fun draggingTheSelectedBodyMovesItAsOneUndoStep() {
        val selected = reduce(initial(), EditorIntent.Tap(squareEdge))

        val midDrag =
            selected.apply(
                EditorIntent.DragStart(squareEdge),
                EditorIntent.DragMove(squareEdge + Point(30f, 20f)),
            )
        assertEquals(selected.history, midDrag.history)
        assertPointEquals(Point(530f, 420f), midDrag.mark(square).transform.translation)

        val moved = reduce(midDrag, EditorIntent.DragEnd)
        assertPointEquals(Point(530f, 420f), moved.mark(square).transform.translation)
        assertEquals(selected.history.past.size + 1, moved.history.past.size)
        assertEquals(square.id, moved.selection)
        assertEquals(selected.document, reduce(moved, EditorIntent.Undo).document)
    }

    @Test
    fun draggingFromAnUnselectedMarkDrawsInsteadOfMoving() {
        val state = initial(Tool.Pen).drag(squareEdge, squareEdge + Point(0f, 60f))

        assertEquals(square, state.mark(square))
        assertEquals(5, state.document.marks.size)
    }

    @Test
    fun draggingAMarkFarOutsideTheImageClampsItsCentreToTheEdge() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))

        val state =
            selected.drag(
                sticker.transform.translation,
                sticker.transform.translation + Point(5000f, -3000f),
            )

        assertPointEquals(Point(1000f, 0f), state.mark(sticker).transform.translation)
    }

    @Test
    fun draggingTheBottomRightCornerScalesUniformlyAboutTheTopLeftHandle() {
        val selected = reduce(initial(), EditorIntent.Tap(squareEdge))
        val topLeft = selected.handle(HandleKind.TopLeft)
        val contentSpan = square.localBounds(measurer).width
        val doubledOutline = 2f * contentSpan + 2f * outlineMargin
        val target = topLeft + Point(doubledOutline, doubledOutline)

        val state = selected.drag(selected.handle(HandleKind.BottomRight), target)

        val resized = state.mark(square)
        assertEquals(2f, resized.transform.scaleX, 1e-3f)
        assertEquals(2f, resized.transform.scaleY, 1e-3f)
        assertPointEquals(topLeft, state.handle(HandleKind.TopLeft))
        assertPointEquals(target, state.handle(HandleKind.BottomRight))
        assertEquals(selected.history.past.size + 1, state.history.past.size)
    }

    @Test
    fun draggingTheRightEdgeScalesOnlyTheWidth() {
        val selected = reduce(initial(), EditorIntent.Tap(squareEdge))
        val left = selected.handle(HandleKind.Left)
        val contentSpan = square.localBounds(measurer).width
        val target = left + Point(2f * contentSpan + 2f * outlineMargin, 30f)

        val state = selected.drag(selected.handle(HandleKind.Right), target)

        val resized = state.mark(square)
        assertEquals(2f, resized.transform.scaleX, 1e-3f)
        assertEquals(1f, resized.transform.scaleY)
        assertPointEquals(left, state.handle(HandleKind.Left))
    }

    @Test
    fun draggingTheRotateHandleTurnsTheMarkToFaceIt() {
        val selected = reduce(initial(), EditorIntent.Tap(squareEdge))
        val centre = square.transform.translation
        val rotate = selected.handle(HandleKind.Rotate)
        val reach = centre.distanceTo(rotate)

        val state = selected.drag(rotate, centre + Point(reach, 0f))

        assertEquals(90f, state.mark(square).transform.rotationDegrees, 1e-2f)
        assertPointEquals(centre, state.mark(square).transform.translation)
    }

    @Test
    fun shrinkingAStickerToNothingStopsAt24DpOnScreen() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))

        val state =
            selected.drag(
                selected.handle(HandleKind.BottomRight),
                selected.handle(HandleKind.TopLeft) - Point(50f, 50f),
            )

        val shrunk = state.mark(sticker)
        assertEquals(24f, shrunk.size * shrunk.transform.scaleX / pxPerDp, 1e-3f)
        assertEquals(shrunk.transform.scaleX, shrunk.transform.scaleY)
    }

    @Test
    fun growingAMarkStopsAtFourTimesTheLargerImageDimension() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))

        val state =
            selected.apply(EditorIntent.Pinch(1000f, 0f, Point(0f, 0f)), EditorIntent.PinchEnd)

        val grown = state.mark(sticker)
        assertEquals(4f * 1000f, grown.size * grown.transform.scaleX, 1e-1f)
    }

    @Test
    fun pinchScalesRotatesAndPansTheSelectionAsOneUndoStep() {
        val selected = reduce(initial(), EditorIntent.Tap(squareEdge))

        val midPinch =
            selected.apply(
                EditorIntent.Pinch(2f, 30f, Point(10f, 0f)),
                EditorIntent.Pinch(1.5f, 15f, Point(0f, 5f)),
            )
        assertEquals(selected.history, midPinch.history)

        val state = reduce(midPinch, EditorIntent.PinchEnd)
        val transform = state.mark(square).transform
        assertEquals(3f, transform.scaleX, 1e-3f)
        assertEquals(3f, transform.scaleY, 1e-3f)
        assertEquals(45f, transform.rotationDegrees, 1e-3f)
        assertPointEquals(Point(510f, 405f), transform.translation)
        assertEquals(selected.history.past.size + 1, state.history.past.size)
    }

    @Test
    fun pinchTwistsAMarkTheWayTheFingersTurnOnAFlippedPicture() {
        val flipped = document(transform = ImageTransform.full(imageSize).copy(flipH = true))
        val selected = reduce(initial(document = flipped), EditorIntent.Tap(squareEdge))

        val state =
            selected.apply(EditorIntent.Pinch(1f, 30f, Point(0f, 0f)), EditorIntent.PinchEnd)

        assertEquals(-30f, state.mark(square).transform.rotationDegrees, 1e-3f)
    }

    @Test
    fun twistingAStrokeSmallerThan24DpKeepsItsSize() {
        val tick =
            square.copy(
                id = MarkId("tick"),
                points = listOf(Point(-10f, 0f), Point(10f, 0f)),
                width = 4f,
                transform = Transform2D(Point(500f, 650f)),
            )
        val selected =
            reduce(initial(document = document(listOf(tick))), EditorIntent.Tap(Point(500f, 650f)))

        val state =
            selected.apply(EditorIntent.Pinch(1f, 30f, Point(5f, 0f)), EditorIntent.PinchEnd)

        val twisted = state.mark(tick).transform
        assertEquals(1f, twisted.scaleX, 1e-4f)
        assertEquals(1f, twisted.scaleY, 1e-4f)
        assertEquals(30f, twisted.rotationDegrees, 1e-4f)
    }

    @Test
    fun twistingAnArrowShorterThan24DpKeepsItsLength() {
        val short = arrow.copy(start = Point(600f, 700f), end = Point(620f, 700f), width = 4f)
        val selected =
            reduce(initial(document = document(listOf(short))), EditorIntent.Tap(Point(610f, 700f)))

        val state =
            selected.apply(EditorIntent.Pinch(1f, 30f, Point(0f, 5f)), EditorIntent.PinchEnd)

        val twisted = state.mark(short)
        assertEquals(20f, twisted.start.distanceTo(twisted.end), 1e-3f)
    }

    @Test
    fun pinchScalesAnArrowAboutItsCentre() {
        val selected = reduce(initial(), EditorIntent.Tap(arrowShaft))

        val state = selected.apply(EditorIntent.Pinch(2f, 0f, Point(0f, 0f)), EditorIntent.PinchEnd)

        val pinched = state.mark(arrow)
        assertEquals(400f, pinched.start.distanceTo(pinched.end), 1e-2f)
        assertEquals(150f, pinched.start.y, 1e-2f)
    }

    @Test
    fun pinchDoesNotTouchMarksWhileCropping() {
        val selected = reduce(initial(), EditorIntent.Tap(squareEdge))
        val cropping = selected.copy(crop = CropSession(selected.document.transform))

        val state =
            cropping.apply(EditorIntent.Pinch(2f, 30f, Point(10f, 0f)), EditorIntent.PinchEnd)

        assertEquals(cropping.document.marks, state.document.marks)
    }

    @Test
    fun draggingAnArrowEndHandleMovesOnlyThatEnd() {
        val selected = reduce(initial(), EditorIntent.Tap(arrowShaft))

        val state = selected.drag(arrow.end, Point(300f, 250f))

        val moved = state.mark(arrow)
        assertEquals(arrow.start, moved.start)
        assertPointEquals(Point(300f, 250f), moved.end)
    }

    @Test
    fun doubleTappingAShownBendHandleOnAStraightArrowHidesItWithoutAStep() {
        val shown =
            initial()
                .apply(
                    EditorIntent.Tap(arrowShaft),
                    EditorIntent.CycleEndHead,
                    EditorIntent.Undo,
                    EditorIntent.ToggleCurve,
                )
        assertTrue(shown.history.canRedo)
        assertTrue(shown.showsBendHandle())

        val hidden = reduce(shown, EditorIntent.DoubleTap(arrowMidpoint(arrow)))

        assertFalse(hidden.showsBendHandle())
        assertFalse(hidden.curveActive(hidden.mark(arrow)))
        assertEquals(shown.history, hidden.history)
    }

    @Test
    fun undoingABendThatCurveStartedKeepsTheHandleShown() {
        val curving = initial().apply(EditorIntent.Tap(arrowShaft), EditorIntent.ToggleCurve)
        val bent = curving.drag(arrowMidpoint(arrow), Point(200f, 100f))

        val undone = reduce(bent, EditorIntent.Undo)

        assertNull(undone.mark(arrow).bend)
        assertTrue(undone.curveActive(undone.mark(arrow)))
        assertTrue(undone.showsBendHandle())
    }

    @Test
    fun draggingTheBendHandleCurvesTheArrowThroughTheFinger() {
        val curving = initial().apply(EditorIntent.Tap(arrowShaft), EditorIntent.ToggleCurve)
        assertTrue(curving.showBend)

        val bent = curving.drag(curving.handle(HandleKind.ArrowBend), Point(200f, 100f))
        assertPointEquals(Point(200f, 100f), arrowMidpoint(bent.mark(arrow)))

        val straightened = reduce(bent, EditorIntent.DoubleTap(Point(200f, 100f)))
        assertNull(straightened.mark(arrow).bend)
        assertEquals(bent.history.past.size + 1, straightened.history.past.size)
    }

    @Test
    fun aBentArrowShowsItsBendHandleAndAnActiveCurveWithCurveOff() {
        val bentArrow = arrow.copy(bend = Point(200f, 50f))
        val state =
            initial(document = document(marks = listOf(bentArrow)))
                .apply(EditorIntent.Tap(arrowMidpoint(bentArrow)))
        assertFalse(state.showBend)

        assertTrue(state.curveActive(state.mark(bentArrow)))
        assertPointEquals(arrowMidpoint(bentArrow), state.handle(HandleKind.ArrowBend))
        assertFalse(state.curveActive(arrow))
    }

    @Test
    fun curveOnABentArrowStraightensItAsOneUndoStep() {
        val bentArrow = arrow.copy(bend = Point(200f, 50f))
        val selected =
            initial(document = document(marks = listOf(bentArrow)))
                .apply(EditorIntent.Tap(arrowMidpoint(bentArrow)))

        val straight = reduce(selected, EditorIntent.ToggleCurve)

        assertNull(straight.mark(bentArrow).bend)
        assertEquals(selected.history.past.size + 1, straight.history.past.size)
        assertFalse(straight.curveActive(straight.mark(bentArrow)))
        assertFalse(straight.showsBendHandle())

        val undone = reduce(straight, EditorIntent.Undo)

        assertEquals(bentArrow.bend, undone.mark(bentArrow).bend)
        assertTrue(undone.curveActive(undone.mark(bentArrow)))
        assertTrue(undone.showsBendHandle())
    }

    @Test
    fun curveOnAStraightArrowShowsAndHidesTheBendHandleWithoutAStep() {
        val selected = reduce(initial(), EditorIntent.Tap(arrowShaft))
        assertFalse(selected.curveActive(selected.mark(arrow)))
        assertFalse(selected.showsBendHandle())

        val shown = reduce(selected, EditorIntent.ToggleCurve)

        assertTrue(shown.curveActive(shown.mark(arrow)))
        assertTrue(shown.showsBendHandle())
        assertEquals(selected.history, shown.history)

        val hidden = reduce(shown, EditorIntent.ToggleCurve)

        assertFalse(hidden.curveActive(hidden.mark(arrow)))
        assertFalse(hidden.showsBendHandle())
        assertEquals(selected.history, hidden.history)
    }

    @Test
    fun anotherArrowSelectedShowsItsOwnCurveState() {
        val straightArrow =
            arrow.copy(id = MarkId("straight"), start = Point(600f, 700f), end = Point(900f, 700f))
        val bentArrow =
            arrow.copy(
                id = MarkId("bent"),
                start = Point(600f, 100f),
                end = Point(900f, 100f),
                bend = Point(750f, 20f),
            )
        val curving =
            initial(document = document(marks = listOf(arrow, straightArrow, bentArrow)))
                .apply(EditorIntent.Tap(arrowShaft), EditorIntent.ToggleCurve)
        assertTrue(curving.showsBendHandle())

        val other = reduce(curving, EditorIntent.Tap(Point(750f, 700f)))
        assertEquals(straightArrow.id, other.selection)
        assertFalse(other.curveActive(other.mark(straightArrow)))
        assertFalse(other.showsBendHandle())

        val bent = reduce(curving, EditorIntent.Tap(arrowMidpoint(bentArrow)))
        assertEquals(bentArrow.id, bent.selection)
        assertTrue(bent.curveActive(bent.mark(bentArrow)))
        assertTrue(bent.showsBendHandle())

        val again = curving.apply(EditorIntent.Deselect, EditorIntent.Tap(arrowShaft))
        assertFalse(again.curveActive(again.mark(arrow)))
        assertFalse(again.showsBendHandle())
    }

    @Test
    fun curveWithNoArrowSelectedChangesNothing() {
        val arrowTool = initial(Tool.Arrow)
        val squareSelected = reduce(initial(), EditorIntent.Tap(squareEdge))

        assertEquals(arrowTool, reduce(arrowTool, EditorIntent.ToggleCurve))
        assertEquals(squareSelected, reduce(squareSelected, EditorIntent.ToggleCurve))
    }

    @Test
    fun cycleEndHeadGoesThroughEveryHeadBackToFilled() {
        var state = reduce(initial(), EditorIntent.Tap(arrowShaft))
        val heads =
            List(5) {
                state = reduce(state, EditorIntent.CycleEndHead)
                state.mark(arrow).head
            }

        assertEquals(
            listOf(
                ArrowHead.Open,
                ArrowHead.FilledReversed,
                ArrowHead.OpenReversed,
                ArrowHead.None,
                ArrowHead.Filled,
            ),
            heads,
        )
    }

    @Test
    fun cycleStartHeadStartsFromNoneAndLeavesTheEndAlone() {
        var state = reduce(initial(), EditorIntent.Tap(arrowShaft))
        assertEquals(ArrowHead.None, state.mark(arrow).startHead)
        val heads =
            List(5) {
                state = reduce(state, EditorIntent.CycleStartHead)
                state.mark(arrow).startHead
            }

        assertEquals(
            listOf(
                ArrowHead.Filled,
                ArrowHead.Open,
                ArrowHead.FilledReversed,
                ArrowHead.OpenReversed,
                ArrowHead.None,
            ),
            heads,
        )
        assertEquals(ArrowHead.Filled, state.mark(arrow).head)
    }

    @Test
    fun cyclingTheCoverFillsARoughlyClosedStroke() {
        val selected = reduce(initial(), EditorIntent.Tap(squareEdge))
        assertTrue(selected.canCover)

        val state = reduce(selected, EditorIntent.CycleCover)

        assertTrue(state.mark(square).fill)
    }

    @Test
    fun cyclingTheCoverIgnoresAnOpenStroke() {
        val drawn = initial().drag(Point(100f, 500f), Point(200f, 500f), Point(300f, 500f))
        val selected = reduce(drawn, EditorIntent.Tap(Point(200f, 500f)))
        assertIs<StrokeMark>(selected.mark(checkNotNull(selected.selection)))
        assertFalse(selected.canCover)

        val state = reduce(selected, EditorIntent.CycleCover)

        assertEquals(selected.history, state.history)
    }

    @Test
    fun duplicateAddsAnOffsetCopyAndSelectsIt() {
        val selected = reduce(initial(), EditorIntent.Tap(squareEdge))

        val state = reduce(selected, EditorIntent.Duplicate)

        val copy = assertIs<StrokeMark>(state.document.marks.last())
        assertEquals(state.selection, copy.id)
        assertEquals(square.points, copy.points)
        assertPointEquals(Point(532f, 432f), copy.transform.translation)
        assertEquals(selected.history.past.size + 1, state.history.past.size)
    }

    @Test
    fun duplicateOffsetsEveryPointOfAnArrow() {
        val state = initial().apply(EditorIntent.Tap(arrowShaft), EditorIntent.Duplicate)

        val copy = assertIs<ArrowMark>(state.document.marks.last())
        assertPointEquals(arrow.start + Point(32f, 32f), copy.start)
        assertPointEquals(arrow.end + Point(32f, 32f), copy.end)
    }

    @Test
    fun bringToFrontMovesTheMarkToTheTop() {
        val state = initial().apply(EditorIntent.Tap(squareEdge), EditorIntent.BringToFront)

        assertEquals(listOf(arrow, text, sticker, square), state.document.marks)
    }

    @Test
    fun deleteRemovesTheMarkAndClearsTheSelection() {
        val state = initial().apply(EditorIntent.Tap(arrowShaft), EditorIntent.Delete)

        assertEquals(listOf(square, text, sticker), state.document.marks)
        assertNull(state.selection)
    }

    @Test
    fun flipStickerMirrorsTheSelectedSticker() {
        val state =
            initial()
                .apply(EditorIntent.Tap(sticker.transform.translation), EditorIntent.FlipSticker)

        assertTrue(assertIs<StickerMark>(state.mark(sticker.id)).flipped)
    }

    private fun previewingTheSquareWidth(): EditorState =
        initial().apply(EditorIntent.Tap(squareEdge), EditorIntent.PreviewWidth(14f))

    @Test
    fun aTapOnEmptyCanvasWhileASliderIsHeldDropsThePreview() {
        val previewing = previewingTheSquareWidth()
        assertIs<StyleGesture>(previewing.gesture)

        val state = reduce(previewing, EditorIntent.Tap(emptyPoint))

        assertNull(state.selection)
        assertNull(state.gesture)
        assertEquals(square, state.mark(square))
    }

    @Test
    fun deselectWhileASliderIsHeldDropsThePreview() {
        val state = reduce(previewingTheSquareWidth(), EditorIntent.Deselect)

        assertNull(state.selection)
        assertNull(state.gesture)
        assertEquals(square, state.mark(square))
    }

    @Test
    fun undoWhileASliderIsHeldDropsThePreview() {
        val state = reduce(previewingTheSquareWidth(), EditorIntent.Undo)

        assertNull(state.gesture)
        assertEquals(square, state.mark(square))
    }

    @Test
    fun redoWhileASliderIsHeldDropsThePreview() {
        val committed = initial().apply(EditorIntent.Tap(squareEdge), EditorIntent.SetWidth(14f))
        val previewing = committed.apply(EditorIntent.Undo, EditorIntent.PreviewWidth(20f))
        assertIs<StyleGesture>(previewing.gesture)

        val state = reduce(previewing, EditorIntent.Redo)

        assertNull(state.gesture)
        assertEquals(committed.history.present, state.document)
    }

    @Test
    fun aCanvasDragWhileASliderIsHeldDrawsOverTheCommittedDocument() {
        val previewing = previewingTheSquareWidth()

        val state =
            previewing.drag(
                emptyPoint,
                emptyPoint + Point(-100f, 0f),
                emptyPoint + Point(-200f, 0f),
            )

        assertNull(state.gesture)
        assertEquals(square, state.mark(square))
        assertEquals(5, state.document.marks.size)
    }

    @Test
    fun aTextToolTapOnEmptyCanvasWithAMarkSelectedOnlyDeselects() {
        val selected = reduce(initial(Tool.Text), EditorIntent.Tap(text.transform.translation))

        val state = reduce(selected, EditorIntent.Tap(emptyPoint))

        assertNull(state.selection)
        assertNull(state.editingText)
        assertNull(state.gesture)
        assertEquals(selected.document, state.document)
    }

    @Test
    fun draggingAnArrowFarOutsideTheImageClampsItsCentreToTheEdge() {
        val shaft = Point(200f, 150f)
        val selected = reduce(initial(), EditorIntent.Tap(shaft))

        val state = selected.drag(shaft, shaft + Point(5000f, -3000f))

        assertPointEquals(Point(1000f, 0f), state.mark(arrow).localBounds(measurer).center)
    }
}
