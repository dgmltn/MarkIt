package com.dgmltn.markit.data.image

import android.content.ContentResolver
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.graphics.Matrix
import android.net.Uri
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.exifinterface.media.ExifInterface
import com.dgmltn.markit.data.undoneOnFailure
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.ports.ImageFormat
import java.io.IOException
import java.io.InputStream
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

internal const val PREVIEW_MAX_EDGE = 2560
internal const val PNG_MIME = "image/png"
internal const val JPEG_MIME = "image/jpeg"
private const val QUARTER_TURN = 90f
private const val HALF_TURN = 180f

/** Decode at full resolution, unless a sample size asks for less. */
internal const val FULL_RESOLUTION = Int.MAX_VALUE

/** An upright [bitmap] no larger than the requested edge, and the upright full-resolution size. */
internal class DecodedBitmap(val fullSize: Size, val format: ImageFormat, val bitmap: Bitmap)

/** Decodes upright, in software and in the source colour space; see [decodeWithBitmapFactory]. */
@RequiresApi(Build.VERSION_CODES.P)
internal fun decodeWithImageDecoder(
    resolver: ContentResolver,
    uri: Uri,
    maxEdge: Int = PREVIEW_MAX_EDGE,
    minSampleSize: Int = 1,
): DecodedBitmap {
    var fullSize = Size(0f, 0f)
    var format = ImageFormat.Jpeg
    val bitmap =
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(resolver, uri)) { decoder, info, _ ->
            val width = info.size.width
            val height = info.size.height
            fullSize = Size(width.toFloat(), height.toFloat())
            format = formatOf(info.mimeType)
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
            val scale = min(fitScale(width, height, maxEdge), 1f / minSampleSize)
            if (scale < 1f) {
                decoder.setTargetSize(scaled(width, scale), scaled(height, scale))
            }
        }
    return DecodedBitmap(fullSize, format, bitmap)
}

/**
 * Decodes in software in the source colour space, then turns the pixels upright. [minSampleSize]
 * shrinks the bitmap by at least that factor on each axis, even when [maxEdge] would allow more.
 */
internal fun decodeWithBitmapFactory(
    resolver: ContentResolver,
    uri: Uri,
    maxEdge: Int = PREVIEW_MAX_EDGE,
    minSampleSize: Int = 1,
): DecodedBitmap {
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    resolver.openStream(uri).use { BitmapFactory.decodeStream(it, null, bounds) }
    val storedWidth = bounds.outWidth
    val storedHeight = bounds.outHeight
    if (storedWidth <= 0 || storedHeight <= 0) throw IOException("Not a decodable image")

    val orientation =
        resolver.openStream(uri).use {
            ExifInterface(it)
                .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
        }
    val options =
        BitmapFactory.Options().apply {
            inSampleSize = max(sampleSize(max(storedWidth, storedHeight), maxEdge), minSampleSize)
        }
    val sampled =
        resolver.openStream(uri).use { BitmapFactory.decodeStream(it, null, options) }
            ?: throw IOException("Not a decodable image")

    val matrix = orientationMatrix(orientation)
    matrix.preScale(
        fitScale(sampled.width, sampled.height, maxEdge),
        fitScale(sampled.width, sampled.height, maxEdge),
    )
    val upright =
        undoneOnFailure(sampled::recycle) {
            Bitmap.createBitmap(sampled, 0, 0, sampled.width, sampled.height, matrix, true)
        }
    if (upright !== sampled) sampled.recycle()

    val swapsAxes = orientation.swapsAxes()
    val fullSize =
        if (swapsAxes) Size(storedHeight.toFloat(), storedWidth.toFloat())
        else Size(storedWidth.toFloat(), storedHeight.toFloat())
    return DecodedBitmap(fullSize, formatOf(bounds.outMimeType), upright)
}

/** A provider that just crashed opens to no stream, which a later try may not. */
private fun ContentResolver.openStream(uri: Uri): InputStream =
    openInputStream(uri) ?: throw IOException("The provider gave no stream")

private fun formatOf(mimeType: String?): ImageFormat =
    if (mimeType == PNG_MIME) ImageFormat.Png else ImageFormat.Jpeg

private fun fitScale(width: Int, height: Int, maxEdge: Int): Float =
    min(1f, maxEdge / max(width, height).toFloat())

private fun scaled(length: Int, scale: Float): Int = (length * scale).roundToInt().coerceAtLeast(1)

/** The largest power of two that still leaves [longEdge] at least [maxEdge]. */
private fun sampleSize(longEdge: Int, maxEdge: Int): Int {
    var sample = 1
    while (longEdge / (sample * 2) >= maxEdge) sample *= 2
    return sample
}

private fun Int.swapsAxes(): Boolean =
    this == ExifInterface.ORIENTATION_ROTATE_90 ||
        this == ExifInterface.ORIENTATION_ROTATE_270 ||
        this == ExifInterface.ORIENTATION_TRANSPOSE ||
        this == ExifInterface.ORIENTATION_TRANSVERSE

private fun orientationMatrix(orientation: Int): Matrix =
    Matrix().apply {
        when (orientation) {
            ExifInterface.ORIENTATION_FLIP_HORIZONTAL -> setScale(-1f, 1f)
            ExifInterface.ORIENTATION_ROTATE_180 -> setRotate(HALF_TURN)
            ExifInterface.ORIENTATION_FLIP_VERTICAL -> setScale(1f, -1f)
            ExifInterface.ORIENTATION_TRANSPOSE -> {
                setRotate(QUARTER_TURN)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_90 -> setRotate(QUARTER_TURN)
            ExifInterface.ORIENTATION_TRANSVERSE -> {
                setRotate(-QUARTER_TURN)
                postScale(-1f, 1f)
            }
            ExifInterface.ORIENTATION_ROTATE_270 -> setRotate(-QUARTER_TURN)
        }
    }
