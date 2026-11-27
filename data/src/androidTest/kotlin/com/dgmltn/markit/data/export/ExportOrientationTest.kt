package com.dgmltn.markit.data.export

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.domain.geometry.CropBox
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExportOrientationTest {
    private val fixtures = ExportFixtures(ApplicationProvider.getApplicationContext())

    @AfterTest
    fun tearDown() {
        fixtures.clear()
    }

    @Test
    fun orientationSixExportsUprightWithTheCornerAtTheTopRight() = runTest {
        val source = jpegWithRedTopLeft(400, 200, ExifInterface.ORIENTATION_ROTATE_90)
        val exported =
            fixtures.exporter.render(
                fixtures.document(source, ImageTransform.full(Size(200f, 400f))),
            )

        assertEquals(200 to 400, exported.width to exported.height)
        val bitmap = fixtures.decode(exported)
        assertEquals(200 to 400, bitmap.width to bitmap.height)
        assertRed(bitmap.getPixel(190, 10), "top-right")
        assertBlue(bitmap.getPixel(10, 10), "top-left")
        assertCarriesNoOrientation(File(exported.path))
    }

    @Test
    fun orientationEightExportsUprightWithTheCornerAtTheBottomLeft() = runTest {
        val source = jpegWithRedTopLeft(400, 200, ExifInterface.ORIENTATION_ROTATE_270)
        val exported =
            fixtures.exporter.render(
                fixtures.document(source, ImageTransform.full(Size(200f, 400f))),
            )

        val bitmap = fixtures.decode(exported)
        assertEquals(200 to 400, bitmap.width to bitmap.height)
        assertRed(bitmap.getPixel(10, 390), "bottom-left")
        assertBlue(bitmap.getPixel(10, 10), "top-left")
        assertCarriesNoOrientation(File(exported.path))
    }

    @Test
    fun aCropExportsJustTheCropAndClipsAStrokeOutsideIt() = runTest {
        val pattern = patterned(400, 300)
        val source =
            fixtures.write("pattern.png", fixtures.encode(pattern, Bitmap.CompressFormat.PNG))
        val transform = ImageTransform(CropBox(Point(200f, 150f), 200f, 100f))
        val outside = redStroke(Point(10f, 20f), Point(90f, 20f))

        val exported = fixtures.exporter.render(fixtures.document(source, transform, outside))

        assertEquals(200 to 100, exported.width to exported.height)
        val bitmap = fixtures.decode(exported)
        val decodedSource = BitmapFactory.decodeFile(source.path)
        for (y in 0 until 100) {
            for (x in 0 until 200) {
                val expected = decodedSource.getPixel(x + 100, y + 100)
                val actual = bitmap.getPixel(x, y)
                if (expected != actual) {
                    throw AssertionError(
                        "($x, $y): ${Integer.toHexString(actual)} != ${Integer.toHexString(expected)}",
                    )
                }
            }
        }
    }

    @Test
    fun aRotatedCropInsideThePhotoHasNoEmptyCorners() = runTest {
        val green = Color.rgb(20, 180, 60)
        val source =
            fixtures.write(
                "green.png",
                fixtures.encode(solid(400, 300, green), Bitmap.CompressFormat.PNG),
            )
        val transform =
            ImageTransform(CropBox(Point(200f, 150f), 200f, 100f), rotationDegrees = 30f)
        assertTrue(transform.isInside(Size(400f, 300f)))

        val exported = fixtures.exporter.render(fixtures.document(source, transform))

        assertEquals(200 to 100, exported.width to exported.height)
        val bitmap = fixtures.decode(exported)
        for ((x, y) in listOf(0 to 0, 199 to 0, 199 to 99, 0 to 99)) {
            assertEquals(green, bitmap.getPixel(x, y), "corner ($x, $y)")
        }
    }

    @Test
    fun aSmallPhotoWithAStrokeExportsAtItsOwnSize() = runTest {
        val source =
            fixtures.write(
                "small.jpg",
                fixtures.encode(solid(200, 150), Bitmap.CompressFormat.JPEG),
            )
        val exported =
            fixtures.exporter.render(
                fixtures.document(
                    source,
                    ImageTransform.full(Size(200f, 150f)),
                    redStroke(Point(20f, 75f), Point(180f, 75f)),
                ),
            )

        assertEquals(200 to 150, exported.width to exported.height)
        val bitmap = fixtures.decode(exported)
        assertEquals(200 to 150, bitmap.width to bitmap.height)
        assertRed(bitmap.getPixel(100, 75), "stroke")
        assertBlue(bitmap.getPixel(100, 20), "photo")
    }

    @Test
    fun aDownsampledSourceStillExportsFullSizeWithMarksInPlace() = runTest {
        val source =
            fixtures.write("big.jpg", fixtures.encode(solid(800, 600), Bitmap.CompressFormat.JPEG))
        val document =
            fixtures.document(
                source,
                ImageTransform.full(Size(800f, 600f)),
                redStroke(Point(500f, 450f), Point(700f, 450f), width = 20f),
            )

        val exported = fixtures.exporter.render(document, sampleSize = 4)

        assertEquals(800 to 600, exported.width to exported.height)
        val bitmap = fixtures.decode(exported)
        assertRed(bitmap.getPixel(600, 450), "stroke")
        assertBlue(bitmap.getPixel(600, 400), "photo above the stroke")
        assertBlue(bitmap.getPixel(780, 580), "photo corner")
    }

    @Test
    fun aSourceThatHasGoneAwayThrowsUnreadable() = runTest {
        val missing = File(fixtures.dir, "missing.jpg")
        assertFailsWith<ImageUnreadableException> {
            fixtures.exporter.render(
                fixtures.document(missing, ImageTransform.full(Size(10f, 10f))),
            )
        }
    }

    /** `ExifInterface` reports UNDEFINED, not null, for a file without any Exif. */
    private fun assertCarriesNoOrientation(file: File) {
        val orientation = ExifInterface(file).getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)
        assertEquals(ExifInterface.ORIENTATION_UNDEFINED, orientation)
        assertTrue(JpegSegments.scan(file.readBytes()).none { it.marker == JpegSegments.APP1 })
    }

    private fun jpegWithRedTopLeft(width: Int, height: Int, orientation: Int): File {
        val bitmap = solid(width, height)
        Canvas(bitmap)
            .drawRect(0f, 0f, width / 4f, height / 4f, Paint().apply { color = Color.RED })
        val file =
            fixtures.write(
                "photo-$orientation.jpg",
                fixtures.encode(bitmap, Bitmap.CompressFormat.JPEG),
            )
        ExifInterface(file).apply {
            setAttribute(ExifInterface.TAG_ORIENTATION, orientation.toString())
            saveAttributes()
        }
        return file
    }

    private fun patterned(width: Int, height: Int): Bitmap {
        val pixels =
            IntArray(width * height) { i ->
                val x = i % width
                val y = i / width
                Color.rgb(x % 256, y % 256, (x * 7 + y * 13) % 256)
            }
        return Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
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
