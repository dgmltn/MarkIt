package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.marks.encloses
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.Cover
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.cover
import com.dgmltn.markit.domain.model.withCover
import com.dgmltn.markit.domain.ports.TextMeasurer

private const val DUPLICATE_OFFSET_DP = 16f

/**
 * Fills the selected stroke, then makes it and every other filled stroke keyholes in one cover in
 * its ink, then puts them all back. A stroke tapped while the photo is inverted joins the cover.
 */
internal fun EditorState.cycleCover(): EditorState {
    val stroke = (selectedMark as? StrokeMark)?.takeIf { encloses(it.points) } ?: return this
    val document = history.present
    val next =
        when {
            stroke.cover == Cover.Outside -> document.withoutCover(stroke)
            document.inverted || stroke.cover == Cover.Inside ->
                document.replacing(stroke.withCover(Cover.Outside)).withKeyholesAgreeing(stroke.id)
            else -> document.replacing(stroke.withCover(Cover.Inside))
        }
    return copy(history = history.commit(next))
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
