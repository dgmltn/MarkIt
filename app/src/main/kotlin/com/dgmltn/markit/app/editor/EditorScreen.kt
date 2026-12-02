package com.dgmltn.markit.app.editor

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.ScreenState
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.share.ShareSheet
import com.dgmltn.markit.app.sticker.EmojiCatalog
import com.dgmltn.markit.app.sticker.StickerPickerSheet
import com.dgmltn.markit.app.sticker.loadEmojiCatalog
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.app.tray.CropTray
import com.dgmltn.markit.app.tray.DefaultSwatches
import com.dgmltn.markit.app.tray.DrawTray
import com.dgmltn.markit.app.tray.StickerTray
import com.dgmltn.markit.app.tray.TextTray
import com.dgmltn.markit.data.image.BitmapPixels
import com.dgmltn.markit.data.image.previewBitmap
import com.dgmltn.markit.data.render.AndroidTextMeasurer
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.domain.editor.CropAspect
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.EditorState
import com.dgmltn.markit.domain.editor.Ink
import com.dgmltn.markit.domain.editor.Sheet
import com.dgmltn.markit.domain.editor.Tool
import com.dgmltn.markit.domain.editor.initialEditorState
import com.dgmltn.markit.domain.editor.ink
import com.dgmltn.markit.domain.editor.reduce
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.withOpacity
import com.dgmltn.markit.domain.ports.DecodedImage
import com.dgmltn.markit.domain.ports.ImageFormat
import com.dgmltn.markit.domain.ports.TextMeasurer
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.koin.compose.koinInject

private val CropMargin = 24.dp

/** Where the editor goes once unsaved edits are discarded. */
private enum class Leaving {
    Close,
    PickAnother,
}

/**
 * The editor: top bar, canvas stage and panel, with the sticker picker, the share sheet and the
 * discard prompt over them. The prompt also asks before [ScreenState.Editing.incoming] replaces
 * unsaved edits. Back steps out of the text edit, selection or sheet first, and only then offers to
 * discard; Close commits a text edit as Back would and goes straight to that last step. The share
 * sheet's [onPickAnother] asks the same way before another photo is picked.
 */
@Composable
fun EditorScreen(
    state: ScreenState.Editing,
    onIntent: (EditorIntent) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
    onPickAnother: () -> Unit = {},
    onAcceptIncoming: () -> Unit = {},
    onDismissIncoming: () -> Unit = {},
    recentEmoji: ImmutableList<String> = persistentListOf(),
    swatches: ImmutableList<ArgbColor> = DefaultSwatches,
    onReplaceSwatch: (Int, ArgbColor) -> Unit = { _, _ -> },
    renderer: MarkRenderer = koinInject(),
    measurer: TextMeasurer = koinInject(),
) {
    val editor = state.editor
    val preview = remember(state.image) { state.image.previewBitmap }
    val context = LocalContext.current
    val catalog by
        produceState<EmojiCatalog?>(null, context) {
            value = withContext(Dispatchers.Default) { loadEmojiCatalog(context) }
        }
    var stageSize by remember { mutableStateOf(IntSize.Zero) }
    var sharePill by remember { mutableStateOf(Rect.Zero) }
    var discardingFor by rememberSaveable { mutableStateOf<Leaving?>(null) }
    val cropMargin = with(LocalDensity.current) { CropMargin.toPx() }
    val mapping =
        canvasMapping(
            editor,
            Size(stageSize.width.toFloat(), stageSize.height.toFloat()),
            cropMargin,
        )
    val leave = { leaving: Leaving ->
        when (leaving) {
            Leaving.Close -> onClose()
            Leaving.PickAnother -> onPickAnother()
        }
    }
    val requestLeave = { leaving: Leaving ->
        val dirty = editor.isDirtyOnceTextCommits
        if (editor.editingText != null) onIntent(EditorIntent.FinishTextEdit)
        if (dirty) discardingFor = leaving else leave(leaving)
    }
    val requestClose = { requestLeave(Leaving.Close) }
    BackHandler {
        when {
            editor.editingText != null -> onIntent(EditorIntent.FinishTextEdit)
            editor.selection != null -> onIntent(EditorIntent.Deselect)
            editor.sheet != null -> onIntent(EditorIntent.DismissSheet)
            else -> requestClose()
        }
    }
    Column(modifier = modifier.fillMaxSize().background(Tokens.Background)) {
        TopBar(
            canUndo = editor.history.canUndo,
            canRedo = editor.history.canRedo,
            onClose = requestClose,
            onUndo = { onIntent(EditorIntent.Undo) },
            onRedo = { onIntent(EditorIntent.Redo) },
            onShare = { onIntent(EditorIntent.OpenShare) },
            onShareBoundsChange = { sharePill = it },
        )
        EditorStage(
            editor = editor,
            preview = preview,
            mapping = mapping,
            renderer = renderer,
            measurer = measurer,
            avoid = sharePill,
            onIntent = onIntent,
            onSizeChange = { stageSize = it },
            modifier = Modifier.weight(1f).fillMaxWidth(),
        )
        Panel(activeTool = editor.tool, onSelectTool = { onIntent(EditorIntent.SelectTool(it)) }) {
            tool ->
            Tray(tool, editor, swatches, onReplaceSwatch, onIntent)
        }
    }
    if (editor.sheet == Sheet.StickerPicker) {
        StickerPickerSheet(
            catalog = catalog,
            recent = recentEmoji,
            onPick = { content ->
                val centre = Point(stageSize.width / 2f, stageSize.height / 2f)
                mapping?.let {
                    onIntent(EditorIntent.PlaceSticker(content, it.viewToImage.map(centre)))
                }
            },
            onDismiss = { onIntent(EditorIntent.DismissSheet) },
        )
    }
    if (editor.sheet == Sheet.Share) {
        ShareSheet(
            share = editor.share,
            onIntent = onIntent,
            onPickAnother = {
                onIntent(EditorIntent.DismissSheet)
                requestLeave(Leaving.PickAnother)
            },
        )
    }
    DiscardPrompt(
        incoming = state.incoming != null,
        leaving = discardingFor != null,
        onAcceptIncoming = {
            discardingFor = null
            onAcceptIncoming()
        },
        onDismissIncoming = {
            discardingFor = null
            onDismissIncoming()
        },
        onLeave = {
            discardingFor?.let(leave)
            discardingFor = null
        },
        onKeepEditing = { discardingFor = null },
    )
}

/** The tray for [tool], showing the selected mark's settings when one is selected. */
@Composable
private fun Tray(
    tool: Tool,
    editor: EditorState,
    swatches: ImmutableList<ArgbColor>,
    onReplaceSwatch: (Int, ArgbColor) -> Unit,
    onIntent: (EditorIntent) -> Unit,
) {
    val selected = editor.selection?.let { id -> editor.document.marks.firstOrNull { it.id == id } }
    when (tool) {
        Tool.Crop ->
            CropTray(
                aspect = editor.crop?.aspect ?: CropAspect.Free,
                onAspectChange = { onIntent(EditorIntent.CropSetAspect(it)) },
                onRotate = { onIntent(EditorIntent.CropRotate) },
                onFlip = { onIntent(EditorIntent.CropFlip) },
                onReset = { onIntent(EditorIntent.CropReset) },
            )
        Tool.Pen,
        Tool.Arrow -> DrawToolTray(tool, editor, selected, swatches, onReplaceSwatch, onIntent)
        Tool.Text -> {
            val text = selected as? TextMark
            TextTray(
                color = text?.color ?: editor.styles.getValue(Tool.Text).color,
                style = text?.style ?: editor.textStyle,
                canDelete = text != null,
                swatches = swatches,
                onReplaceSwatch = onReplaceSwatch,
                onColorChange = { onIntent(EditorIntent.SetColor(it)) },
                onStyleChange = { onIntent(EditorIntent.SetTextStyle(it)) },
                onDelete = { onIntent(EditorIntent.Delete) },
            )
        }
        Tool.Sticker -> {
            val sticker = selected as? StickerMark
            if (sticker == null) {
                AddStickerButton(onClick = { onIntent(EditorIntent.SelectTool(Tool.Sticker)) })
            } else {
                StickerTray(
                    outlineColor = sticker.outline.color,
                    swatches = swatches,
                    onReplaceSwatch = onReplaceSwatch,
                    outlineWidthDp =
                        editor.wholeDp(sticker.outline.width).takeIf { sticker.outline.enabled },
                    onOutlineColorChange = { onIntent(EditorIntent.SetOutlineColor(it)) },
                    onWidthChange = { onIntent(EditorIntent.PreviewOutlineWidth(it)) },
                    onWidthCommit = { onIntent(EditorIntent.SetOutlineWidth(it)) },
                )
            }
        }
    }
}

/** The Pen or Arrow tray, showing the selected stroke or arrow when there is one. */
@Composable
private fun DrawToolTray(
    tool: Tool,
    editor: EditorState,
    selected: Mark?,
    swatches: ImmutableList<ArgbColor>,
    onReplaceSwatch: (Int, ArgbColor) -> Unit,
    onIntent: (EditorIntent) -> Unit,
) {
    val stroke = selected as? StrokeMark
    val arrow = selected as? ArrowMark
    val mark = stroke ?: arrow
    val styleTool =
        when {
            stroke != null -> Tool.Pen
            arrow != null -> Tool.Arrow
            else -> tool
        }
    val style = editor.styles.getValue(styleTool)
    val ink = mark?.ink ?: style.ink
    val color = (stroke?.color ?: arrow?.color)?.withOpacity(1f) ?: style.color
    val dotColor = { dot: Ink ->
        val keepsColor = mark != null && ink != Ink.Blur
        if (keepsColor) color else style.styleOf(dot).color
    }
    val isPen = styleTool == Tool.Pen
    DrawTray(
        ink = ink,
        color = color,
        solidColor = dotColor(Ink.Solid),
        highlightColor = dotColor(Ink.Highlight),
        canBlur = isPen,
        swatches = swatches,
        onReplaceSwatch = onReplaceSwatch,
        widthDp = (stroke?.width ?: arrow?.width)?.let(editor::wholeDp) ?: style.widthDp,
        thicknessDescription =
            stringResource(if (isPen) R.string.pen_thickness else R.string.arrow_thickness),
        onInkChange = { onIntent(EditorIntent.SetInk(it)) },
        onColorChange = { onIntent(EditorIntent.SetColor(it)) },
        onWidthChange = { onIntent(EditorIntent.PreviewWidth(it)) },
        onWidthCommit = { onIntent(EditorIntent.SetWidth(it)) },
    )
}

/** [imagePx] as the whole number of dp a slider shows. */
private fun EditorState.wholeDp(imagePx: Float): Float =
    (imagePx / imagePxPerDp).roundToInt().toFloat()

/** Reopens the sticker picker when the Sticker tool has nothing selected. */
@Composable
private fun AddStickerButton(
    onClick: () -> Unit,
) {
    Box(Modifier.fillMaxWidth().height(94.dp), contentAlignment = Alignment.Center) {
        Row(
            modifier =
                Modifier.height(44.dp)
                    .clip(CircleShape)
                    .background(Tokens.NeutralContainer)
                    .clickable(role = Role.Button, onClick = onClick)
                    .padding(horizontal = 18.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Icon(
                MarkItIcons.Sticker,
                contentDescription = null,
                Modifier.size(20.dp),
                tint = Tokens.Text,
            )
            Text(
                stringResource(R.string.add_sticker),
                color = Tokens.Text,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Suppress("MagicNumber")
private fun previewState(tool: Tool, drawn: Boolean): ScreenState.Editing {
    val imageSize = Size(1560f, 2160f)
    val document =
        EditorDocument(ImageRef("content://preview"), ImageTransform.full(imageSize), emptyList())
    val bitmap = createBitmap(39, 54).apply { eraseColor(0xFF5B4A7A.toInt()) }
    val stroke =
        listOf(
            EditorIntent.DragStart(Point(600f, 800f)),
            EditorIntent.DragMove(Point(900f, 1000f)),
            EditorIntent.DragMove(Point(1100f, 1500f)),
            EditorIntent.DragEnd,
        )
    val intents =
        listOf(EditorIntent.ViewportChanged(4f), EditorIntent.SelectTool(tool)) +
            if (drawn) stroke else emptyList()
    var next = 0
    val editor =
        intents.fold(initialEditorState(document, imageSize)) { state, intent ->
            reduce(state, intent, { _, _, _ -> Size(0f, 0f) }) { MarkId("m${next++}") }
        }
    val image = DecodedImage(document.source, imageSize, ImageFormat.Jpeg, BitmapPixels(bitmap))
    return ScreenState.Editing(editor, image)
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun Preview_EditorScreen_PenEmpty() {
    MarkItPreview(padding = 0.dp) {
        EditorScreen(
            state = previewState(Tool.Pen, drawn = false),
            onIntent = {},
            onClose = {},
            renderer = MarkRenderer(StickerBitmapFactory()),
            measurer = AndroidTextMeasurer(),
        )
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun Preview_EditorScreen_ArrowDrawn() {
    MarkItPreview(padding = 0.dp) {
        EditorScreen(
            state = previewState(Tool.Arrow, drawn = true),
            onIntent = {},
            onClose = {},
            renderer = MarkRenderer(StickerBitmapFactory()),
            measurer = AndroidTextMeasurer(),
        )
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun Preview_EditorScreen_Crop() {
    MarkItPreview(padding = 0.dp) {
        EditorScreen(
            state = previewState(Tool.Crop, drawn = false),
            onIntent = {},
            onClose = {},
            renderer = MarkRenderer(StickerBitmapFactory()),
            measurer = AndroidTextMeasurer(),
        )
    }
}
