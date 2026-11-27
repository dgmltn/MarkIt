package com.dgmltn.markit.data.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Path
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.marks.arrowShape
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import kotlin.math.roundToInt
import kotlinx.coroutines.flow.StateFlow

private const val FILL_ALPHA_SHARE = 0.25f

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
     * [mode] says whether a sticker may be drawn from a stand-in; see [DrawMode].
     */
    fun draw(
        canvas: Canvas,
        document: EditorDocument,
        imageToCanvas: Matrix,
        hidden: MarkId? = null,
        mode: DrawMode = DrawMode.Exact,
    ) {
        val pixelScale = imageToCanvas.pixelScale()
        val frame = if (mode == DrawMode.Exact) null else StickerBitmapFactory.Frame(mode)
        canvas.save()
        canvas.concat(imageToCanvas)
        for (mark in document.marks) {
            if (mark.id != hidden) drawMark(canvas, mark, pixelScale, frame)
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
    ) {
        when (mark) {
            is StrokeMark -> drawStroke(canvas, mark)
            is ArrowMark -> drawArrow(canvas, mark)
            is TextMark ->
                inLocalSpace(canvas, mark.transform) { TextMarkPainter.draw(canvas, mark) }
            is StickerMark -> drawSticker(canvas, mark, pixelScale, frame)
        }
    }

    /** The points move with the transform; the width stays in image pixels. */
    private fun drawStroke(canvas: Canvas, mark: StrokeMark) {
        if (mark.points.isEmpty()) return
        val scratch = drawScratch.get()
        val affine = mark.transform.toAffine()
        val path = scratch.path.tracing(mark.points.map(affine::map))
        if (mark.fill) {
            val closed = scratch.closed.apply { set(path) }.apply { close() }
            canvas.drawPath(closed, scratch.fill(mark.color.argb.withAlphaShare(FILL_ALPHA_SHARE)))
        }
        canvas.drawPath(path, scratch.stroke(mark.color.argb, mark.width))
    }

    private fun drawArrow(canvas: Canvas, mark: ArrowMark) {
        val shape = arrowShape(mark)
        val scratch = drawScratch.get()
        val stroke = scratch.stroke(mark.color.argb, mark.width)
        // The open barbs meet only at the tip, so the shaft runs all the way there.
        val shaftEnd = if (mark.head == ArrowHead.Open) shape.tip else shape.shaftEnd
        val shaft =
            scratch.path.apply {
                rewind()
                moveTo(mark.start.x, mark.start.y)
                val control = shape.control
                if (control == null) {
                    lineTo(shaftEnd.x, shaftEnd.y)
                } else {
                    quadTo(control.x, control.y, shaftEnd.x, shaftEnd.y)
                }
            }
        canvas.drawPath(shaft, stroke)
        val barbs = listOf(shape.left, shape.tip, shape.right)
        when (mark.head) {
            ArrowHead.Filled -> {
                val head = scratch.closed.tracing(barbs).apply { close() }
                canvas.drawPath(head, scratch.fill(mark.color.argb))
            }
            ArrowHead.Open -> canvas.drawPath(scratch.closed.tracing(barbs), stroke)
            ArrowHead.None -> Unit
        }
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
private class DrawScratch {
    private val strokePaint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG)
    val path = Path()
    val closed = Path()
    val local = Matrix()

    fun stroke(color: Int, width: Float): Paint = strokePaint.apply {
        this.color = color
        strokeWidth = width
    }

    fun fill(color: Int): Paint = fillPaint.apply { this.color = color }
}

private val drawScratch = ThreadLocal.withInitial { DrawScratch() }

/** Replaces this path with a polyline through [points]; a single point makes a dot. */
private fun Path.tracing(points: List<Point>): Path = apply {
    rewind()
    val first = points.first()
    moveTo(first.x, first.y)
    if (points.size == 1) lineTo(first.x, first.y)
    for (i in 1 until points.size) lineTo(points[i].x, points[i].y)
}

private fun Int.withAlphaShare(share: Float): Int =
    Color.argb(
        (Color.alpha(this) * share).roundToInt(),
        Color.red(this),
        Color.green(this),
        Color.blue(this),
    )
