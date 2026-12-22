package com.dgmltn.markit.data.export

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color
import android.net.Uri
import com.dgmltn.markit.data.image.PhotoCopies
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.ports.ExportedImage
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers

/** Fixture files live in the app's cache and are removed by [clear]. */
class ExportFixtures(val context: Context) {
    val dir = File(context.cacheDir, "export-test").apply { mkdirs() }
    val copies = PhotoCopies(context)
    val shareCache = ShareCache(context, CoroutineScope(Dispatchers.Unconfined))
    val exporter =
        AndroidImageExporter(
            context,
            MarkRenderer(StickerBitmapFactory()),
            shareCache,
            PhotoCopies(context),
        )

    fun clear() {
        dir.deleteRecursively()
        shareCache.clear()
    }

    fun write(name: String, bytes: ByteArray): File = File(dir, name).apply { writeBytes(bytes) }

    fun encode(bitmap: Bitmap, format: Bitmap.CompressFormat): ByteArray =
        java.io.ByteArrayOutputStream().also { bitmap.compress(format, 95, it) }.toByteArray()

    fun document(file: File, transform: ImageTransform, vararg marks: Mark): EditorDocument =
        EditorDocument(ImageRef(Uri.fromFile(file).toString()), transform, marks.toList())

    fun decode(image: ExportedImage): Bitmap =
        requireNotNull(BitmapFactory.decodeFile(image.path)) { "Undecodable ${image.path}" }
}

fun solid(width: Int, height: Int, color: Int = Color.BLUE): Bitmap =
    Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(color) }

fun redStroke(from: Point, to: Point, width: Float = 10f): StrokeMark {
    val center = Point((from.x + to.x) / 2f, (from.y + to.y) / 2f)
    return StrokeMark(
        id = MarkId("stroke"),
        points = listOf(from - center, to - center),
        color = ArgbColor(Color.RED),
        width = width,
        fill = false,
        transform = Transform2D(center),
    )
}
