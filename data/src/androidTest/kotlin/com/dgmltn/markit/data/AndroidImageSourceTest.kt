package com.dgmltn.markit.data

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.net.Uri
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.image.AndroidImageSource
import com.dgmltn.markit.data.image.BitmapPixels
import com.dgmltn.markit.data.image.DecodedBitmap
import com.dgmltn.markit.data.image.PhotoCopies
import com.dgmltn.markit.data.image.decodeWithBitmapFactory
import com.dgmltn.markit.data.image.decodeWithImageDecoder
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.DecodedImage
import com.dgmltn.markit.domain.ports.ImageFormat
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class AndroidImageSourceTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val dir = File(context.cacheDir, "image-source-test").apply { mkdirs() }
    private val source = AndroidImageSource(context, PhotoCopies(context))
    private val resolver = context.contentResolver

    private val decoders: List<Pair<String, (Uri) -> DecodedBitmap>> =
        listOf(
            "ImageDecoder" to { uri -> decodeWithImageDecoder(context.contentResolver, uri) },
            "BitmapFactory" to { uri -> decodeWithBitmapFactory(context.contentResolver, uri) },
        )

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun orientationSixTurnsTheTopLeftCornerToTheTopRight() {
        val uri = jpegWithRedTopLeft(400, 200, ExifInterface.ORIENTATION_ROTATE_90)
        for ((name, decode) in decoders) {
            val decoded = decode(uri)
            assertEquals(Size(200f, 400f), decoded.fullSize, name)
            assertEquals(200, decoded.bitmap.width, name)
            assertEquals(400, decoded.bitmap.height, name)
            assertRed(decoded.bitmap.getPixel(190, 10), "$name top-right")
            assertBlue(decoded.bitmap.getPixel(10, 10), "$name top-left")
        }
    }

    @Test
    fun orientationEightTurnsTheTopLeftCornerToTheBottomLeft() {
        val uri = jpegWithRedTopLeft(400, 200, ExifInterface.ORIENTATION_ROTATE_270)
        for ((name, decode) in decoders) {
            val decoded = decode(uri)
            assertEquals(Size(200f, 400f), decoded.fullSize, name)
            assertEquals(200, decoded.bitmap.width, name)
            assertRed(decoded.bitmap.getPixel(10, 390), "$name bottom-left")
            assertBlue(decoded.bitmap.getPixel(10, 10), "$name top-left")
        }
    }

    @Test
    fun aLargePhotoKeepsItsFullSizeButGetsASmallerPreview() = runTest {
        val uri = jpegWithRedTopLeft(6000, 4000, ExifInterface.ORIENTATION_NORMAL)
        val image = source.load(ImageRef(uri.toString()))
        assertEquals(Size(6000f, 4000f), image.fullSize)
        assertEquals(ImageFormat.Jpeg, image.format)
        val preview = image.previewBitmap()
        assertTrue(
            maxOf(preview.width, preview.height) <= 2560,
            "${preview.width}x${preview.height}",
        )
        assertEquals(1.5f, preview.width / preview.height.toFloat(), 0.01f)
    }

    @Test
    fun theLegacyDecoderAlsoShrinksALargePhoto() {
        val uri = jpegWithRedTopLeft(6000, 4000, ExifInterface.ORIENTATION_ROTATE_90)
        val decoded = decodeWithBitmapFactory(context.contentResolver, uri)
        assertEquals(Size(4000f, 6000f), decoded.fullSize)
        assertTrue(maxOf(decoded.bitmap.width, decoded.bitmap.height) <= 2560)
        assertEquals(1.5f, decoded.bitmap.height / decoded.bitmap.width.toFloat(), 0.01f)
    }

    @Test
    fun aPngSourceIsReportedAsPng() = runTest {
        val file = File(dir, "small.png")
        file.outputStream().use { solid(20, 10).compress(Bitmap.CompressFormat.PNG, 100, it) }
        val image = source.load(ImageRef(Uri.fromFile(file).toString()))
        assertEquals(ImageFormat.Png, image.format)
        assertEquals(Size(20f, 10f), image.fullSize)
    }

    @Test
    fun anUnreadableUriThrows() = runTest {
        val missing = Uri.fromFile(File(dir, "missing.jpg"))
        assertFailsWith<ImageUnreadableException> { source.load(ImageRef(missing.toString())) }
        val garbage = File(dir, "garbage.jpg").apply { writeText("not a picture") }
        assertFailsWith<ImageUnreadableException> {
            source.load(ImageRef(Uri.fromFile(garbage).toString()))
        }
    }

    @Test
    fun aMissingFileIsPermanentlyUnreadable() = runTest {
        val missing = Uri.fromFile(File(dir, "missing.jpg"))
        val failure =
            assertFailsWith<ImageUnreadableException> { source.load(ImageRef(missing.toString())) }
        assertTrue(failure.permanent)
    }

    @Test
    fun aFileThatIsNotAPictureIsNotPermanentlyUnreadable() = runTest {
        val garbage = File(dir, "garbage.jpg").apply { writeText("not a picture") }
        val failure =
            assertFailsWith<ImageUnreadableException> {
                source.load(ImageRef(Uri.fromFile(garbage).toString()))
            }
        assertFalse(failure.permanent)
    }

    @Test
    fun aProviderThatOpensToNoStreamIsNotPermanentlyUnreadable() = runTest {
        val uri = TestPhotoProvider.uri(TestPhotoProvider.NULL_STREAM)
        val failure =
            assertFailsWith<ImageUnreadableException> { source.load(ImageRef(uri.toString())) }
        assertFalse(failure.permanent)
    }

    @Test
    fun theOlderDecoderTakesNoStreamAsAFailureThatMayPass() {
        val uri = TestPhotoProvider.uri(TestPhotoProvider.NULL_STREAM)
        val failure = assertFailsWith<IOException> { decodeWithBitmapFactory(resolver, uri) }
        assertFalse(failure is FileNotFoundException)
    }

    @Test
    fun aProviderPhotoWithNoRowLeftIsPermanentlyUnreadable() = runTest {
        val uri = TestPhotoProvider.uri(TestPhotoProvider.GONE)
        val failure =
            assertFailsWith<ImageUnreadableException> { source.load(ImageRef(uri.toString())) }
        assertTrue(failure.permanent)
    }

    private fun DecodedImage.previewBitmap(): Bitmap = (preview as BitmapPixels).bitmap

    private fun solid(width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.BLUE) }

    private fun jpegWithRedTopLeft(width: Int, height: Int, orientation: Int): Uri {
        val bitmap = solid(width, height)
        Canvas(bitmap)
            .drawRect(0f, 0f, width / 4f, height / 4f, Paint().apply { color = Color.RED })
        val file = File(dir, "photo-$width-$orientation.jpg")
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.JPEG, 95, it) }
        bitmap.recycle()
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return Uri.fromFile(file)
    }

    private fun assertRed(pixel: Int, message: String) {
        assertTrue(
            Color.red(pixel) > 200 && Color.blue(pixel) < 60,
            "$message: ${Integer.toHexString(pixel)}",
        )
    }

    private fun assertBlue(pixel: Int, message: String) {
        assertTrue(
            Color.blue(pixel) > 200 && Color.red(pixel) < 60,
            "$message: ${Integer.toHexString(pixel)}",
        )
    }
}
