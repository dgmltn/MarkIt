package com.dgmltn.markit.app.editor

import android.graphics.Bitmap
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.EditorState
import com.dgmltn.markit.domain.editor.Hint
import com.dgmltn.markit.domain.editor.canCover
import com.dgmltn.markit.domain.marks.selectionHandles
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.Cover
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.cover
import com.dgmltn.markit.domain.ports.TextMeasurer
import kotlin.math.max
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

private val BarGap = 12.dp
private val ImeClearance = 16.dp
private val HintInset = 14.dp

/** Covers the rotate handle, the largest piece of selection chrome. */
private val ChromeReach = 15.dp

/**
 * The canvas with everything drawn over it: crop frame, selection chrome, floating bar, and the
 * hint at the bottom of the photo. While text is typed, the stage slides up just far enough to keep
 * the mark above the keyboard. [avoid] is a window rect the floating bar must not cover.
 */
@Suppress("LongParameterList")
@Composable
fun EditorStage(
    editor: EditorState,
    preview: Bitmap,
    mapping: CanvasMapping?,
    renderer: MarkRenderer,
    measurer: TextMeasurer,
    avoid: Rect,
    onIntent: (EditorIntent) -> Unit,
    onSizeChange: (IntSize) -> Unit,
    modifier: Modifier = Modifier,
) {
    var stageInWindow by remember { mutableStateOf(Rect.Zero) }
    val reach = with(LocalDensity.current) { ChromeReach.toPx() }
    val marks = stageMarks(editor, mapping, measurer, reach)
    val editing = marks.editing
    val shift = imeShift(marks.chrome.takeIf { editing != null }, stageInWindow)
    Box(
        modifier =
            modifier.clipToBounds().onSizeChanged(onSizeChange).onGloballyPositioned {
                stageInWindow = it.boundsInWindow()
            },
    ) {
        Box(Modifier.fillMaxSize().graphicsLayer { translationY = -shift }) {
            EditorCanvas(
                preview = preview,
                imageSize = editor.imageSize,
                mapping = mapping,
                document = editor.document,
                renderer = renderer,
                onIntent = onIntent,
                modifier = Modifier.fillMaxSize(),
                caretMark = editing,
                live = editor.gesture != null,
            )
            val frame = mapping?.frame
            if (frame != null) {
                val bandHeight = with(LocalDensity.current) { ExclusionBandHeight.toPx() }
                CropOverlay(
                    frame = Rect(frame.left, frame.top, frame.right, frame.bottom),
                    modifier = Modifier.cropGestureExclusion(frame.top, frame.bottom, bandHeight),
                )
            }
            val selected = marks.selected
            val handles = marks.handles
            val chrome = marks.chrome
            if (selected != null && handles != null && chrome != null) {
                SelectionChrome(
                    selected = selected,
                    handles = handles,
                    chrome = chrome,
                    showBar = editor.gesture == null && editing == null,
                    avoid = avoid.translate(-stageInWindow.topLeft),
                    editor = editor,
                    onIntent = onIntent,
                )
            }
        }
        editor.hint?.let {
            PhotoHint(
                hint = it,
                belowPhoto = mapping?.clip?.let { photo -> stageInWindow.height - photo.bottom },
                modifier = Modifier.align(Alignment.BottomCenter),
            )
        }
        if (editing != null) {
            key(editing.id) {
                TextEntry(
                    initialText = editing.text,
                    onTextChange = { onIntent(EditorIntent.TextChanged(it)) },
                    onKeyboardDismiss = { onIntent(EditorIntent.FinishTextEdit) },
                )
            }
        }
    }
}

/**
 * The marks the stage draws chrome for: the [selected] one with its view-space [handles] and the
 * [chrome] rect they span, and the text mark being typed into, if any.
 */
private class StageMarks(
    val selected: Mark?,
    val editing: TextMark?,
    val handles: ImmutableList<PlacedHandle>?,
    val chrome: Rect?,
)

/** [reach] (view px) widens the handles' bounds to cover the rotate handle. */
private fun stageMarks(
    editor: EditorState,
    mapping: CanvasMapping?,
    measurer: TextMeasurer,
    reach: Float,
): StageMarks {
    val marks = editor.document.marks
    val selected = editor.selection?.let { id -> marks.firstOrNull { it.id == id } }
    val editing = editor.editingText?.let { id -> marks.firstOrNull { it.id == id } } as? TextMark
    val handles =
        if (selected == null || mapping == null || editor.crop != null) null
        else placedHandles(selected, editor, mapping, measurer)
    return StageMarks(selected, editing, handles, handles?.bounds()?.inflate(reach))
}

/** The [hint] chip, lifted [belowPhoto] px so it sits on the photo rather than the letterbox. */
@Composable
private fun PhotoHint(
    hint: Hint,
    belowPhoto: Float?,
    modifier: Modifier = Modifier,
) {
    val lift = with(LocalDensity.current) { max(0f, belowPhoto ?: 0f).toDp() }
    HintChip(
        text = stringResource(hint.text),
        modifier = modifier.padding(bottom = HintInset + lift),
    )
}

/** The handles of [selected], and its floating bar when [showBar], placed by [chrome]. */
@Suppress("LongParameterList")
@Composable
private fun SelectionChrome(
    selected: Mark,
    handles: ImmutableList<PlacedHandle>,
    chrome: Rect,
    showBar: Boolean,
    avoid: Rect,
    editor: EditorState,
    onIntent: (EditorIntent) -> Unit,
) {
    SelectionOverlay(style = selected.selectionStyle, handles = handles)
    if (showBar) {
        FloatingBarPlacement(
            selection = chrome,
            avoid = avoid,
            gap = BarGap,
            modifier = Modifier.fillMaxSize(),
        ) {
            FloatingActionBar(barActions(selected, editor, onIntent))
        }
    }
}

/** How far up to slide the stage so [chrome] (stage px) clears the keyboard. */
@Composable
private fun imeShift(chrome: Rect?, stageInWindow: Rect): Float {
    val density = LocalDensity.current
    val imeHeight = WindowInsets.ime.getBottom(density)
    if (chrome == null || imeHeight == 0) return 0f
    val imeTop = LocalWindowInfo.current.containerSize.height - imeHeight
    val clearance = with(density) { ImeClearance.toPx() }
    return max(0f, stageInWindow.top + chrome.bottom + clearance - imeTop)
}

private fun placedHandles(
    mark: Mark,
    editor: EditorState,
    mapping: CanvasMapping,
    measurer: TextMeasurer,
): ImmutableList<PlacedHandle> =
    selectionHandles(mark, measurer, editor.imagePxPerDp, editor.showBend)
        .map { handle ->
            val view = mapping.imageToView.map(handle.position)
            PlacedHandle(handle.kind, Offset(view.x, view.y))
        }
        .toImmutableList()

private fun List<PlacedHandle>.bounds(): Rect =
    Rect(
        left = minOf { it.position.x },
        top = minOf { it.position.y },
        right = maxOf { it.position.x },
        bottom = maxOf { it.position.y },
    )

private val Mark.selectionStyle: SelectionStyle
    get() =
        when (this) {
            is StrokeMark -> SelectionStyle.Shape
            is ArrowMark -> SelectionStyle.Arrow
            is TextMark -> SelectionStyle.Text
            is StickerMark -> SelectionStyle.Sticker
        }

private val Hint.text: Int
    get() =
        when (this) {
            Hint.Shape -> R.string.hint_shape
            Hint.Arrow -> R.string.hint_arrow
            Hint.Swatches -> R.string.hint_swatches
        }

/** The floating bar's buttons for [mark], per the spec's section 6. */
@Composable
private fun barActions(
    mark: Mark,
    editor: EditorState,
    onIntent: (EditorIntent) -> Unit,
): ImmutableList<BarAction> {
    val duplicate =
        BarAction(
            MarkItIcons.Duplicate,
            stringResource(R.string.duplicate),
            { onIntent(EditorIntent.Duplicate) },
        )
    val front =
        BarAction(
            MarkItIcons.BringToFront,
            stringResource(R.string.bring_to_front),
            { onIntent(EditorIntent.BringToFront) },
        )
    val delete =
        BarAction(
            MarkItIcons.Trash,
            stringResource(R.string.delete),
            { onIntent(EditorIntent.Delete) },
        )
    return when (mark) {
        is StrokeMark ->
            persistentListOf(
                BarAction(
                    icon = mark.cover.icon,
                    label = stringResource(mark.cover.label),
                    onClick = { onIntent(EditorIntent.CycleCover) },
                    enabled = remember(mark.points) { editor.canCover },
                    active = mark.cover != Cover.Line,
                ),
                duplicate,
                front,
                delete,
            )
        is ArrowMark ->
            persistentListOf(
                BarAction(
                    mark.startHead.startIcon,
                    stringResource(R.string.start_head),
                    { onIntent(EditorIntent.CycleStartHead) },
                ),
                BarAction(
                    icon = MarkItIcons.Curve,
                    label = stringResource(R.string.curve),
                    onClick = { onIntent(EditorIntent.ToggleCurve) },
                    active = editor.curveActive(mark),
                ),
                BarAction(
                    mark.head.endIcon,
                    stringResource(R.string.end_head),
                    { onIntent(EditorIntent.CycleEndHead) },
                ),
                duplicate,
                delete,
            )
        is TextMark -> persistentListOf(duplicate, front, delete)
        is StickerMark ->
            persistentListOf(
                BarAction(
                    MarkItIcons.FlipSticker,
                    stringResource(R.string.flip),
                    { onIntent(EditorIntent.FlipSticker) },
                ),
                duplicate,
                delete,
            )
    }
}

private val ArrowHead.startIcon: ImageVector
    get() =
        when (this) {
            ArrowHead.Filled -> MarkItIcons.StartHeadFilled
            ArrowHead.Open -> MarkItIcons.StartHeadOpen
            ArrowHead.None -> MarkItIcons.StartHeadNone
            ArrowHead.FilledReversed -> MarkItIcons.StartHeadFilledReversed
            ArrowHead.OpenReversed -> MarkItIcons.StartHeadOpenReversed
        }

private val ArrowHead.endIcon: ImageVector
    get() =
        when (this) {
            ArrowHead.Filled -> MarkItIcons.EndHeadFilled
            ArrowHead.Open -> MarkItIcons.EndHeadOpen
            ArrowHead.None -> MarkItIcons.EndHeadNone
            ArrowHead.FilledReversed -> MarkItIcons.EndHeadFilledReversed
            ArrowHead.OpenReversed -> MarkItIcons.EndHeadOpenReversed
        }

private val Cover.icon: ImageVector
    get() =
        when (this) {
            Cover.Line -> MarkItIcons.CoverLine
            Cover.Inside -> MarkItIcons.CoverInside
            Cover.Outside -> MarkItIcons.CoverOutside
        }

@get:StringRes
private val Cover.label: Int
    get() =
        when (this) {
            Cover.Line -> R.string.cover_line
            Cover.Inside -> R.string.cover_inside
            Cover.Outside -> R.string.cover_outside
        }
