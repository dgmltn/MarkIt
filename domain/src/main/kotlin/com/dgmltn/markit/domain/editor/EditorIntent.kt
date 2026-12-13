package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.TextStyleKind

/** Every point is in image space. */
sealed interface EditorIntent {
    data class ViewportChanged(val imagePxPerDp: Float) : EditorIntent

    data class SelectTool(val tool: Tool) : EditorIntent

    data class DragStart(val point: Point) : EditorIntent

    data class DragMove(val point: Point) : EditorIntent

    data object DragEnd : EditorIntent

    data object DragCancel : EditorIntent

    data class Tap(val point: Point) : EditorIntent

    data class DoubleTap(val point: Point) : EditorIntent

    /**
     * Change since the previous [Pinch]: [zoom] is a factor, [rotationDegrees] is clockwise on
     * screen, and [pan] is in image space.
     */
    data class Pinch(val zoom: Float, val rotationDegrees: Float, val pan: Point) : EditorIntent

    data object PinchEnd : EditorIntent

    /** Edits the open crop session as one undo step; ignored when none is open. */
    sealed interface CropIntent : EditorIntent

    data class CropSetAspect(val aspect: CropAspect) : CropIntent

    /** A quarter turn of the frame and the picture together. */
    data object CropRotate : CropIntent

    data object CropFlip : CropIntent

    data object CropReset : CropIntent

    /** Commits a drag or pinch of the crop frame still in flight, as if it were released. */
    data object SettleCrop : CropIntent

    data object Undo : EditorIntent

    data object Redo : EditorIntent

    data class SetColor(val color: ArgbColor) : EditorIntent

    data class SetWidth(val widthDp: Float) : EditorIntent

    /** Shows [widthDp] on the selected mark while a slider is dragged; [SetWidth] commits it. */
    data class PreviewWidth(val widthDp: Float) : EditorIntent

    /** The ink of the selected stroke or arrow, and of the Pen or Arrow from then on. */
    data class SetInk(val ink: Ink) : EditorIntent

    /** The selected stroke covers its inside, then all but its inside, then only its line. */
    data object CycleCover : EditorIntent

    data object Duplicate : EditorIntent

    data object BringToFront : EditorIntent

    data object Delete : EditorIntent

    data object ToggleCurve : EditorIntent

    /** The head at the arrow's start goes filled, open, none. */
    data object CycleStartHead : EditorIntent

    /** The head at the arrow's end goes filled, open, none. */
    data object CycleEndHead : EditorIntent

    data object FlipSticker : EditorIntent

    data class SetTextStyle(val kind: TextStyleKind) : EditorIntent

    data class TextChanged(val text: String) : EditorIntent

    data object FinishTextEdit : EditorIntent

    /** [viewCenter] is the image point under the centre of the visible canvas. */
    data class PlaceSticker(val content: StickerContent, val viewCenter: Point) : EditorIntent

    data class SetOutlineColor(val color: ArgbColor) : EditorIntent

    /**
     * Turns the outline on at [widthDp], clamped to
     * [StickerDefaults.MIN_OUTLINE_WIDTH_DP]..[StickerDefaults.MAX_OUTLINE_WIDTH_DP], or off when
     * it is null. Turning it off keeps its width and colour.
     */
    data class SetOutlineWidth(val widthDp: Float?) : EditorIntent

    /** Shows [widthDp] while a slider is dragged; [SetOutlineWidth] commits it. */
    data class PreviewOutlineWidth(val widthDp: Float?) : EditorIntent

    /** [old] was replaced by [new] in the trays, so every tool using it follows. */
    data class SwatchReplaced(val old: ArgbColor, val new: ArgbColor) : EditorIntent

    /** Tells the person that a tray's colours can be replaced. */
    data object ShowSwatchHint : EditorIntent

    data object Deselect : EditorIntent

    data object DismissSheet : EditorIntent

    /** Drives the share sheet. Every intent but [OpenShare] leaves a text edit as it is. */
    sealed interface ShareIntent : EditorIntent

    /** Opens the share sheet and starts the export, unless the document is already exported. */
    data object OpenShare : ShareIntent

    /** [sourceUnreadable] when the export failed because the original photo could not be read. */
    data class ExportFinished(val ok: Boolean, val sourceUnreadable: Boolean = false) : ShareIntent

    data object RetryExport : ShareIntent

    /** The system share sheet has opened with the export. */
    data object ShareNow : ShareIntent

    /** The person picked a target in the system share sheet that [ShareNow] opened. */
    data object ShareTargetChosen : ShareIntent

    data object SaveToPhotos : ShareIntent

    data class SaveFinished(val ok: Boolean) : ShareIntent

    /** Takes "Saved" off the Save to Photos button. */
    data object SaveFeedbackEnded : ShareIntent

    data object CopyImage : ShareIntent

    data class CopyFinished(val ok: Boolean) : ShareIntent

    /** Takes "Copied" off the Copy button. */
    data object CopyFeedbackEnded : ShareIntent
}
