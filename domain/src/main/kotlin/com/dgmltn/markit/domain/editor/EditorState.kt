package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.marks.showsBendHandle
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.TextStyleKind
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import com.dgmltn.markit.domain.ports.EXTRA_SWATCHES

enum class Tool {
    Crop,
    Pen,
    Arrow,
    Text,
    Sticker,
}

/** [color] is opaque whatever the ink. [widthDp] is screen-relative. */
data class InkStyle(val color: ArgbColor, val widthDp: Float = ToolStyle.DEFAULT_WIDTH_DP)

/**
 * The [ink] a tool paints with, and the colour and width each of its [inks] remembers. Widths are
 * in [MIN_WIDTH_DP]..[MAX_WIDTH_DP].
 */
data class ToolStyle(val inks: Map<Ink, InkStyle>, val ink: Ink = Ink.Solid) {
    val color: ArgbColor
        get() = styleOf(ink).color

    val widthDp: Float
        get() = styleOf(ink).widthDp

    fun styleOf(ink: Ink): InkStyle = inks.getValue(ink)

    fun edited(ink: Ink = this.ink, edit: (InkStyle) -> InkStyle): ToolStyle =
        copy(inks = inks + (ink to edit(styleOf(ink))))

    companion object {
        const val MIN_WIDTH_DP = 1f
        const val MAX_WIDTH_DP = 24f
        const val DEFAULT_WIDTH_DP = 8f
        const val HIGHLIGHTER_WIDTH_DP = 20f
    }
}

@Suppress("MagicNumber")
enum class CropAspect(val ratio: Float?) {
    Free(null),
    Square(1f),
    FourThree(4f / 3),
    ThreeFour(3f / 4),
    SixteenNine(16f / 9),
}

/** A part of the crop frame, named by where it sits on screen. */
enum class CropHandle {
    TopLeft,
    Top,
    TopRight,
    Right,
    BottomRight,
    Bottom,
    BottomLeft,
    Left,
    Body,
}

data class CropSession(val transform: ImageTransform, val aspect: CropAspect = CropAspect.Free)

enum class Hint {
    Shape,
    Arrow,
    Swatches,
}

enum class Sheet {
    StickerPicker,
    Share,
}

enum class ActionStatus {
    Idle,
    Working,
    Done,
    Failed,
}

/** [sourceUnreadable] when the export failed because the original photo can no longer be read. */
data class ShareState(
    val export: ActionStatus = ActionStatus.Idle,
    val save: ActionStatus = ActionStatus.Idle,
    val copy: ActionStatus = ActionStatus.Idle,
    val sourceUnreadable: Boolean = false,
)

/** A touch interaction in progress. Its [live] document is shown but never enters history. */
sealed interface Gesture {
    val live: EditorDocument
}

data class EditorState(
    val history: History<EditorDocument>,
    val imageSize: Size,
    val imagePxPerDp: Float = 1f,
    val tool: Tool = Tool.Crop,
    val styles: Map<Tool, ToolStyle>,
    val textStyle: TextStyleKind = TextStyleKind.Box,
    val selection: MarkId? = null,
    val gesture: Gesture? = null,
    val crop: CropSession? = null,
    val editingText: MarkId? = null,
    val sheet: Sheet? = null,
    /** Curve is showing the bend handle of the selected arrow while it is straight. */
    val showBend: Boolean = false,
    val hint: Hint? = null,
    val seenHints: Set<Hint> = emptySet(),
    /** The document as last loaded or exported. */
    val cleanDocument: EditorDocument,
    val share: ShareState = ShareState(),
) {
    val document: EditorDocument
        get() = gesture?.live ?: history.present

    val isDirty: Boolean
        get() = history.present != cleanDocument

    /** [isDirty] as it will be once a text edit in progress is committed. */
    val isDirtyOnceTextCommits: Boolean
        get() = settleTextEdit().isDirty

    /** Whether Curve reads as on, and the bend handle shows, for [arrow]. */
    fun curveActive(arrow: ArrowMark): Boolean = arrow.showsBendHandle(showBend)
}

/**
 * [cleanDocument] is the unedited photo, which differs from [document] when restoring an edit. The
 * tools start in the first of the Pen's [swatches] or, for all but the solid Pen, the second.
 */
fun initialEditorState(
    document: EditorDocument,
    imageSize: Size,
    cleanDocument: EditorDocument = document,
    swatches: List<ArgbColor> = DEFAULT_SWATCHES,
): EditorState {
    val (first, second) = swatches.drop(EXTRA_SWATCHES)
    return EditorState(
        history = History.of(document),
        imageSize = imageSize,
        crop = CropSession(document.transform),
        styles =
            mapOf(
                Tool.Pen to
                    ToolStyle(
                        mapOf(
                            Ink.Solid to InkStyle(first),
                            Ink.Highlight to InkStyle(second, ToolStyle.HIGHLIGHTER_WIDTH_DP),
                            Ink.Blur to InkStyle(first, ToolStyle.MAX_WIDTH_DP),
                        ),
                    ),
                Tool.Arrow to
                    ToolStyle(
                        mapOf(Ink.Solid to InkStyle(second), Ink.Highlight to InkStyle(second)),
                    ),
                Tool.Text to ToolStyle(mapOf(Ink.Solid to InkStyle(second))),
            ),
        cleanDocument = cleanDocument,
    )
}
