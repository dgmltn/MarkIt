package com.dgmltn.markit.data.render

import android.graphics.Bitmap
import android.graphics.BitmapShader
import android.graphics.Color
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Shader
import co.touchlab.kermit.Logger
import com.dgmltn.markit.data.redacted
import com.dgmltn.markit.domain.geometry.Size
import kotlin.math.max
import kotlin.math.roundToInt

private val log = Logger.withTag("BlurredPhoto")
private const val OPAQUE = 0xFF
private const val BACKING_GREY = 0x80

/** An 8-bit bitmap can hold only RGB colour spaces with a parametric transfer curve. */
internal fun ColorSpace?.encodableOr(fallback: ColorSpace): ColorSpace =
    if (this is ColorSpace.Rgb && transferParameters != null) this else fallback

/**
 * A heavily blurred, small copy of the photo, stretched over [imageSize] when drawn. Its size does
 * not depend on the photo's resolution, so a blur stroke hides the same share of any photo.
 */
class BlurredPhoto(val bitmap: Bitmap, val imageSize: Size) {
    /** Paints the copy in image space; the paint that uses it must filter bitmaps. */
    internal val shader: Shader by lazy {
        BitmapShader(bitmap, Shader.TileMode.CLAMP, Shader.TileMode.CLAMP).apply {
            setLocalMatrix(
                Matrix().apply {
                    setScale(imageSize.width / bitmap.width, imageSize.height / bitmap.height)
                },
            )
        }
    }

    fun recycle() {
        bitmap.recycle()
    }

    companion object {
        const val LONG_EDGE_PX = 16

        /**
         * [photo] may be smaller than [imageSize], as the preview and a shrunk export source are.
         */
        fun of(photo: Bitmap, imageSize: Size): BlurredPhoto {
            val small = shrunk(photo)
            return BlurredPhoto(softened(small, recycle = small !== photo), imageSize)
        }

        /** As [of], or null when [photo] cannot be blurred, so a draw never fails over it. */
        @Suppress("TooGenericExceptionCaught")
        fun ofOrNull(photo: Bitmap, imageSize: Size): BlurredPhoto? =
            try {
                of(photo, imageSize)
            } catch (e: OutOfMemoryError) {
                log.w(redacted(e)) { "Out of memory blurring the photo" }
                null
            } catch (e: RuntimeException) {
                log.w(redacted(e)) { "Could not blur the photo" }
                null
            }

        /**
         * Halves [photo] until one more halving would pass [LONG_EDGE_PX], then scales to it. Each
         * halving averages every pixel, where one large step would skip most of them and leave fine
         * detail as noise.
         */
        private fun shrunk(photo: Bitmap): Bitmap {
            var current = photo
            fun replaceWith(width: Int, height: Int) {
                val next = Bitmap.createScaledBitmap(current, max(1, width), max(1, height), true)
                if (current !== photo && current !== next) current.recycle()
                current = next
            }
            while (max(current.width, current.height) >= 2 * LONG_EDGE_PX) {
                replaceWith(current.width / 2, current.height / 2)
            }
            val longer = max(current.width, current.height)
            if (longer > LONG_EDGE_PX) {
                val scale = LONG_EDGE_PX / longer.toFloat()
                replaceWith(
                    (current.width * scale).roundToInt(),
                    (current.height * scale).roundToInt(),
                )
            }
            return current
        }

        /**
         * An opaque copy of [small], each pixel averaged with its neighbours and laid over grey.
         */
        private fun softened(small: Bitmap, recycle: Boolean): Bitmap {
            val width = small.width
            val height = small.height
            val source =
                IntArray(width * height).also { small.getPixels(it, 0, width, 0, 0, width, height) }
            val result =
                IntArray(width * height) { index ->
                    averageAround(source, width, height, index % width, index / width)
                }
            val softened =
                Bitmap.createBitmap(
                    width,
                    height,
                    Bitmap.Config.ARGB_8888,
                    false,
                    small.colorSpace.encodableOr(ColorSpace.get(ColorSpace.Named.SRGB)),
                )
            softened.setPixels(result, 0, width, 0, 0, width, height)
            if (recycle) small.recycle()
            return softened
        }

        private fun averageAround(pixels: IntArray, width: Int, height: Int, x: Int, y: Int): Int {
            var red = 0
            var green = 0
            var blue = 0
            var count = 0
            for (ny in max(0, y - 1)..minOf(height - 1, y + 1)) {
                for (nx in max(0, x - 1)..minOf(width - 1, x + 1)) {
                    val pixel = pixels[ny * width + nx]
                    val alpha = Color.alpha(pixel)
                    val backing = BACKING_GREY * (OPAQUE - alpha)
                    red += Color.red(pixel) * alpha + backing
                    green += Color.green(pixel) * alpha + backing
                    blue += Color.blue(pixel) * alpha + backing
                    count += OPAQUE
                }
            }
            return Color.rgb(red / count, green / count, blue / count)
        }
    }
}
