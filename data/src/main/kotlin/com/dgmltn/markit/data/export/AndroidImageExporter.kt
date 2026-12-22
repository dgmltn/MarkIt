package com.dgmltn.markit.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorSpace
import android.graphics.Matrix
import android.graphics.Paint
import co.touchlab.kermit.Logger
import com.dgmltn.markit.data.image.DecodedBitmap
import com.dgmltn.markit.data.image.FULL_RESOLUTION
import com.dgmltn.markit.data.image.JPEG_MIME
import com.dgmltn.markit.data.image.PNG_MIME
import com.dgmltn.markit.data.image.PhotoCopies
import com.dgmltn.markit.data.image.decodeUpright
import com.dgmltn.markit.data.redacted
import com.dgmltn.markit.data.render.BlurredPhoto
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.encodableOr
import com.dgmltn.markit.data.render.toMatrix
import com.dgmltn.markit.data.undoneOnFailure
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Viewport
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.ports.ExportFailedException
import com.dgmltn.markit.domain.ports.ExportedImage
import com.dgmltn.markit.domain.ports.ImageExporter
import com.dgmltn.markit.domain.ports.ImageFormat
import java.io.File
import java.io.IOException
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private val log = Logger.withTag("AndroidImageExporter")

private const val JPEG_QUALITY = 95
private const val MAX_SHRINK = 8

/**
 * Renders a document by decoding the source afresh and encoding new pixels, so nothing from the
 * source file (EXIF, XMP, thumbnails, text chunks) reaches the export.
 */
class AndroidImageExporter
internal constructor(
    context: Context,
    private val renderer: MarkRenderer,
    private val cache: ShareCache,
    private val copies: PhotoCopies,
    private val newCanvas: (Bitmap) -> Canvas,
) : ImageExporter {
    constructor(
        context: Context,
        renderer: MarkRenderer,
        cache: ShareCache,
        copies: PhotoCopies,
    ) : this(context, renderer, cache, copies, ::Canvas)

    private val resolver = context.applicationContext.contentResolver

    /**
     * Tries at full resolution first. Each time that runs out of memory, the cached stickers are
     * let go and the next try halves both the decoded source and the output, so the export comes
     * out smaller but looks the same.
     */
    override suspend fun render(doc: EditorDocument): ExportedImage {
        var shrink = 1
        var lastFailure: OutOfMemoryError? = null
        while (shrink <= MAX_SHRINK) {
            try {
                return render(doc, sampleSize = shrink, shrink = shrink).also {
                    log.i { "Exported at 1/$shrink scale, ${it.width} x ${it.height}" }
                }
            } catch (e: OutOfMemoryError) {
                log.w(e) { "Out of memory exporting at 1/$shrink scale" }
                renderer.releaseStickers()
                lastFailure = e
                shrink *= 2
            }
        }
        throw ExportFailedException(lastFailure)
    }

    /**
     * Renders from a source decoded [sampleSize] times smaller on each axis into an output [shrink]
     * times smaller than the crop; marks are drawn at the output's scale. Every bitmap it allocates
     * is recycled before it returns or throws, and its file is deleted unless it is returned.
     */
    internal suspend fun render(
        doc: EditorDocument,
        sampleSize: Int,
        shrink: Int = 1,
    ): ExportedImage =
        withContext(Dispatchers.IO) {
            val source =
                decodeUpright(resolver, copies.uriFor(doc.source), FULL_RESOLUTION, sampleSize)
            val output =
                try {
                    draw(doc, source, shrink)
                } finally {
                    source.bitmap.recycle()
                }
            try {
                ensureActive()
                write(output, source.format)
            } finally {
                output.recycle()
            }
        }

    private fun draw(doc: EditorDocument, source: DecodedBitmap, shrink: Int): Bitmap {
        val crop = doc.transform.crop
        val width = (crop.width / shrink).roundToInt().coerceAtLeast(1)
        val height = (crop.height / shrink).roundToInt().coerceAtLeast(1)
        val imageToOutput = cropOnto(doc, source, width, height)

        val output =
            Bitmap.createBitmap(
                width,
                height,
                Bitmap.Config.ARGB_8888,
                source.format == ImageFormat.Png,
                source.bitmap.colorSpace.encodableOr(ColorSpace.get(ColorSpace.Named.SRGB)),
            )
        return undoneOnFailure(output::recycle) {
            val canvas = newCanvas(output)
            canvas.drawBitmap(
                source.bitmap,
                photoMatrix(imageToOutput, source),
                Paint(Paint.FILTER_BITMAP_FLAG),
            )
            val blurred =
                if (doc.marks.any { it is StrokeMark && it.blur }) {
                    BlurredPhoto.of(source.bitmap, source.fullSize)
                } else {
                    null
                }
            try {
                renderer.draw(
                    canvas,
                    doc,
                    imageToOutput,
                    blurred = blurred,
                    imageSize = source.fullSize,
                )
            } finally {
                blurred?.recycle()
            }
            output
        }
    }

    /**
     * Maps the crop exactly onto a [width] x [height] output, which rounding leaves a little off
     * the crop's shape: each axis is scaled on its own, so no edge of the output is left uncovered.
     */
    private fun cropOnto(doc: EditorDocument, source: DecodedBitmap, width: Int, height: Int) =
        doc.transform.crop.let { crop ->
            Viewport(source.fullSize, doc.transform, Size(crop.width, crop.height))
                .imageToView
                .toMatrix()
                .apply { postScale(width / crop.width, height / crop.height) }
        }

    /** Maps the possibly downsampled source bitmap through the full-resolution [imageToOutput]. */
    private fun photoMatrix(imageToOutput: Matrix, source: DecodedBitmap): Matrix =
        Matrix(imageToOutput).apply {
            preScale(
                source.fullSize.width / source.bitmap.width,
                source.fullSize.height / source.bitmap.height,
            )
        }

    /**
     * Encodes [output] into a new cache file, adopted only once it is whole and still wanted: a
     * failure of any kind, or a cancelled export, deletes it instead.
     */
    private suspend fun write(output: Bitmap, format: ImageFormat): ExportedImage {
        val png = format == ImageFormat.Png
        val file = exportFailedOnIo { cache.newFile(if (png) "png" else "jpg") }
        undoneOnFailure({ cache.discard(file) }) {
            exportFailedOnIo { encode(output, png, file) }
            currentCoroutineContext().ensureActive()
            cache.adopt(file)
        }
        return ExportedImage(
            path = file.absolutePath,
            mimeType = if (png) PNG_MIME else JPEG_MIME,
            width = output.width,
            height = output.height,
        )
    }
}

private fun encode(output: Bitmap, png: Boolean, file: File) {
    file.outputStream().use { stream ->
        val format = if (png) Bitmap.CompressFormat.PNG else Bitmap.CompressFormat.JPEG
        if (!output.compress(format, JPEG_QUALITY, stream)) {
            throw IOException("Could not encode the export")
        }
    }
}

private inline fun <T> exportFailedOnIo(block: () -> T): T =
    try {
        block()
    } catch (e: IOException) {
        throw ExportFailedException(redacted(e))
    }
