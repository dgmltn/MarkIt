package com.dgmltn.markit.data.render

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Rect
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import java.nio.ByteBuffer
import kotlin.math.max

/** Converts a gaussian sigma to the radius [BlurMaskFilter] expects. */
private const val BLUR_RADIUS_PER_SIGMA = 1f / 0.57735f
private const val MIN_BLUR_RADIUS = 0.5f

/**
 * Renders the sticker's layers at [layout]. Uses its own canvases and paints, so any thread may.
 */
internal fun renderStickerLayers(mark: StickerMark, layout: StickerLayout): StickerLayers {
    val glyph = glyphBitmap(mark, layout)
    val outline =
        if (layout.outlineRadiusPx > 0) outlineMask(glyph, layout.outlineRadiusPx) else null
    val offset = IntArray(2)
    val shadow = (outline ?: glyph).extractAlpha(shadowBlur(layout), offset)
    return StickerLayers(glyph, outline, shadow, offset[0], offset[1], layout)
}

private fun glyphBitmap(mark: StickerMark, layout: StickerLayout): Bitmap {
    val bitmap = Bitmap.createBitmap(layout.sidePx, layout.sidePx, Bitmap.Config.ARGB_8888)
    val canvas = Canvas(bitmap)
    val center = layout.sidePx / 2f
    when (val content = mark.content) {
        is StickerContent.Emoji -> drawEmoji(canvas, content.glyph, center, layout.contentPx)
    }
    return bitmap
}

/** Draws [glyph] with the platform emoji font, scaled so its ink fills the content square. */
private fun drawEmoji(canvas: Canvas, glyph: String, center: Float, contentPx: Int) {
    val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { textSize = contentPx.toFloat() }
    val bounds = Rect().also { paint.getTextBounds(glyph, 0, glyph.length, it) }
    val inkEdge = max(bounds.width(), bounds.height())
    if (inkEdge <= 0) return
    paint.textSize *= contentPx / inkEdge.toFloat()
    paint.getTextBounds(glyph, 0, glyph.length, bounds)
    canvas.drawText(
        glyph,
        center - bounds.exactCenterX(),
        center - bounds.exactCenterY(),
        paint,
    )
}

/** The glyph's alpha grown by [radius], as an [Bitmap.Config.ALPHA_8] mask. */
private fun outlineMask(glyph: Bitmap, radius: Int): Bitmap {
    val width = glyph.width
    val height = glyph.height
    val alpha = glyph.extractAlpha().useAndRecycle { it.readAlpha() }
    val dilated = dilateAlpha(alpha, width, height, radius)
    return Bitmap.createBitmap(width, height, Bitmap.Config.ALPHA_8).apply { writeAlpha(dilated) }
}

private fun shadowBlur(layout: StickerLayout): Paint? {
    val blurRadius = layout.shadowSigmaPx * BLUR_RADIUS_PER_SIGMA
    return if (blurRadius >= MIN_BLUR_RADIUS) {
        Paint().apply { maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL) }
    } else {
        null
    }
}

private inline fun <T> Bitmap.useAndRecycle(block: (Bitmap) -> T): T =
    try {
        block(this)
    } finally {
        recycle()
    }

/** The pixels of an [Bitmap.Config.ALPHA_8] bitmap, one byte each with no row padding. */
private fun Bitmap.readAlpha(): ByteArray {
    val buffer = ByteBuffer.allocate(rowBytes * height)
    copyPixelsToBuffer(buffer)
    if (rowBytes == width) return buffer.array()
    val packed = ByteArray(width * height)
    for (y in 0 until height) System.arraycopy(
        buffer.array(),
        y * rowBytes,
        packed,
        y * width,
        width,
    )
    return packed
}

private fun Bitmap.writeAlpha(alpha: ByteArray) {
    val padded =
        if (rowBytes == width) {
            alpha
        } else {
            ByteArray(rowBytes * height).also {
                for (y in 0 until height) System.arraycopy(
                    alpha,
                    y * width,
                    it,
                    y * rowBytes,
                    width,
                )
            }
        }
    copyPixelsFromBuffer(ByteBuffer.wrap(padded))
}
