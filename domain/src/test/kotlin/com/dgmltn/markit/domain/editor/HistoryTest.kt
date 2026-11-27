package com.dgmltn.markit.domain.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertSame
import kotlin.test.assertTrue

class HistoryTest {
    private val start = History(past = emptyList(), present = 0, future = emptyList())

    @Test
    fun undoAfterCommitRestoresThePreviousValue() {
        val undone = start.commit(1).undo()

        assertEquals(0, undone.present)
        assertEquals(listOf(1), undone.future)
    }

    @Test
    fun redoReappliesTheUndoneValue() {
        val redone = start.commit(1).commit(2).undo().redo()

        assertEquals(2, redone.present)
        assertEquals(listOf(0, 1), redone.past)
        assertTrue(redone.future.isEmpty())
    }

    @Test
    fun commitAfterUndoEmptiesTheFuture() {
        val history = start.commit(1).undo().commit(5)

        assertEquals(5, history.present)
        assertTrue(history.future.isEmpty())
        assertFalse(history.canRedo)
    }

    @Test
    fun committingTheCurrentValueAddsNoStep() {
        val history = start.commit(1)

        assertSame(history, history.commit(1))
    }

    @Test
    fun flagsFollowTheStacks() {
        assertFalse(start.canUndo)
        assertFalse(start.canRedo)

        val committed = start.commit(1)
        assertTrue(committed.canUndo)
        assertFalse(committed.canRedo)

        val undone = committed.undo()
        assertFalse(undone.canUndo)
        assertTrue(undone.canRedo)
    }

    @Test
    fun undoAndRedoWithEmptyStacksChangeNothing() {
        assertSame(start, start.undo())
        assertSame(start, start.redo())
    }
}
