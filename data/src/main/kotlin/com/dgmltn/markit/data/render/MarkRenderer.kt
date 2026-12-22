package com.dgmltn.markit.data.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.marks.ArrowShape
import com.dgmltn.markit.domain.marks.ArrowTip
import com.dgmltn.markit.domain.marks.arrowShape
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import java.util.WeakHashMap
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow

private const val NO_BLUR_GREY = 0xFF808080.toInt()

/**
 * Whether a draw must be exact, or may show a sticker from a stand-in while its exact one renders.
 */
enum class DrawMode {
    /** Every sticker is rendered exactly before it is drawn, as an export needs. */
    Exact,

    /** A sticker not yet rendered at its size is stretched from a stand-in and rendered behind. */
    Screen,

    /** As [Screen], but a resized sticker waits for the gesture to end before rendering. */
    Gesture,
}

/**
 * Draws a document's marks, for both the screen and the export, so the two look the same. The
 * caller draws the photo and sets the clip.
 */
class MarkRenderer(private val stickers: StickerBitmapFactory) {
    /** Ticks when a sticker drawn from a stand-in has its exact bitmap, so draw again. */
    val stickersReady: StateFlow<Int>
        get() = stickers.ready

    /** Lets go of every cached sticker bitmap, such as after running out of memory. */
    fun releaseStickers() {
        stickers.releaseAll()
    }

    /**
     * Draws every mark but [hidden], in order, through [imageToCanvas] (image space to canvas).
     * [mode] says whether a sticker may be drawn from a stand-in; see [DrawMode]. A blur stroke
     * shows [blurred], made from the photo the caller drew, and solid grey without it. Inverted
     * strokes come first, so they cover the photo, whose size is [imageSize], but no other mark.
     */
    @Suppress("LongParameterList")
    fun draw(
        canvas: Canvas,
        document: EditorDocument,
        imageToCanvas: Matrix,
        hidden: MarkId? = null,
        mode: DrawMode = DrawMode.Exact,
        blurred: BlurredPhoto? = null,
        imageSize: Size? = null,
    ) {
        val pixelScale = imageToCanvas.pixelScale()
        val frame = if (mode == DrawMode.Exact) null else StickerBitmapFactory.Frame(mode)
        canvas.save()
        canvas.concat(imageToCanvas)
        val (inverted, others) = document.marks.filter { it.id != hidden }.partition { it.inverts }
        val photo =
            imageSize?.let { RectF(0f, 0f, it.width, it.height) } ?: RectF(canvas.clipBounds)
        drawInverted(canvas, inverted.filterIsInstance<StrokeMark>(), photo, blurred)
        for (mark in others) {
            drawMark(canvas, mark, pixelScale, frame, blurred)
        }
        canvas.restore()
        frame?.let(stickers::finish)
    }

    /**
     * Draws a [widthPx]-wide caret after the last character of [mark], in the colour its text is
     * drawn in. [imageToCanvas] is the whole image-to-canvas matrix.
     */
    fun drawTextCaret(canvas: Canvas, mark: TextMark, imageToCanvas: Matrix, widthPx: Float) {
        val (top, bottom) = textCaret(mark)
        val scratch = drawScratch.get()
        val localToCanvas =
            mark.transform.toAffine().setOn(scratch.local).apply { postConcat(imageToCanvas) }
        val ends = floatArrayOf(top.x, top.y, bottom.x, bottom.y).also(localToCanvas::mapPoints)
        canvas.drawLines(ends, scratch.stroke(textInk(mark), widthPx))
    }

    private fun drawMark(
        canvas: Canvas,
        mark: Mark,
        pixelScale: Float,
        frame: StickerBitmapFactory.Frame?,
        blurred: BlurredPhoto?,
    ) {
        when (mark) {
            is StrokeMark -> drawStroke(canvas, mark, blurred)
            is ArrowMark -> drawArrow(canvas, mark)
            is TextMark ->
                inLocalSpace(canvas, mark.transform) { TextMarkPainter.draw(canvas, mark) }
            is StickerMark -> drawSticker(canvas, mark, pixelScale, frame)
        }
    }

    /** The points move with the transform; the width stays in image pixels. */
    private fun drawStroke(canvas: Canvas, mark: StrokeMark, blurred: BlurredPhoto?) {
        if (mark.points.isEmpty()) return
        val scratch = drawScratch.get()
        val affine = mark.transform.toAffine()
        val path = scratch.path.tracing(mark.points.map(affine::map))
        when {
            mark.blur -> drawBlurStroke(canvas, mark, path, blurred)
            mark.fill -> drawFilledStroke(canvas, mark, path)
            else -> canvas.drawPath(path, scratch.stroke(mark.color.argb, mark.width))
        }
    }

    private fun drawArrow(canvas: Canvas, mark: ArrowMark) {
        val shape = arrowShape(mark)
        val scratch = drawScratch.get()
        val bounds =
            scratch.bounds.apply {
                set(mark.start.x, mark.start.y, mark.start.x, mark.start.y)
                val points = shape.start.barbs + shape.end.barbs + listOfNotNull(shape.control)
                for (point in points) union(point.x, point.y)
            }
        canvas.asOneTint(mark.color.argb, bounds.outsetBy(mark.width)) { color ->
            drawArrow(canvas, mark, shape, color)
        }
    }

    private fun drawArrow(
        canvas: Canvas,
        mark: ArrowMark,
        shape: ArrowShape,
        color: Int,
    ) {
        val scratch = drawScratch.get()
        val stroke = scratch.stroke(color, mark.width)
        val shaftStart = shape.start.shaftStop(mark.startHead)
        val shaftEnd = shape.end.shaftStop(mark.head)
        val shaft =
            scratch.path.apply {
                rewind()
                moveTo(shaftStart.x, shaftStart.y)
                val control = shape.control
                if (control == null) {
                    lineTo(shaftEnd.x, shaftEnd.y)
                } else {
                    quadTo(control.x, control.y, shaftEnd.x, shaftEnd.y)
                }
            }
        canvas.drawPath(shaft, stroke)
        canvas.drawHead(scratch, shape.start, mark.startHead, stroke)
        canvas.drawHead(scratch, shape.end, mark.head, stroke)
    }

    private fun drawSticker(
        canvas: Canvas,
        mark: StickerMark,
        pixelScale: Float,
        frame: StickerBitmapFactory.Frame?,
    ) {
        val layers = stickers.sticker(mark, pixelScale, frame)
        val target = stickerLayout(mark, pixelScale)
        inLocalSpace(canvas, mark.transform) { canvas.drawStickerLayers(layers, mark, target) }
    }

    private inline fun inLocalSpace(canvas: Canvas, transform: Transform2D, block: () -> Unit) {
        canvas.save()
        canvas.concat(transform.toAffine().setOn(drawScratch.get().local))
        block()
        canvas.restore()
    }
}

/**
 * Paints, paths and a matrix reused from mark to mark. A canvas copies what it is given when it
 * records a draw, so each is free again once the draw call returns. The screen draws on the main
 * thread while an export draws on another, so each thread has its own set.
 */
internal class DrawScratch {
    private val strokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    private val blurPaint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG).apply {
            color = NO_BLUR_GREY
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    val path = Path()
    val closed = Path()
    val local = Matrix()
    val bounds = RectF()
    private val enclosures = WeakHashMap<List<Point>, Enclosure>()

    /** The enclosure of [points], kept for as long as they are, as a mark is drawn every frame. */
    fun enclosureOf(points: List<Point>): Enclosure =
        enclosures.getOrPut(points) { Enclosure(points) }

    fun stroke(color: Int, width: Float): Paint = strokePaint.apply {
        this.color = color
        strokeWidth = width
    }

    fun fill(color: Int): Paint = fillPaint.apply { this.color = color }

    /** Paints [blurred] in place of the photo, always opaque, or solid grey when there is none. */
    fun blur(blurred: BlurredPhoto?, width: Float, style: Paint.Style): Paint = blurPaint.apply {
        shader = blurred?.shader
        this.style = style
        strokeWidth = width
    }
}

internal val drawScratch = ThreadLocal.withInitial { DrawScratch() }

/** Replaces this path with a polyline through [points]; a single point makes a dot. */
/** The open barbs meet only at the tip, so the shaft runs all the way there. */
private fun ArrowTip.shaftStop(head: ArrowHead): Point =
    if (head == ArrowHead.Open) tip else shaftEnd

private fun Canvas.drawHead(
    scratch: DrawScratch,
    tip: ArrowTip,
    head: ArrowHead,
    stroke: Paint,
) {
    when (head) {
        ArrowHead.Filled,
        ArrowHead.FilledReversed ->
            drawPath(
                scratch.closed.tracing(tip.barbs).apply { close() },
                scratch.fill(stroke.color),
            )
        ArrowHead.Open,
        ArrowHead.OpenReversed -> drawPath(scratch.closed.tracing(tip.barbs), stroke)
        ArrowHead.None -> Unit
    }
}

internal fun Path.tracing(points: List<Point>): Path = apply {
    rewind()
    val first = points.first()
    moveTo(first.x, first.y)
    if (points.size == 1) lineTo(first.x, first.y)
    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
}

internal const val OPAQUE_ALPHA = 0xFF

internal fun RectF.outsetBy(margin: Float): RectF = apply { inset(-margin, -margin) }

/**
 * Runs [draw] with [argb] made opaque and fades the result to its alpha as a whole, so the shapes a
 * see-through mark is made of do not darken where they overlap. An opaque mark is drawn directly.
 */
internal inline fun Canvas.asOneTint(argb: Int, bounds: RectF, draw: (color: Int) -> Unit) {
    val alpha = Color.alpha(argb)
    if (alpha == OPAQUE_ALPHA) return draw(argb)
    val layer = saveLayerAlpha(bounds, alpha)
    draw(argb or Color.BLACK)
    restoreToCount(layer)
}

internal fun Int.withAlphaShare(share: Float): Int =
    Color.argb(
        (Color.alpha(this) * share).roundToInt(),
        Color.red(this),
        Color.green(this),
        Color.blue(this),
    )
