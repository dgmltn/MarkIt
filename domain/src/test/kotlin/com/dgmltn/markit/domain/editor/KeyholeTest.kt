package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.Cover
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.cover
import com.dgmltn.markit.domain.model.withCover
import com.dgmltn.markit.domain.model.withOpacity
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Filled loops are keyholes in one cover, which they share. */
internal class KeyholeTest : EditorTestBase() {
    private val red = Palette.Red
    private val tint = Palette.Yellow.withOpacity(0.4f)

    private fun loop(
        id: String,
        at: Point,
        cover: Cover,
        color: ArgbColor = red,
        blur: Boolean = false,
    ) =
        square
            .copy(id = MarkId(id), color = color, blur = blur, transform = Transform2D(at))
            .withCover(cover)

    private val left = loop("left", Point(250f, 400f), Cover.Inside, red)
    private val right = loop("right", Point(750f, 400f), Cover.Inside, tint)
    private val plain = loop("plain", Point(500f, 650f), Cover.Line)

    private fun with(vararg loops: StrokeMark, selected: StrokeMark) =
        initial(Tool.Pen, document(marks = loops.toList())).copy(selection = selected.id)

    private fun EditorState.loop(of: StrokeMark) = mark(of)

    private fun EditorState.inverted() = with(this) { apply(EditorIntent.CycleCover) }

    @Test
    fun invertingOneFilledLoopInvertsThemAllInItsInkAndLeavesALineAlone() {
        val start = with(left, right, plain, selected = left)

        val state = start.inverted()

        for (it in listOf(left, right)) {
            assertEquals(Cover.Outside, state.loop(it).cover, it.id.value)
            assertEquals(red, state.loop(it).color, it.id.value)
        }
        assertEquals(plain, state.loop(plain))
        assertEquals(start.document, reduce(state, EditorIntent.Undo).document)
    }

    @Test
    fun theCoverTakesTheInkOfTheLoopTapped() {
        val state = with(left, right, selected = right).inverted()

        assertEquals(tint, state.loop(left).color)
        assertEquals(tint, state.loop(right).color)
    }

    @Test
    fun aBlurLoopTappedMakesTheWholeCoverBlur() {
        val blurred = right.copy(blur = true)

        val state = with(left, blurred, selected = blurred).inverted()

        assertTrue(state.loop(left).blur && state.loop(blurred).blur)
    }

    @Test
    fun tappingAKeyholeAgainPutsBackEveryFilledLoopAndLeavesItAsALine() {
        val inverted = with(left, right, selected = left).inverted()

        val state = inverted.copy(selection = right.id).apply(EditorIntent.CycleCover)

        assertEquals(Cover.Inside, state.loop(left).cover)
        assertEquals(Cover.Line, state.loop(right).cover)
        assertEquals(inverted.document, reduce(state, EditorIntent.Undo).document)
    }

    @Test
    fun aLineTappedWhileInvertedBecomesAKeyholeInTheCoversInk() {
        val inverted = with(left, plain, selected = left).inverted()

        val state = inverted.copy(selection = plain.id).apply(EditorIntent.CycleCover)

        assertEquals(Cover.Outside, state.loop(plain).cover)
        assertEquals(state.loop(left).color, state.loop(plain).color)
        assertEquals(Cover.Outside, state.loop(left).cover)
    }

    @Test
    fun anInkOrColourOnAnyKeyholeChangesTheWholeCover() {
        val inverted = with(left, right, selected = left).inverted().copy(selection = right.id)

        val blurred = inverted.apply(EditorIntent.SetInk(Ink.Blur))
        assertTrue(blurred.loop(left).blur && blurred.loop(right).blur)

        val blue = inverted.apply(EditorIntent.SetColor(Palette.Blue))
        assertEquals(Palette.Blue, blue.loop(left).color)
        assertEquals(Palette.Blue, blue.loop(right).color)
        assertEquals(inverted.history.past.size + 1, blue.history.past.size)
    }

    private val circle =
        Array(25) {
            val angle = 2 * PI * it / 24
            Point(500f + 120f * cos(angle).toFloat(), 650f + 120f * sin(angle).toFloat())
        }

    @Test
    fun aFilledLoopDrawnWhileInvertedJoinsTheCoverInOneUndoStep() {
        val inverted = with(left, selected = left).inverted().apply(EditorIntent.Deselect)
        val blurInk = inverted.apply(EditorIntent.SetInk(Ink.Blur))

        val state = blurInk.apply(dragIntents(*circle))

        val drawn = state.document.marks.last() as StrokeMark
        assertEquals(Cover.Outside, drawn.cover)
        assertEquals(red, drawn.color)
        assertFalse(drawn.blur)
        assertEquals(blurInk.document, reduce(state, EditorIntent.Undo).document)
    }

    @Test
    fun aLineDrawnWhileInvertedStaysALine() {
        val inverted = with(left, selected = left).inverted().apply(EditorIntent.Deselect)

        val state = inverted.apply(dragIntents(*circle))

        assertEquals(Cover.Line, (state.document.marks.last() as StrokeMark).cover)
    }

    @Test
    fun aLineTurnedToBlurWhileInvertedJoinsAndTheCoverTurnsToBlur() {
        val inverted = with(left, plain, selected = left).inverted().copy(selection = plain.id)

        val state = inverted.apply(EditorIntent.SetInk(Ink.Blur))

        assertEquals(Cover.Outside, state.loop(plain).cover)
        assertTrue(state.loop(left).blur)
    }

    @Test
    fun withNothingInvertedLoopsStayApart() {
        val state = with(left, right, selected = left).apply(EditorIntent.SetColor(Palette.Blue))

        assertEquals(Palette.Blue, state.loop(left).color)
        assertEquals(tint, state.loop(right).color)
    }
}
