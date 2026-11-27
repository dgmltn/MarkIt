package com.dgmltn.markit.data.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import com.dgmltn.markit.domain.model.StickerMark
import kotlin.math.ceil

private const val SHADOW_COLOR = 0x66000000

/** Skia blurs with a sigma half a pixel wider than asked and pads the mask by three sigmas. */
private const val BLUR_SIGMA_SLACK = 0.5f
private const val BLUR_PAD_SIGMAS = 3f
private const val ARGB_BYTES = 4
private const val MASK_ROW_ALIGN = 8

/**
 * A sticker's layers at [layout]: the [glyph], its [outline] silhouette (none when the outline is
 * off) and the blurred [shadow] of whichever is outermost, whose top-left is at ([shadowLeft],
 * [shadowTop]) in glyph pixels before the shadow's offset. The masks are tinted when drawn, so the
 * outline colour is not part of them.
 */
internal class StickerLayers(
    val glyph: Bitmap,
    val outline: Bitmap?,
    val shadow: Bitmap,
    val shadowLeft: Int,
    val shadowTop: Int,
    val layout: StickerLayout,
) {
    val byteCount: Int
        get() =
            glyph.allocationByteCount +
                (outline?.allocationByteCount ?: 0) +
                shadow.allocationByteCount

    fun recycle() {
        glyph.recycle()
        outline?.recycle()
        shadow.recycle()
    }
}

/**
 * Draws [layers] in [mark]'s local space as the sticker at [target]: shadow, outline, then glyph.
 * When the layers were rendered at another layout, the glyph is stretched to its target size while
 * the outline and shadow are stretched so the silhouette's edge lands [target]'s outline radius
 * outside the glyph, which keeps the outline its true thickness on a round sticker. A mirrored
 * sticker is drawn mirrored about its centre, which is the local origin, so its shadow still falls
 * straight down.
 */
internal fun Canvas.drawStickerLayers(
    layers: StickerLayers,
    mark: StickerMark,
    target: StickerLayout,
) {
    val source = layers.layout
    val pxPerLocal = pxPerLocal(mark, target.contentPx)
    val glyphScale = target.contentPx.toFloat() / source.contentPx
    val silhouetteScale =
        (target.contentPx / 2f + target.outlineRadiusPx) /
            (source.contentPx / 2f + source.outlineRadiusPx)
    val scratch = layerScratch.get()
    val silhouette = scratch.silhouette.toLocal(source, silhouetteScale, pxPerLocal)
    val shadow =
        scratch.shadow.apply {
            set(silhouette)
            preTranslate(layers.shadowLeft.toFloat(), layers.shadowTop.toFloat())
            postTranslate(0f, target.shadowOffsetPx / pxPerLocal)
        }
    save()
    if (mark.flipped) scale(-1f, 1f)
    drawBitmap(layers.shadow, shadow, scratch.paint(SHADOW_COLOR))
    val outline = layers.outline
    if (outline != null && mark.outline.enabled) {
        drawBitmap(outline, silhouette, scratch.paint(mark.outline.color.argb))
    }
    val glyph = scratch.glyph.toLocal(source, glyphScale, pxPerLocal)
    drawBitmap(layers.glyph, glyph, scratch.paint(Color.BLACK))
    restore()
}

/**
 * The matrices and paint a sticker's layers are drawn with, reused from sticker to sticker: a
 * canvas copies them when it records a draw. The screen and an export draw on different threads, so
 * each thread has its own.
 */
private class LayerScratch {
    val silhouette = Matrix()
    val shadow = Matrix()
    val glyph = Matrix()
    private val layerPaint = Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)

    /** A mask layer is drawn in [color]; a colour layer only takes its opacity. */
    fun paint(color: Int): Paint = layerPaint.apply { this.color = color }
}

private val layerScratch = ThreadLocal.withInitial { LayerScratch() }

/**
 * Sets this matrix to map a layer's pixels into local space, scaled by [scale] about the centre of
 * the sticker.
 */
private fun Matrix.toLocal(source: StickerLayout, scale: Float, pxPerLocal: Float): Matrix {
    val center = source.sidePx / 2f
    return apply {
        setTranslate(-center, -center)
        postScale(scale / pxPerLocal, scale / pxPerLocal)
    }
}

/**
 * At least what [StickerLayers.byteCount] will be for layers rendered at [layout]: the glyph, its
 * outline mask, and the shadow mask with its blur margin on every side. Mask rows are rounded up in
 * case they are padded.
 */
internal fun estimatedByteCount(layout: StickerLayout): Int {
    val side = layout.sidePx
    val shadowSide = side + 2 * shadowMarginPx(layout)
    val outline = if (layout.outlineRadiusPx > 0) maskBytes(side) else 0
    return side * side * ARGB_BYTES + outline + maskBytes(shadowSide)
}

/** The shadow's blur margin on each side; counted even when the blur is too faint to apply. */
private fun shadowMarginPx(layout: StickerLayout): Int =
    ceil(BLUR_PAD_SIGMAS * (layout.shadowSigmaPx + BLUR_SIGMA_SLACK)).toInt() + 1

private fun maskBytes(side: Int): Int =
    (side + MASK_ROW_ALIGN - 1) / MASK_ROW_ALIGN * MASK_ROW_ALIGN * side
