package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.marks.isRoughlyClosed
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.ports.TextMeasurer

private const val DUPLICATE_OFFSET_DP = 16f

internal fun EditorState.toggleFill(): EditorState {
    val stroke = (selectedMark as? StrokeMark)?.takeIf { isRoughlyClosed(it.points) } ?: return this
    return commitMark(stroke.copy(fill = !stroke.fill))
}

internal fun EditorState.duplicate(measurer: TextMeasurer, newId: () -> MarkId): EditorState {
    val mark = selectedMark ?: return this
    val offset = DUPLICATE_OFFSET_DP * imagePxPerDp
    val copy = clampCentre(mark.translated(Point(offset, offset)).withId(newId()), measurer)
    return copy(history = history.commit(history.present.plus(copy)), selection = copy.id)
}

internal fun EditorState.bringToFront(): EditorState {
    val mark = selectedMark ?: return this
    return commitMarks(history.present.marks.filter { it.id != mark.id } + mark)
}

internal fun EditorState.delete(): EditorState {
    val mark = selectedMark ?: return this
    return commitMarks(history.present.marks.filter { it.id != mark.id }).copy(selection = null)
}

internal fun EditorState.cycleHead(): EditorState {
    val arrow = selectedMark as? ArrowMark ?: return this
    val next =
        when (arrow.head) {
            ArrowHead.Filled -> ArrowHead.Open
            ArrowHead.Open -> ArrowHead.None
            ArrowHead.None -> ArrowHead.Filled
        }
    return commitMark(arrow.copy(head = next))
}

/** Replaces the mark with [mark]'s id in the present document, as one history step. */
internal fun EditorState.commitMark(mark: Mark): EditorState =
    copy(history = history.commit(history.present.replacing(mark)))

internal fun EditorDocument.replacing(mark: Mark): EditorDocument =
    copy(marks = marks.map { if (it.id == mark.id) mark else it })

internal fun EditorDocument.without(id: MarkId): EditorDocument =
    copy(marks = marks.filter { it.id != id })

private fun EditorState.commitMarks(marks: List<Mark>): EditorState =
    copy(history = history.commit(history.present.copy(marks = marks)))

private fun Mark.withId(id: MarkId): Mark =
    when (this) {
        is StrokeMark -> copy(id = id)
        is ArrowMark -> copy(id = id)
        is TextMark -> copy(id = id)
        is StickerMark -> copy(id = id)
    }
