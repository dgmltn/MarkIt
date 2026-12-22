package com.dgmltn.markit.app.editor

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.LinearGradient
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Shader
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.data.render.BlurredPhoto
import com.dgmltn.markit.data.render.DrawMode
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.data.render.setOn
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Viewport
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark

private val CaretWidth = 2.dp
private const val CARET_BLINK_MILLIS = 530

/**
 * The photo and its marks, drawn through [mapping], which is null until the canvas has a size.
 * [preview] may be smaller than the image; it is stretched over the full-resolution image rect so
 * marks line up. A blinking caret follows the text of [caretMark]. [live] says a gesture is in
 * progress, so stickers are stretched rather than rendered again while they are resized. Stickers
 * not yet rendered at their size are drawn from a stand-in and redrawn once ready. Blur strokes
 * show a blurred copy of [preview], made when the first one is drawn.
 */
@Composable
fun EditorCanvas(
    preview: Bitmap,
    imageSize: Size,
    mapping: CanvasMapping?,
    document: EditorDocument,
    renderer: MarkRenderer,
    onIntent: (EditorIntent) -> Unit,
    modifier: Modifier = Modifier,
    caretMark: TextMark? = null,
    live: Boolean = false,
) {
    val latestMapping by rememberUpdatedState(mapping)
    val latestOnIntent by rememberUpdatedState(onIntent)
    val density = LocalDensity.current.density
    val imagePxPerViewPx = mapping?.imagePxPerViewPx
    LaunchedEffect(imagePxPerViewPx, density) {
        imagePxPerViewPx?.let { latestOnIntent(EditorIntent.ViewportChanged(it * density)) }
    }
    val caretAlpha = if (caretMark != null) rememberCaretBlink() else null
    val bitmapPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val imageToView = remember { Matrix() }
    val imageRect = remember { RectF() }
    val stickersReady = renderer.stickersReady.collectAsState()
    val blurred =
        remember(preview, imageSize) { lazy { BlurredPhoto.ofOrNull(preview, imageSize) } }
    val hasBlur = document.marks.any { it is StrokeMark && it.blur }
    Canvas(
        modifier =
            modifier.canvasGestures(
                viewToImage = { latestMapping?.viewToImage },
                onIntent = { latestOnIntent(it) },
            ),
    ) {
        val current = mapping ?: return@Canvas
        stickersReady.value
        drawIntoCanvas {
            val canvas = it.nativeCanvas
            current.imageToView.setOn(imageToView)
            imageRect.set(0f, 0f, imageSize.width, imageSize.height)
            drawPhotoAndMarks(
                canvas,
                current,
                imageToView,
                preview,
                imageRect,
                document,
                renderer,
                bitmapPaint,
                if (live) DrawMode.Gesture else DrawMode.Screen,
                if (hasBlur) blurred.value else null,
            )
            if (caretMark != null && caretAlpha != null && caretAlpha.value > 0f) {
                renderer.drawTextCaret(canvas, caretMark, imageToView, CaretWidth.toPx())
            }
        }
    }
}

/** The caret's opacity, on and off in turn; it runs only while it is in composition. */
@Composable
private fun rememberCaretBlink(): State<Float> =
    rememberInfiniteTransition(label = "caret")
        .animateFloat(
            initialValue = 1f,
            targetValue = 0f,
            animationSpec =
                infiniteRepeatable(
                    tween(CARET_BLINK_MILLIS, easing = { if (it < 0.5f) 0f else 1f }),
                    RepeatMode.Reverse,
                ),
            label = "caretAlpha",
        )

/** The cropped photo with its marks over it, as [mapping] and the same [imageToView] place them. */
@Suppress("LongParameterList")
internal fun drawPhotoAndMarks(
    canvas: Canvas,
    mapping: CanvasMapping,
    imageToView: Matrix,
    preview: Bitmap,
    imageRect: RectF,
    document: EditorDocument,
    renderer: MarkRenderer,
    bitmapPaint: Paint,
    mode: DrawMode,
    blurred: BlurredPhoto?,
) {
    canvas.save()
    mapping.clip?.let { canvas.clipRect(it.left, it.top, it.right, it.bottom) }
    canvas.save()
    canvas.concat(imageToView)
    canvas.drawBitmap(preview, null, imageRect, bitmapPaint)
    canvas.restore()
    renderer.draw(
        canvas,
        document,
        imageToView,
        mode = mode,
        blurred = blurred,
        imageSize = Size(imageRect.width(), imageRect.height()),
    )
    canvas.restore()
}

@Suppress("MagicNumber")
private fun previewPhoto(width: Int, height: Int): Bitmap {
    val bitmap = createBitmap(width, height)
    val paint =
        Paint().apply {
            shader =
                LinearGradient(
                    0f,
                    0f,
                    0f,
                    height.toFloat(),
                    0xFF1B2A55.toInt(),
                    0xFFFFC680.toInt(),
                    Shader.TileMode.CLAMP,
                )
        }
    Canvas(bitmap).drawRect(0f, 0f, width.toFloat(), height.toFloat(), paint)
    return bitmap
}

@Preview(heightDp = 560)
@Composable
private fun Preview_EditorCanvas_WithArrow() {
    val imageSize = Size(1560f, 2160f)
    val document =
        EditorDocument(
            source = ImageRef("content://preview"),
            transform = ImageTransform.full(imageSize),
            marks =
                listOf(
                    ArrowMark(
                        id = MarkId("arrow"),
                        start = Point(800f, 960f),
                        end = Point(1048f, 1500f),
                        bend = null,
                        head = ArrowHead.Filled,
                        color = Palette.Yellow,
                        width = 28f,
                    ),
                ),
        )
    MarkItPreview(padding = 0.dp) { PreviewCanvas(previewPhoto(390, 540), imageSize, document) }
}

@Composable
private fun PreviewCanvas(
    preview: Bitmap,
    imageSize: Size,
    document: EditorDocument,
) {
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val viewSize = with(LocalDensity.current) { Size(maxWidth.toPx(), maxHeight.toPx()) }
        val viewport = Viewport(imageSize, document.transform, viewSize)
        EditorCanvas(
            preview = preview,
            imageSize = imageSize,
            mapping =
                CanvasMapping(
                    viewport.imageToView,
                    viewport.imagePxPerViewPx,
                    viewport.contentRect,
                    null,
                ),
            document = document,
            renderer = MarkRenderer(StickerBitmapFactory()),
            onIntent = {},
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Preview(widthDp = 390, heightDp = 560)
@Composable
private fun Preview_EditorCanvas_Landscape() {
    val imageSize = Size(4000f, 3000f)
    val document =
        EditorDocument(ImageRef("content://preview"), ImageTransform.full(imageSize), emptyList())
    MarkItPreview(padding = 0.dp) { PreviewCanvas(previewPhoto(400, 300), imageSize, document) }
}
