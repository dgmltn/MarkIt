package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import com.dgmltn.markit.domain.ports.withSwatch
import kotlin.test.Test
import kotlin.test.assertEquals

internal class StartingColoursTest : EditorTestBase() {
    private val teal = ArgbColor(0xFF008080.toInt())
    private val pink = ArgbColor(0xFFFF69B4.toInt())

    private fun EditorState.color(tool: Tool, ink: Ink) = styles.getValue(tool).styleOf(ink).color

    @Test
    fun theDefaultsAreARedPenAndYellowForTheRest() {
        val state = initialEditorState(document(), imageSize)

        assertEquals(Palette.Red, state.color(Tool.Pen, Ink.Solid))
        assertEquals(Palette.Yellow, state.color(Tool.Pen, Ink.Highlight))
        assertEquals(Palette.Yellow, state.color(Tool.Arrow, Ink.Solid))
        assertEquals(Palette.Yellow, state.color(Tool.Arrow, Ink.Highlight))
        assertEquals(Palette.Yellow, state.color(Tool.Text, Ink.Solid))
    }

    @Test
    fun eachToolStartsFromItsPlaceInTheSwatches() {
        val mine = DEFAULT_SWATCHES.withSwatch(3, teal).withSwatch(4, pink)

        val state = initialEditorState(document(), imageSize, swatches = mine)

        assertEquals(teal, state.color(Tool.Pen, Ink.Solid))
        assertEquals(pink, state.color(Tool.Pen, Ink.Highlight))
        assertEquals(pink, state.color(Tool.Arrow, Ink.Solid))
        assertEquals(pink, state.color(Tool.Arrow, Ink.Highlight))
        assertEquals(pink, state.color(Tool.Text, Ink.Solid))
        assertEquals(20f, state.styles.getValue(Tool.Pen).styleOf(Ink.Highlight).widthDp)
    }

    @Test
    fun everyInkUsingAReplacedColourFollowsItAndNoMarkChanges() {
        val start = initial(Tool.Pen)

        val state = start.apply(EditorIntent.SwatchReplaced(Palette.Yellow, pink))

        assertEquals(Palette.Red, state.color(Tool.Pen, Ink.Solid))
        assertEquals(pink, state.color(Tool.Pen, Ink.Highlight))
        assertEquals(pink, state.color(Tool.Arrow, Ink.Solid))
        assertEquals(pink, state.color(Tool.Text, Ink.Solid))
        assertEquals(start.history, state.history)
    }

    @Test
    fun aReplacedColourLeavesATextEditAlone() {
        val editing =
            initial(Tool.Text).apply(EditorIntent.Tap(emptyPoint), EditorIntent.TextChanged("Hey"))

        val state = editing.apply(EditorIntent.SwatchReplaced(Palette.Yellow, pink))

        assertEquals(editing.editingText, state.editingText)
        assertEquals(editing.document, state.document)
    }
}
