package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.withOpacity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class InkReducerTest : EditorTestBase() {
    private fun blank(tool: Tool) = initial(tool, document(marks = emptyList()))

    private fun EditorState.drawn() = drag(Point(100f, 100f), Point(400f, 300f))

    private fun EditorState.drawnStroke() = drawn().document.marks.single() as StrokeMark

    private fun EditorState.ink(ink: Ink) = apply(EditorIntent.SetInk(ink))

    private fun selectedSquare() = initial(Tool.Pen).copy(selection = square.id)

    private val EditorState.pen
        get() = styles.getValue(Tool.Pen)

    @Test
    fun thePenStartsSolidAndOpaque() {
        val stroke = blank(Tool.Pen).drawnStroke()

        assertEquals(Palette.Red, stroke.color)
        assertEquals(Ink.Solid, stroke.ink)
    }

    @Test
    fun aHighlightStrokeIsWideYellowAtFortyPercent() {
        val stroke = blank(Tool.Pen).ink(Ink.Highlight).drawnStroke()

        assertEquals(Palette.Yellow.withOpacity(0.4f), stroke.color)
        assertEquals(20f * pxPerDp, stroke.width)
        assertEquals(Ink.Highlight, stroke.ink)
    }

    @Test
    fun aBlurStrokeIsAsWideAsThePenGoes() {
        val stroke = blank(Tool.Pen).ink(Ink.Blur).drawnStroke()

        assertTrue(stroke.blur)
        assertEquals(24f * pxPerDp, stroke.width)
        assertEquals(Ink.Blur, stroke.ink)
    }

    @Test
    fun eachInkRemembersItsOwnColourAndWidth() {
        val state =
            blank(Tool.Pen)
                .ink(Ink.Highlight)
                .apply(EditorIntent.SetColor(Palette.Black), EditorIntent.SetWidth(15f))

        val solid = state.ink(Ink.Solid).pen
        assertEquals(Palette.Red to 8f, solid.color to solid.widthDp)
        val highlight = state.ink(Ink.Blur).ink(Ink.Highlight).pen
        assertEquals(Palette.Black to 15f, highlight.color to highlight.widthDp)
    }

    @Test
    fun thePenAndTheArrowHaveTheirOwnInk() {
        val state = blank(Tool.Pen).ink(Ink.Highlight).apply(EditorIntent.SelectTool(Tool.Arrow))

        assertEquals(Ink.Solid, state.styles.getValue(Tool.Arrow).ink)
        val arrow = state.ink(Ink.Highlight).drawn().document.marks.single() as ArrowMark
        assertEquals(Palette.Yellow.withOpacity(0.4f), arrow.color)
    }

    @Test
    fun theArrowTextAndStickersCannotBlur() {
        val arrowTool = blank(Tool.Arrow)
        assertEquals(arrowTool, arrowTool.ink(Ink.Blur))
        for (mark in listOf(arrow, text, sticker)) {
            val start = initial(Tool.Pen).copy(selection = mark.id)
            assertEquals(start, start.ink(Ink.Blur))
        }
    }

    @Test
    fun highlightDoesNothingToTextOrAStickerOrWithThoseTools() {
        for (mark in listOf(text, sticker)) {
            val start = initial(Tool.Pen).copy(selection = mark.id)
            assertEquals(start, start.ink(Ink.Highlight))
        }
        for (tool in listOf(Tool.Text, Tool.Crop)) {
            val start = blank(tool)
            assertEquals(start, start.ink(Ink.Highlight))
        }
    }

    @Test
    fun anInkChangesASelectedStrokeInOneUndoStepKeepingItsColourAndWidth() {
        val start = selectedSquare()

        val state = start.ink(Ink.Highlight)

        assertEquals(square.color.withOpacity(0.4f), state.mark(square).color)
        assertEquals(square.width, state.mark(square).width)
        assertEquals(start.history.past.size + 1, state.history.past.size)
        assertEquals(start.document, reduce(state, EditorIntent.Undo).document)
        assertEquals(square.color, state.ink(Ink.Solid).mark(square).color)
    }

    @Test
    fun aBlurStrokeTurnedIntoPaintTakesThatInksColour() {
        val state = selectedSquare().ink(Ink.Blur).ink(Ink.Highlight)

        assertEquals(Ink.Highlight, state.mark(square).ink)
        assertEquals(Palette.Yellow.withOpacity(0.4f), state.mark(square).color)
    }

    @Test
    fun aColourNeverRevealsWhatASelectedBlurStrokeHides() {
        val blurred = selectedSquare().ink(Ink.Blur)

        assertEquals(blurred, blurred.apply(EditorIntent.SetColor(Palette.Blue)))
    }

    @Test
    fun aColourDoesNothingWhileBlurIsPicked() {
        val blur = blank(Tool.Pen).ink(Ink.Blur)

        assertEquals(blur, blur.apply(EditorIntent.SetColor(Palette.Blue)))
    }

    @Test
    fun aColourOnASelectedHighlightKeepsItSeeThroughAndLeavesSolidAlone() {
        val highlight = selectedSquare().ink(Ink.Highlight).apply(EditorIntent.Deselect)
        val state =
            highlight
                .ink(Ink.Solid)
                .copy(selection = square.id)
                .apply(EditorIntent.SetColor(Palette.Blue))

        assertEquals(Palette.Blue.withOpacity(0.4f), state.mark(square).color)
        assertEquals(Palette.Red, state.pen.styleOf(Ink.Solid).color)
        assertEquals(Palette.Blue, state.pen.styleOf(Ink.Highlight).color)
    }

    @Test
    fun aSeeThroughCustomColourIsKeptOpaque() {
        val state = blank(Tool.Pen).apply(EditorIntent.SetColor(ArgbColor(0x80112233.toInt())))

        assertEquals(ArgbColor(0xFF112233.toInt()), state.pen.color)
        assertEquals(Ink.Solid, state.drawnStroke().ink)
    }

    @Test
    fun aDuplicatedBlurStrokeIsStillBlurAndFillStillToggles() {
        val blurred = selectedSquare().ink(Ink.Blur)

        val copy = blurred.apply(EditorIntent.Duplicate)
        assertEquals(Ink.Blur, (copy.mark(checkNotNull(copy.selection)) as StrokeMark).ink)
        val line = blurred.apply(EditorIntent.CycleCover, EditorIntent.CycleCover)
        assertFalse(line.mark(square).fill)
        val filled = line.apply(EditorIntent.CycleCover).mark(square)
        assertTrue(filled.fill && filled.blur)
    }

    private val loop =
        dragIntents(
            *Array(25) {
                val angle = 2 * PI * it / 24
                Point(400f + 150f * cos(angle).toFloat(), 400f + 150f * sin(angle).toFloat())
            },
        )

    @Test
    fun aClosedBlurLoopIsFilledAsItIsDrawnInOneUndoStep() {
        val start = blank(Tool.Pen).ink(Ink.Blur)

        val state = start.apply(loop)

        assertTrue((state.document.marks.single() as StrokeMark).fill)
        assertEquals(start.document, reduce(state, EditorIntent.Undo).document)
    }

    @Test
    fun anOpenBlurStrokeIsNotFilled() {
        assertFalse(blank(Tool.Pen).ink(Ink.Blur).drawnStroke().fill)
    }

    @Test
    fun aClosedPaintLoopIsNotFilled() {
        for (ink in listOf(Ink.Solid, Ink.Highlight)) {
            val state = blank(Tool.Pen).ink(ink).apply(loop)
            assertFalse((state.document.marks.single() as StrokeMark).fill, "$ink")
        }
    }

    @Test
    fun aClosedLoopTurnedIntoBlurIsFilledInOneUndoStep() {
        val start = selectedSquare()

        val state = start.ink(Ink.Blur)

        assertTrue(state.mark(square).fill)
        assertEquals(start.document, reduce(state, EditorIntent.Undo).document)
    }

    @Test
    fun aBlurLoopUnfilledByHandStaysUnfilled() {
        val unfilled =
            selectedSquare().ink(Ink.Blur).apply(EditorIntent.CycleCover, EditorIntent.CycleCover)
        assertFalse(unfilled.mark(square).fill)

        assertFalse(unfilled.ink(Ink.Blur).mark(square).fill)
        val widened = unfilled.apply(EditorIntent.SetWidth(10f))
        assertFalse(widened.mark(square).fill)
    }
}
