package com.dgmltn.markit.domain.editor

data class History<T>(val past: List<T>, val present: T, val future: List<T>) {
    val canUndo: Boolean
        get() = past.isNotEmpty()

    val canRedo: Boolean
        get() = future.isNotEmpty()

    /** Records [next] as a new step and drops the redo stack; an unchanged value is no step. */
    fun commit(next: T): History<T> =
        if (next == present) this else History(past + present, next, emptyList())

    fun undo(): History<T> =
        if (!canUndo) this else History(past.dropLast(1), past.last(), listOf(present) + future)

    fun redo(): History<T> =
        if (!canRedo) this else History(past + present, future.first(), future.drop(1))

    companion object {
        fun <T> of(present: T): History<T> = History(emptyList(), present, emptyList())
    }
}
