package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.marks.Handle
import com.dgmltn.markit.domain.marks.HandleKind
import com.dgmltn.markit.domain.marks.hitHandle
import com.dgmltn.markit.domain.marks.hitMark
import com.dgmltn.markit.domain.marks.isRoughlyClosed
import com.dgmltn.markit.domain.marks.selectionHandles
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.ports.TextMeasurer

private const val HANDLE_RADIUS_DP = 22f
private const val HIT_SLOP_DP = 12f

sealed interface SelectionGesture : Gesture

/** Moves [original] by the distance dragged from [grab]. */
data class MoveGesture(
    val original: Mark,
    val grab: Point,
    override val live: EditorDocument,
) : SelectionGesture

/** Moves [handle] of [original] by the distance dragged from [grab]. */
data class HandleGesture(
    val original: Mark,
    val handle: Handle,
    val grab: Point,
    override val live: EditorDocument,
) : SelectionGesture

data class PinchGesture(val id: MarkId, override val live: EditorDocument) : SelectionGesture

val EditorState.canFill: Boolean
    get() = (selectedMark as? StrokeMark)?.let { isRoughlyClosed(it.points) } == true

internal val EditorState.selectedMark: Mark?
    get() = selection?.let { id -> document.marks.firstOrNull { it.id == id } }

internal fun EditorState.tap(
    point: Point,
    measurer: TextMeasurer,
    newId: () -> MarkId,
): EditorState {
    val state = withoutStylePreview().copy(hint = null)
    if (crop != null) return state
    val hit = state.markAt(point, measurer)
    return when {
        hit != null -> state.select(hit)
        tool == Tool.Text && selection == null -> state.startNewText(point, newId)
        else -> state.copy(selection = null)
    }
}

internal fun EditorState.doubleTap(
    point: Point,
    measurer: TextMeasurer,
    newId: () -> MarkId,
): EditorState {
    val selected = selectedMark
    val hit = markAt(point, measurer)
    return when {
        crop != null -> this
        selected is ArrowMark &&
            handleAt(selected, point, measurer)?.kind == HandleKind.ArrowBend ->
            commitMark(selected.copy(bend = null))
        hit is TextMark -> select(hit).startTextEdit(hit.id)
        else -> tap(point, measurer, newId)
    }
}

internal fun EditorState.dragStart(
    point: Point,
    measurer: TextMeasurer,
    newId: () -> MarkId,
): EditorState {
    val state = copy(hint = null)
    val selected = selectedMark ?: return state.startDrawing(point, newId)
    val handle = handleAt(selected, point, measurer)
    return when {
        handle != null -> state.copy(gesture = HandleGesture(selected, handle, point, document))
        hitMark(listOf(selected), point, HIT_SLOP_DP * imagePxPerDp, measurer) != null ->
            state.copy(gesture = MoveGesture(selected, point, document))
        else -> state.startDrawing(point, newId)
    }
}

internal fun EditorState.continueSelection(
    gesture: SelectionGesture,
    point: Point,
    measurer: TextMeasurer,
): EditorState =
    when (gesture) {
        is MoveGesture -> {
            val moved = gesture.original.translated(point - gesture.grab)
            copy(
                gesture = gesture.copy(live = gesture.live.replacing(clampCentre(moved, measurer))),
            )
        }
        is HandleGesture -> {
            val target = gesture.handle.position + (point - gesture.grab)
            val dragged = dragHandle(gesture.original, gesture.handle.kind, target, measurer)
            copy(
                gesture =
                    gesture.copy(live = gesture.live.replacing(clampCentre(dragged, measurer))),
            )
        }
        is PinchGesture -> this
    }

internal fun EditorState.finishSelection(gesture: SelectionGesture): EditorState =
    when (gesture) {
        is MoveGesture,
        is HandleGesture -> copy(history = history.commit(gesture.live), gesture = null)
        is PinchGesture -> this
    }

/** Ignored while cropping, which owns the pinch. A flipped picture mirrors the twist. */
internal fun EditorState.pinch(
    zoom: Float,
    rotationDegrees: Float,
    pan: Point,
    measurer: TextMeasurer,
): EditorState {
    val base = (gesture as? SelectionGesture)?.live ?: history.present
    val mark = base.marks.firstOrNull { it.id == selection }
    if (crop != null || mark == null) return this
    val turn = if (history.present.transform.flipH) -rotationDegrees else rotationDegrees
    val pinched = clampCentre(pinched(mark, zoom, turn, pan, measurer), measurer)
    return copy(gesture = PinchGesture(mark.id, base.replacing(pinched)))
}

internal fun EditorState.endPinch(): EditorState =
    when (val gesture = gesture) {
        is PinchGesture -> copy(history = history.commit(gesture.live), gesture = null)
        else -> this
    }

private fun EditorState.select(mark: Mark): EditorState {
    val hint = mark.hint?.takeIf { it !in seenHints }
    return copy(
        selection = mark.id,
        tool = mark.tool,
        hint = hint ?: this.hint,
        seenHints = seenHints + setOfNotNull(hint),
    )
}

private val Mark.hint: Hint?
    get() =
        when (this) {
            is StrokeMark -> Hint.Shape
            is ArrowMark -> Hint.Arrow
            is TextMark,
            is StickerMark -> null
        }

private fun EditorState.markAt(point: Point, measurer: TextMeasurer): Mark? {
    val id = hitMark(document.marks, point, HIT_SLOP_DP * imagePxPerDp, measurer) ?: return null
    return document.marks.first { it.id == id }
}

private fun EditorState.handleAt(mark: Mark, point: Point, measurer: TextMeasurer): Handle? =
    hitHandle(
        selectionHandles(mark, measurer, imagePxPerDp, showBend),
        point,
        HANDLE_RADIUS_DP * imagePxPerDp,
    )
