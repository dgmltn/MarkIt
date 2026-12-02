package com.dgmltn.markit.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.render.BlurredPhoto
import com.dgmltn.markit.domain.geometry.Size
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotSame
import kotlin.test.assertNull
import kotlin.test.assertTrue
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class BlurredPhotoTest {
    private fun blank(width: Int, height: Int): Bitmap =
        Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)

    private fun blurredSize(width: Int, height: Int): Pair<Int, Int> {
        val photo = blank(width, height)
        val blurred = BlurredPhoto.of(photo, Size(width.toFloat(), height.toFloat())).bitmap
        assertNotSame(photo, blurred)
        return blurred.width to blurred.height
    }

    /** Black and white columns one pixel wide. */
    private fun stripes(width: Int, height: Int): Bitmap {
        val row = IntArray(width) { if (it % 2 == 0) Color.BLACK else Color.WHITE }
        return blank(width, height).apply {
            for (y in 0 until height) setPixels(row, 0, width, 0, y, width, 1)
        }
    }

    /** A picture with large and small features, drawn at any size. */
    private fun scene(width: Int, height: Int): Bitmap =
        blank(width, height).apply {
            val canvas = Canvas(this)
            canvas.drawColor(Color.rgb(30, 90, 160))
            canvas.scale(width / 400f, height / 300f)
            val paint = Paint(Paint.ANTI_ALIAS_FLAG)
            canvas.drawRect(40f, 30f, 220f, 160f, paint.apply { color = Color.YELLOW })
            canvas.drawCircle(300f, 200f, 70f, paint.apply { color = Color.RED })
            paint.color = Color.WHITE
            for (i in 0 until 12) canvas.drawRect(60f + i * 12, 200f, 66f + i * 12, 260f, paint)
        }

    private fun channels(pixel: Int) =
        listOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))

    @Test
    fun theLongerSideIsSixteenPixels() {
        assertEquals(16 to 12, blurredSize(4000, 3000))
        assertEquals(12 to 16, blurredSize(3000, 4000))
    }

    @Test
    fun fineDetailIsAveragedAway() {
        val blurred = BlurredPhoto.of(stripes(1024, 768), Size(1024f, 768f)).bitmap

        for (y in 0 until blurred.height) {
            for (x in 0 until blurred.width) {
                val pixel = blurred.getPixel(x, y)
                assertTrue(channels(pixel).all { abs(it - 128) <= 8 }, "($x, $y) is $pixel")
            }
        }
    }

    @Test
    fun theSamePhotoAtTwoSizesBlursTheSame() {
        val imageSize = Size(4096f, 3072f)
        val large = BlurredPhoto.of(scene(2048, 1536), imageSize).bitmap
        val small = BlurredPhoto.of(scene(512, 384), imageSize).bitmap

        assertEquals(large.width to large.height, small.width to small.height)
        for (y in 0 until large.height) {
            for (x in 0 until large.width) {
                val a = channels(large.getPixel(x, y))
                val b = channels(small.getPixel(x, y))
                assertTrue(a.zip(b).all { (p, q) -> abs(p - q) <= 6 }, "($x, $y): $a and $b")
            }
        }
    }

    @Test
    fun aSmallOrThinPhotoIsNotUpscaled() {
        assertEquals(10 to 5, blurredSize(10, 5))
        assertEquals(1 to 16, blurredSize(1, 300))
    }

    /** A bar as tall as a plate's letters in a photo the plate nearly fills. */
    @Test
    fun theLettersOfACloseUpPlateLeaveAlmostNoContrast() {
        val photo = blank(1600, 1066).apply { eraseColor(Color.WHITE) }
        val canvas = Canvas(photo)
        val ink = Paint().apply { color = Color.BLACK }
        for (x in 200 until 1400 step 100) {
            canvas.drawRect(x.toFloat(), 400f, x + 50f, 660f, ink)
        }

        val row = BlurredPhoto.of(photo, Size(1600f, 1066f)).bitmap
        val y = row.height / 2
        val inside = (4..11).map { Color.red(row.getPixel(it, y)) }

        assertTrue(inside.max() - inside.min() <= 24, "$inside")
    }

    @Test
    fun aTransparentPhotoBlursToAnOpaqueCopy() {
        val photo = blank(200, 200)
        Canvas(photo).drawRect(80f, 80f, 120f, 120f, Paint().apply { color = Color.BLACK })

        val blurred = BlurredPhoto.of(photo, Size(200f, 200f)).bitmap

        for (y in 0 until blurred.height) {
            for (x in 0 until blurred.width) {
                assertEquals(255, Color.alpha(blurred.getPixel(x, y)), "($x, $y)")
            }
        }
    }

    @Test
    fun aPhotoThatCannotBeBlurredGivesNull() {
        val gone = blank(200, 200).apply { recycle() }

        assertNull(BlurredPhoto.ofOrNull(gone, Size(200f, 200f)))
    }
}
