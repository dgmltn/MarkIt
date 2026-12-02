package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.Cover
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.cover
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

internal class CoverReducerTest : EditorTestBase() {
    private fun selectedSquare() = initial(Tool.Pen).copy(selection = square.id)

    private fun EditorState.cycled() = apply(EditorIntent.CycleCover)

    private fun EditorState.drawnBy(vararg points: Point): StrokeMark =
        apply(dragIntents(*points)).document.marks.single() as StrokeMark

    private fun blank(ink: Ink) =
        initial(Tool.Pen, document(marks = emptyList())).apply(EditorIntent.SetInk(ink))

    /** A circle whose end runs on well past its start. */
    private val lasso =
        Array(34) {
            val angle = 2 * PI * it / 24
            if (it <= 25) {
                Point(400f + 150f * cos(angle).toFloat(), 400f + 150f * sin(angle).toFloat())
            } else {
                Point(540f + (it - 25) * 30f, 450f + (it - 25) * 4f)
            }
        }

    @Test
    fun itGoesFromLineToInsideToOutsideAndBackOneUndoStepEach() {
        var state = selectedSquare()
        for (expected in listOf(Cover.Inside, Cover.Outside, Cover.Line)) {
            val next = state.cycled()
            assertEquals(expected, next.mark(square).cover)
            assertEquals(state.document, reduce(next, EditorIntent.Undo).document)
            state = next
        }
        assertEquals(square, state.mark(square))
    }

    @Test
    fun anInkKeepsTheCover() {
        val inverted = selectedSquare().cycled().cycled()

        for (ink in Ink.entries) {
            val state = inverted.apply(EditorIntent.SetInk(ink))
            assertEquals(Cover.Outside, state.mark(square).cover, "$ink")
        }
    }

    @Test
    fun aLineTurnedIntoBlurCoversItsInside() {
        val state = selectedSquare().apply(EditorIntent.SetInk(Ink.Blur))

        assertEquals(Cover.Inside, state.mark(square).cover)
    }

    @Test
    fun aLassoWithALongTailCanBeCovered() {
        val state = blank(Ink.Solid).apply(dragIntents(*lasso))
        val drawn = state.document.marks.single()
        val selected = state.copy(selection = drawn.id)

        assertTrue(selected.canCover)
        assertEquals(Cover.Inside, (selected.cycled().mark(drawn.id) as StrokeMark).cover)
    }

    @Test
    fun aBlurLassoWithALongTailCoversItsInside() {
        assertEquals(Cover.Inside, blank(Ink.Blur).drawnBy(*lasso).cover)
    }

    @Test
    fun aLineThatEnclosesNothingCannotBeCovered() {
        val state = blank(Ink.Solid).apply(dragIntents(Point(100f, 100f), Point(500f, 300f)))
        val selected = state.copy(selection = state.document.marks.single().id)

        assertFalse(selected.canCover)
        assertEquals(selected, selected.cycled())
    }
}
