package com.dgmltn.markit.data.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.domain.geometry.CropBox
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.Cover
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StickerOutline
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.TextStyleKind
import com.dgmltn.markit.domain.model.withCover
import com.dgmltn.markit.domain.ports.ExportFailedException
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExportOutOfMemoryTest {
    private val fixtures = ExportFixtures(ApplicationProvider.getApplicationContext())
    private val outputs = mutableListOf<Bitmap>()

    /** Runs out of memory drawing the photo into the first output, after it was allocated. */
    private val exporter =
        AndroidImageExporter(
            fixtures.context,
            MarkRenderer(StickerBitmapFactory()),
            fixtures.shareCache,
            fixtures.copies,
        ) { output ->
            outputs += output
            if (outputs.size == 1) OutOfMemoryCanvas(output) else Canvas(output)
        }

    @AfterTest
    fun tearDown() {
        fixtures.clear()
    }

    @Test
    fun anOutputThatRanOutOfMemoryIsRecycledBeforeTheNextTry() = runTest {
        exporter.render(document())

        assertEquals(2, outputs.size)
        assertTrue(outputs[0].isRecycled)
    }

    @Test
    fun theNextTryShrinksTheOutputAndItsMarksWithTheSource() = runTest {
        val exported = exporter.render(document())

        assertEquals(200 to 150, exported.width to exported.height)
        val bitmap = fixtures.decode(exported)
        assertEquals(200 to 150, bitmap.width to bitmap.height)
        assertTrue(isRed(bitmap.getPixel(100, 75)), "stroke")
        assertEquals(Color.BLUE, bitmap.getPixel(100, 70), "photo above the halved stroke")
        assertEquals(Color.BLUE, bitmap.getPixel(190, 140), "photo corner")
    }

    /** A whole-photo crop leaves no photo beyond the crop to hide a gap at the edge. */
    @Test
    fun aWholePhotoAtAnEighthCoversTheWholeOutput() = runTest {
        val photo = fixtures.write("big.png", fixtures.encode(solid(4196, 3067), PNG))
        val whole = ImageTransform.full(Size(4196f, 3067f))

        val exported = fixtures.exporter.render(fixtures.document(photo, whole), 8, shrink = 8)

        assertEquals(525 to 383, exported.width to exported.height)
        assertEdgesAre(Color.BLUE, fixtures.decode(exported))
    }

    /** At an eighth, one side rounds up and the other down, so a fit leaves over a pixel. */
    @Test
    fun aPhotoWhoseSidesRoundApartAtAnEighthCoversTheWholeOutput() = runTest {
        val photo = fixtures.write("photo.png", fixtures.encode(solid(404, 299), PNG))
        val whole = ImageTransform.full(Size(404f, 299f))

        val exported = fixtures.exporter.render(fixtures.document(photo, whole), 8, shrink = 8)

        assertEquals(51 to 37, exported.width to exported.height)
        assertEdgesAre(Color.BLUE, fixtures.decode(exported))
    }

    @Test
    fun aFractionalCropToThePhotoEdgeAtFullScaleCoversTheWholeOutput() = runTest {
        val photo = fixtures.write("photo.png", fixtures.encode(solid(400, 301), PNG))
        val crop = ImageTransform(CropBox(Point(200f, 150.3f), 400f, 300.6f))
        assertTrue(crop.isInside(Size(400f, 301f)))

        val exported = fixtures.exporter.render(fixtures.document(photo, crop))

        assertEquals(400 to 301, exported.width to exported.height)
        assertEdgesAre(Color.BLUE, fixtures.decode(exported))
    }

    @Test
    fun aTurnedOddSizedCropAtHalfScaleCoversTheWholeOutput() = runTest {
        val green = Color.rgb(20, 180, 60)
        val photo = fixtures.write("green.png", fixtures.encode(solid(400, 300, green), PNG))
        val crop = ImageTransform(CropBox(Point(200f, 150f), 201f, 99f), rotationDegrees = 30f)
        assertTrue(crop.isInside(Size(400f, 300f)))

        val exported = exporter.render(fixtures.document(photo, crop))

        assertEquals(101 to 50, exported.width to exported.height)
        assertEdgesAre(green, fixtures.decode(exported))
    }

    @Test
    fun anOutlinedStickerAtHalfScaleLandsWhereAndAsLargeAsTheScaleSays() = runTest {
        val sticker =
            StickerMark(
                MarkId("sticker"),
                StickerContent.Emoji("🔴"),
                StickerOutline(color = ArgbColor(Color.YELLOW), width = 12f),
                size = 120f,
                transform = Transform2D(Point(150f, 120f), rotationDegrees = 20f),
                flipped = false,
            )
        assertMarkHalved(sticker)
    }

    @Test
    fun aTextMarkAtHalfScaleLandsWhereAndAsLargeAsTheScaleSays() = runTest {
        val text =
            TextMark(
                MarkId("text"),
                "Roof",
                TextStyleKind.Box,
                ArgbColor.White,
                fontSize = 60f,
                transform = Transform2D(Point(250f, 180f), rotationDegrees = -10f),
            )
        assertMarkHalved(text)
    }

    @Test
    fun aBlurStrokeIsAsBlurredInAnExportRetriedSmaller() = runTest {
        // Two pixels wide, so the stripes survive the source being decoded at half size.
        val row = IntArray(400) { if (it / 2 % 2 == 0) Color.BLACK else Color.WHITE }
        val stripes =
            solid(400, 300).apply { for (y in 0 until 300) setPixels(row, 0, 400, 0, y, 400, 1) }
        val photo = fixtures.write("stripes.png", fixtures.encode(stripes, PNG))
        val blur = redStroke(Point(40f, 150f), Point(360f, 150f), width = 40f).copy(blur = true)
        val document = fixtures.document(photo, ImageTransform.full(Size(400f, 300f)), blur)

        val full = fixtures.decode(fixtures.exporter.render(document))
        val half = fixtures.decode(exporter.render(document))

        assertEquals(200 to 150, half.width to half.height)
        assertEquals(Color.BLACK, full.getPixel(100, 20), "sharp photo away from the stroke")
        for (x in 60..340) assertMidGrey(full.getPixel(x, 150), "full x=$x")
        for (x in 30..170) assertMidGrey(half.getPixel(x, 75), "half x=$x")
    }

    @Test
    fun anInvertedBlurCoversTheWholePhotoButItsInsideInACroppedExport() = runTest {
        val row = IntArray(400) { if (it / 2 % 2 == 0) Color.BLACK else Color.WHITE }
        val stripes =
            solid(400, 300).apply { for (y in 0 until 300) setPixels(row, 0, 400, 0, y, 400, 1) }
        val photo = fixtures.write("stripes.png", fixtures.encode(stripes, PNG))
        val loop =
            redStroke(Point(0f, 0f), Point(1f, 1f), width = 10f)
                .copy(
                    points =
                        List(25) {
                            val angle = 2 * Math.PI * it / 24
                            Point(50f * cos(angle).toFloat(), 50f * sin(angle).toFloat())
                        },
                    transform = Transform2D(Point(200f, 150f)),
                    blur = true,
                )
                .withCover(Cover.Outside)
        val crop = ImageTransform(CropBox(Point(220f, 150f), 320f, 240f))

        val bitmap = fixtures.decode(fixtures.exporter.render(fixtures.document(photo, crop, loop)))

        val inside = (160..190).map { Color.red(bitmap.getPixel(it, 120)) }
        assertTrue(0 in inside && 255 in inside, "sharp inside: $inside")
        for (x in 250..315) assertMidGrey(bitmap.getPixel(x, 120), "outside x=$x")
        for (x in 5..60) assertMidGrey(bitmap.getPixel(x, 235), "corner x=$x")
    }

    private fun assertMidGrey(pixel: Int, where: String) {
        val channels = listOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
        assertTrue(channels.all { it in 120..136 }, "$where: $channels")
    }

    @Test
    fun runningOutOfMemoryOnEveryTryFailsAndLeavesNoFile() = runTest {
        val alwaysOut =
            AndroidImageExporter(
                fixtures.context,
                MarkRenderer(StickerBitmapFactory()),
                fixtures.shareCache,
                fixtures.copies,
                ::OutOfMemoryCanvas,
            )

        assertFailsWith<ExportFailedException> { alwaysOut.render(document()) }

        assertEquals(emptyList(), fixtures.shareCache.directory.listFiles().orEmpty().toList())
    }

    @Test
    fun anExportThatFailsWhileEncodingLeavesNoFile() = runTest {
        val failsToEncode =
            AndroidImageExporter(
                fixtures.context,
                MarkRenderer(StickerBitmapFactory()),
                fixtures.shareCache,
                fixtures.copies,
                ::RecyclingCanvas,
            )

        assertFailsWith<IllegalStateException> { failsToEncode.render(document()) }

        assertEquals(emptyList(), fixtures.shareCache.directory.listFiles().orEmpty().toList())
    }

    /** Renders [mark] on a plain photo at full scale and at half scale, and compares where. */
    private suspend fun assertMarkHalved(mark: Mark) {
        val photo = fixtures.write("plain.png", fixtures.encode(solid(400, 300), PNG))
        val document = fixtures.document(photo, ImageTransform.full(Size(400f, 300f)), mark)
        val full = markBounds(fixtures.decode(fixtures.exporter.render(document)))
        val half = markBounds(fixtures.decode(exporter.render(document)))

        val expected = listOf(full.left, full.top, full.right, full.bottom).map { it / 2f }
        val actual = listOf(half.left, half.top, half.right, half.bottom).map { it.toFloat() }
        for ((edge, pair) in listOf("left", "top", "right", "bottom").zip(expected.zip(actual))) {
            assertEquals(pair.first, pair.second, 1.5f, "$edge: full $full, half $half")
        }
    }

    /** The bounds of every pixel clearly unlike the photo's blue, so not a faint shadow tail. */
    private fun markBounds(bitmap: Bitmap): Rect {
        val bounds = Rect(bitmap.width, bitmap.height, 0, 0)
        for (y in 0 until bitmap.height) {
            for (x in 0 until bitmap.width) {
                val pixel = bitmap.getPixel(x, y)
                val unlike =
                    Color.red(pixel) + Color.green(pixel) + 255 - Color.blue(pixel) > UNLIKE
                if (unlike) bounds.union(x, y)
            }
        }
        return bounds.apply {
            right += 1
            bottom += 1
        }
    }

    private fun assertEdgesAre(color: Int, bitmap: Bitmap) {
        val edges =
            (0 until bitmap.width).flatMap { listOf(it to 0, it to bitmap.height - 1) } +
                (0 until bitmap.height).flatMap { listOf(0 to it, bitmap.width - 1 to it) }
        for ((x, y) in edges) {
            val pixel = bitmap.getPixel(x, y)
            if (pixel != color) {
                throw AssertionError("($x, $y) is ${Integer.toHexString(pixel)}")
            }
        }
    }

    private fun document() =
        fixtures.document(
            fixtures.write(
                "photo.png",
                fixtures.encode(solid(400, 300), Bitmap.CompressFormat.PNG),
            ),
            ImageTransform.full(Size(400f, 300f)),
            redStroke(Point(40f, 150f), Point(360f, 150f), width = 10f),
        )

    private companion object {
        val PNG = Bitmap.CompressFormat.PNG
        const val UNLIKE = 96
    }

    private fun isRed(pixel: Int): Boolean = Color.red(pixel) > 200 && Color.blue(pixel) < 60
}

/** Recycles its bitmap once the marks are drawn, so encoding it fails. */
private class RecyclingCanvas(private val bitmap: Bitmap) : Canvas(bitmap) {
    override fun restore() {
        super.restore()
        bitmap.recycle()
    }
}

private class OutOfMemoryCanvas(bitmap: Bitmap) : Canvas(bitmap) {
    override fun drawBitmap(bitmap: Bitmap, matrix: Matrix, paint: Paint?) {
        throw OutOfMemoryError("test")
    }
}
