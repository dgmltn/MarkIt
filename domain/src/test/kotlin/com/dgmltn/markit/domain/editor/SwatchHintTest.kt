package com.dgmltn.markit.domain.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

internal class SwatchHintTest : EditorTestBase() {
    private fun hinted() = initial(Tool.Pen).apply(EditorIntent.ShowSwatchHint)

    @Test
    fun theHintShowsAndADragTakesItAway() {
        assertEquals(Hint.Swatches, hinted().hint)
        assertNull(hinted().apply(EditorIntent.DragStart(emptyPoint)).hint)
    }

    @Test
    fun theHintDoesNotFollowToCrop() {
        assertNull(hinted().apply(EditorIntent.SelectTool(Tool.Crop)).hint)
    }

    @Test
    fun theHintChangesNothingElse() {
        val start = initial(Tool.Pen)
        assertEquals(start, hinted().copy(hint = null))
    }

    @Test
    fun theHintLeavesATextEditAlone() {
        val editing =
            initial(Tool.Text).apply(EditorIntent.Tap(emptyPoint), EditorIntent.TextChanged("Hey"))

        val state = editing.apply(EditorIntent.ShowSwatchHint)

        assertEquals(editing.editingText, state.editingText)
        assertEquals(editing.document, state.document)
    }
}
