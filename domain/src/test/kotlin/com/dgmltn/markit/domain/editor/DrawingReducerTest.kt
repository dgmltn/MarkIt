package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.assertPointEquals
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.ports.TextMeasurer
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DrawingReducerTest {
    private val imageSize = Size(1000f, 800f)
    private val document =
        EditorDocument(
            source = ImageRef("content://photo"),
            transform = ImageTransform.full(imageSize),
            marks = emptyList(),
        )
    private val measurer = TextMeasurer { text, _, fontSize ->
        Size(text.length * fontSize * 0.6f, fontSize)
    }
    private var nextId = 0

    private fun initial(imagePxPerDp: Float = 2f, tool: Tool = Tool.Pen): EditorState =
        initialEditorState(document, imageSize)
            .let { reduce(it, EditorIntent.ViewportChanged(imagePxPerDp)) }
            .let { reduce(it, EditorIntent.SelectTool(tool)) }

    private fun reduce(state: EditorState, intent: EditorIntent): EditorState =
        reduce(state, intent, measurer) { MarkId("m${nextId++}") }

    private fun EditorState.apply(vararg intents: EditorIntent): EditorState =
        intents.fold(this) { state, intent -> reduce(state, intent) }

    private fun circlePoints(count: Int): List<Point> =
        (0 until count).map {
            val angle = it * 2.0 * Math.PI / count
            Point(500f + 100f * cos(angle).toFloat(), 400f + 100f * sin(angle).toFloat())
        }

    private fun EditorState.drag(points: List<Point>): EditorState {
        var state = reduce(this, EditorIntent.DragStart(points.first()))
        points.drop(1).forEach { state = reduce(state, EditorIntent.DragMove(it)) }
        return reduce(state, EditorIntent.DragEnd)
    }

    @Test
    fun penDragAddsOneRedStrokeAsOneUndoStep() {
        val start = initial(imagePxPerDp = 2f)

        val state = start.drag(circlePoints(12))

        val stroke = assertIs<StrokeMark>(state.document.marks.single())
        assertEquals(Palette.Red, stroke.color)
        assertEquals(8f * 2f, stroke.width)
        assertFalse(stroke.fill)
        assertNull(state.selection)
        assertNull(state.gesture)
        assertEquals(start.history.past.size + 1, state.history.past.size)
        assertEquals(document, reduce(state, EditorIntent.Undo).document)
        assertTrue(state.isDirty)
    }

    @Test
    fun strokePointsAreLocalToTheCentreOfTheirBounds() {
        val stroke = assertIs<StrokeMark>(initial().drag(circlePoints(12)).document.marks.single())

        val minX = stroke.points.minOf { it.x }
        val maxX = stroke.points.maxOf { it.x }
        val minY = stroke.points.minOf { it.y }
        val maxY = stroke.points.maxOf { it.y }
        assertEquals(0f, (minX + maxX) / 2f, 1e-3f)
        assertEquals(0f, (minY + maxY) / 2f, 1e-3f)
        assertPointEquals(Point(500f, 400f), stroke.transform.translation, tolerance = 5f)
        assertPointEquals(Point(600f, 400f), stroke.points.first() + stroke.transform.translation)
    }

    @Test
    fun midDragTheLiveDocumentShowsTheStrokeButHistoryDoesNot() {
        val points = circlePoints(12)
        var state = reduce(initial(), EditorIntent.DragStart(points.first()))
        points.drop(1).forEach { state = reduce(state, EditorIntent.DragMove(it)) }

        assertIs<StrokeMark>(state.document.marks.single())
        assertTrue(state.history.present.marks.isEmpty())
        assertFalse(state.history.canUndo)
    }

    @Test
    fun arrowDragAddsOneYellowFilledArrowBetweenTheDragEnds() {
        val start = Point(100f, 100f)
        val end = Point(300f, 250f)

        val state = initial(tool = Tool.Arrow).drag(listOf(start, Point(200f, 180f), end))

        val arrow = assertIs<ArrowMark>(state.document.marks.single())
        assertEquals(Palette.Yellow, arrow.color)
        assertEquals(start, arrow.start)
        assertEquals(end, arrow.end)
        assertNull(arrow.bend)
        assertEquals(ArrowHead.Filled, arrow.head)
        assertEquals(8f * 2f, arrow.width)
        assertTrue(state.history.canUndo)
    }

    @Test
    fun aTapLikeDragCommitsNothing() {
        for (tool in listOf(Tool.Pen, Tool.Arrow)) {
            val start = initial(tool = tool)

            val state = start.apply(EditorIntent.DragStart(Point(50f, 50f)), EditorIntent.DragEnd)

            assertEquals(start.history, state.history, "history after a $tool tap")
            assertNull(state.gesture)
        }
    }

    @Test
    fun aDragShorterThanFourDpCommitsNothing() {
        val start = initial(imagePxPerDp = 2f)

        val state = start.drag(listOf(Point(50f, 50f), Point(53f, 50f), Point(57.5f, 50f)))

        assertEquals(start.history, state.history)
    }

    @Test
    fun switchingToolsAfterDrawingKeepsTheStroke() {
        val drawn = initial().drag(circlePoints(12))

        val state = reduce(drawn, EditorIntent.SelectTool(Tool.Arrow))

        assertEquals(drawn.document.marks, state.document.marks)
        assertEquals(Tool.Arrow, state.tool)
    }

    @Test
    fun selectingTheStickerToolOpensThePicker() {
        assertEquals(Sheet.StickerPicker, initial(tool = Tool.Sticker).sheet)
    }

    @Test
    fun selectingTheCropToolOpensASessionWithTheCurrentTransform() {
        assertEquals(CropSession(document.transform), initial(tool = Tool.Crop).crop)
    }

    @Test
    fun setColorWithNoSelectionChangesOnlyThePenStyle() {
        val start = initial()

        val state = reduce(start, EditorIntent.SetColor(Palette.Blue))

        assertEquals(Palette.Blue, state.styles.getValue(Tool.Pen).color)
        assertEquals(start.styles - Tool.Pen, state.styles - Tool.Pen)
        assertEquals(start.history, state.history)
    }

    @Test
    fun setColorAndWidthWithASelectionEditTheMarkAsOneStepEach() {
        val drawn = initial(tool = Tool.Arrow).drag(listOf(Point(0f, 0f), Point(200f, 0f)))
        val id = drawn.document.marks.single().id
        val selected = drawn.copy(selection = id)

        val recoloured = reduce(selected, EditorIntent.SetColor(Palette.Green))
        val widened = reduce(recoloured, EditorIntent.SetWidth(12f))

        val arrow = assertIs<ArrowMark>(widened.document.marks.single())
        assertEquals(Palette.Green, arrow.color)
        assertEquals(12f * 2f, arrow.width)
        assertEquals(drawn.history.past.size + 2, widened.history.past.size)
        assertEquals(Palette.Green, widened.styles.getValue(Tool.Arrow).color)
        assertEquals(12f, widened.styles.getValue(Tool.Arrow).widthDp)
    }

    @Test
    fun previewingWidthOnASelectionShowsItAndSettingItCommitsOneStep() {
        val drawn = initial(tool = Tool.Arrow).drag(listOf(Point(0f, 0f), Point(200f, 0f)))
        val selected = drawn.copy(selection = drawn.document.marks.single().id)

        val previewed =
            selected.apply(EditorIntent.PreviewWidth(10f), EditorIntent.PreviewWidth(14f))

        assertEquals(14f * 2f, assertIs<ArrowMark>(previewed.document.marks.single()).width)
        assertEquals(selected.history, previewed.history)
        assertEquals(14f, previewed.styles.getValue(Tool.Arrow).widthDp)

        val committed = reduce(previewed, EditorIntent.SetWidth(14f))

        assertNull(committed.gesture)
        assertEquals(14f * 2f, assertIs<ArrowMark>(committed.history.present.marks.single()).width)
        assertEquals(selected.history.past.size + 1, committed.history.past.size)
    }

    @Test
    fun previewingWidthBackToTheOriginalKeepsTheGestureUntilItIsSet() {
        val drawn = initial(tool = Tool.Arrow).drag(listOf(Point(0f, 0f), Point(200f, 0f)))
        val selected = drawn.copy(selection = drawn.document.marks.single().id)
        val original = selected.styles.getValue(Tool.Arrow).widthDp

        val previewed =
            selected.apply(
                EditorIntent.PreviewWidth(original + 4f),
                EditorIntent.PreviewWidth(original),
            )

        assertIs<StyleGesture>(previewed.gesture)

        val committed = reduce(previewed, EditorIntent.SetWidth(original))

        assertNull(committed.gesture)
        assertEquals(selected.history, committed.history)
    }

    @Test
    fun previewingWidthWithNoSelectionLeavesNoGestureAfterItIsSet() {
        val previewed =
            initial().apply(EditorIntent.PreviewWidth(3f), EditorIntent.PreviewWidth(5f))

        assertNull(previewed.gesture)
        assertNull(reduce(previewed, EditorIntent.SetWidth(5f)).gesture)
    }

    @Test
    fun previewingWidthWithNoSelectionChangesOnlyTheStyle() {
        val state = reduce(initial(), EditorIntent.PreviewWidth(3f))

        assertEquals(3f, state.styles.getValue(Tool.Pen).widthDp)
        assertNull(state.gesture)
    }

    @Test
    fun setWidthIsClampedToTheSliderRange() {
        val state = reduce(initial(), EditorIntent.SetWidth(40f))

        assertEquals(24f, state.styles.getValue(Tool.Pen).widthDp)
    }

    @Test
    fun dragCancelDiscardsTheStrokeInProgress() {
        val start = initial()
        val points = circlePoints(12)
        var state = reduce(start, EditorIntent.DragStart(points.first()))
        points.drop(1).forEach { state = reduce(state, EditorIntent.DragMove(it)) }

        state = reduce(state, EditorIntent.DragCancel)

        assertNull(state.gesture)
        assertTrue(state.document.marks.isEmpty())
        assertEquals(start.history, state.history)
    }

    @Test
    fun undoClearsASelectionWhoseMarkIsGone() {
        val drawn = initial().drag(circlePoints(12))
        val selected = drawn.copy(selection = drawn.document.marks.single().id)

        val undone = reduce(selected, EditorIntent.Undo)
        assertNull(undone.selection)
        assertFalse(undone.isDirty)

        val redone = reduce(undone, EditorIntent.Redo)
        assertEquals(drawn.document, redone.document)
    }

    @Test
    fun anArrowDraggedOutAndBackToItsStartCommitsNothing() {
        val start = initial(tool = Tool.Arrow)

        val state = start.drag(listOf(Point(100f, 100f), Point(400f, 100f), Point(102f, 100f)))

        assertEquals(start.history, state.history)
    }

    @Test
    fun undoMidStrokeDropsTheStrokeAndUndoesTheLastStep() {
        val drawn = initial().drag(listOf(Point(100f, 100f), Point(300f, 300f)))
        val drawing =
            drawn.apply(
                EditorIntent.DragStart(Point(500f, 500f)),
                EditorIntent.DragMove(Point(700f, 700f)),
            )

        val undone = drawing.apply(EditorIntent.Undo, EditorIntent.DragEnd)

        assertNull(undone.gesture)
        assertTrue(undone.document.marks.isEmpty())
        assertTrue(undone.history.canRedo)
    }

    @Test
    fun redoMidStrokeDropsTheStrokeAndRedoesTheNextStep() {
        val undone =
            initial().drag(listOf(Point(100f, 100f), Point(300f, 300f))).apply(EditorIntent.Undo)
        val drawing =
            undone.apply(
                EditorIntent.DragStart(Point(500f, 500f)),
                EditorIntent.DragMove(Point(700f, 700f)),
            )

        val redone = drawing.apply(EditorIntent.Redo, EditorIntent.DragEnd)

        assertNull(redone.gesture)
        assertEquals(1, redone.document.marks.size)
        assertFalse(redone.history.canRedo)
    }
}
