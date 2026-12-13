package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.ports.TextMeasurer

/**
 * Any text edit in progress finishes first, unless [intent] is one that edits it; Delete drops it
 * instead, so deleting the edited text is at most one step. A change to the committed document
 * drops the export, and a change of selection hides a bend handle that Curve showed.
 */
fun reduce(
    state: EditorState,
    intent: EditorIntent,
    measurer: TextMeasurer,
    newId: () -> MarkId,
): EditorState {
    val settled =
        when {
            intent.continuesTextEdit -> state
            intent == EditorIntent.Delete -> state.dropTextEdit()
            else -> state.settleTextEdit().withShareResetIfEdited(state)
        }
    return settled
        .applyIntent(intent, measurer, newId)
        .withKeyholesAgreeing(settled, intent)
        .withShareResetIfEdited(settled)
        .withBendHiddenIfReselected(state)
}

/**
 * Keeps the keyholes in one cover after an edit that can make or recolour one. A selected stroke
 * gives the others its ink; one just drawn joins in the cover's. The edit stays one history step.
 */
private fun EditorState.withKeyholesAgreeing(
    before: EditorState,
    intent: EditorIntent,
): EditorState {
    val edits =
        intent is EditorIntent.SetInk ||
            intent is EditorIntent.SetColor ||
            intent == EditorIntent.DragEnd
    if (!edits || history.present == before.history.present) return this
    val agreed = history.present.withKeyholesAgreeing(selection)
    return if (agreed == history.present) this else copy(history = history.copy(present = agreed))
}

private fun EditorState.withBendHiddenIfReselected(before: EditorState): EditorState =
    if (selection != before.selection) copy(showBend = false) else this

private val EditorIntent.continuesTextEdit: Boolean
    get() =
        this is EditorIntent.TextChanged ||
            this is EditorIntent.FinishTextEdit ||
            this is EditorIntent.SetColor ||
            this is EditorIntent.SetTextStyle ||
            this is EditorIntent.ViewportChanged ||
            this is EditorIntent.DragMove ||
            this == EditorIntent.DragEnd ||
            this == EditorIntent.DragCancel ||
            this == EditorIntent.DismissSheet ||
            this == EditorIntent.ShowSwatchHint ||
            this is EditorIntent.SwatchReplaced ||
            (this is EditorIntent.ShareIntent && this != EditorIntent.OpenShare)

/** While cropping, the crop session sees drags and pinches before any other reducer. */
@Suppress("CyclomaticComplexMethod")
private fun EditorState.applyIntent(
    intent: EditorIntent,
    measurer: TextMeasurer,
    newId: () -> MarkId,
): EditorState =
    whileCropping(intent)
        ?: when (intent) {
            is EditorIntent.ViewportChanged -> copy(imagePxPerDp = intent.imagePxPerDp)
            is EditorIntent.SelectTool -> selectTool(intent.tool)
            is EditorIntent.DragStart -> dragStart(intent.point, measurer, newId)
            is EditorIntent.DragMove -> dragMove(intent.point, measurer)
            EditorIntent.DragEnd -> dragEnd()
            EditorIntent.DragCancel -> dragCancel()
            is EditorIntent.Tap -> tap(intent.point, measurer, newId)
            is EditorIntent.DoubleTap -> doubleTap(intent.point, measurer, newId)
            is EditorIntent.Pinch ->
                pinch(intent.zoom, intent.rotationDegrees, intent.pan, measurer)
            EditorIntent.PinchEnd -> endPinch()
            EditorIntent.Undo -> withHistory(history.undo()).cropFollowingHistory()
            EditorIntent.Redo -> withHistory(history.redo()).cropFollowingHistory()
            is EditorIntent.SetColor -> setColor(intent.color)
            is EditorIntent.SetWidth -> withoutStylePreview().setWidth(intent.widthDp)
            is EditorIntent.PreviewWidth -> previewStyle { setWidth(intent.widthDp) }
            is EditorIntent.SetInk -> withoutStylePreview().setInk(intent.ink)
            EditorIntent.CycleCover -> cycleCover()
            EditorIntent.Duplicate -> duplicate(measurer, newId)
            EditorIntent.BringToFront -> bringToFront()
            EditorIntent.Delete -> delete()
            EditorIntent.ToggleCurve -> toggleCurve()
            EditorIntent.CycleStartHead -> cycleStartHead()
            EditorIntent.CycleEndHead -> cycleEndHead()
            EditorIntent.FlipSticker -> flipSticker()
            is EditorIntent.SetTextStyle -> setTextStyle(intent.kind)
            is EditorIntent.TextChanged -> changeText(intent.text)
            EditorIntent.FinishTextEdit -> finishTextEdit()
            is EditorIntent.PlaceSticker -> placeSticker(intent.content, intent.viewCenter, newId)
            is EditorIntent.SetOutlineColor -> setOutlineColor(intent.color)
            is EditorIntent.SetOutlineWidth -> withoutStylePreview().setOutlineWidth(intent.widthDp)
            is EditorIntent.PreviewOutlineWidth -> previewStyle { setOutlineWidth(intent.widthDp) }
            is EditorIntent.SwatchReplaced -> swatchReplaced(intent.old, intent.new)
            EditorIntent.ShowSwatchHint -> copy(hint = Hint.Swatches)
            EditorIntent.Deselect -> withoutStylePreview().copy(selection = null, hint = null)
            EditorIntent.DismissSheet -> copy(sheet = null)
            is EditorIntent.CropIntent -> cropIntent(intent)
            is EditorIntent.ShareIntent -> shareIntent(intent)
        }

private fun EditorState.dragMove(point: Point, measurer: TextMeasurer): EditorState =
    when (val gesture = gesture) {
        is DrawingGesture -> continueDrawing(gesture, point)
        is SelectionGesture -> continueSelection(gesture, point, measurer)
        is TextEditGesture,
        is CropGesture,
        is StyleGesture,
        null -> this
    }

private fun EditorState.dragEnd(): EditorState =
    when (val gesture = gesture) {
        is DrawingGesture -> finishDrawing(gesture)
        is SelectionGesture -> finishSelection(gesture)
        is TextEditGesture,
        is CropGesture,
        is StyleGesture,
        null -> this
    }

/** Drops a drag in progress; a pinch or text edit carries on. */
private fun EditorState.dragCancel(): EditorState =
    when (gesture) {
        is DrawingGesture,
        is MoveGesture,
        is HandleGesture -> copy(gesture = null)
        is PinchGesture,
        is TextEditGesture,
        is CropGesture,
        is StyleGesture,
        null -> this
    }

/** A drag or pinch of the crop frame still in flight is committed as if released. */
private fun EditorState.selectTool(tool: Tool): EditorState {
    val settled = commitCrop()
    return settled.copy(
        tool = tool,
        selection = null,
        gesture = null,
        hint = settled.hint.takeUnless { it == Hint.Swatches },
        crop = if (tool == Tool.Crop) CropSession(settled.history.present.transform) else null,
        sheet = if (tool == Tool.Sticker) Sheet.StickerPicker else sheet,
    )
}

private fun EditorState.withHistory(next: History<EditorDocument>): EditorState =
    copy(
        history = next,
        gesture = null,
        selection = selection?.takeIf { id -> next.present.marks.any { it.id == id } },
    )
