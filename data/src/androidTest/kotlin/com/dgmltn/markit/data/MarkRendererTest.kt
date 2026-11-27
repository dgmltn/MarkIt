package com.dgmltn.markit.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.render.AndroidTextMeasurer
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.data.render.toMatrix
import com.dgmltn.markit.domain.geometry.Affine
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StickerOutline
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.TextStyleKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class MarkRendererTest {
    private val renderer = MarkRenderer(StickerBitmapFactory())
    private val red = ArgbColor(Color.RED)
    private val yellow = ArgbColor(0xFFFFD60A.toInt())
    private val strokeId = MarkId("stroke")

    private val redStroke =
        StrokeMark(
            id = strokeId,
            points = listOf(Point(-50f, 0f), Point(50f, 0f)),
            color = red,
            width = 10f,
            fill = false,
            transform = Transform2D(Point(100f, 100f)),
        )

    private fun document(vararg marks: Mark) =
        EditorDocument(
            source = ImageRef("file:///unused"),
            transform = ImageTransform.full(Size(200f, 200f)),
            marks = marks.toList(),
        )

    private fun render(
        vararg marks: Mark,
        hidden: MarkId? = null,
        imageToCanvas: Matrix = Matrix(),
        prepare: (Canvas) -> Unit = {},
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        prepare(canvas)
        renderer.draw(canvas, document(*marks), imageToCanvas, hidden)
        return bitmap
    }

    @Test
    fun aRedStrokeIsDrawnAlongItsPathOnly() {
        val bitmap = render(redStroke)
        assertEquals(Color.RED, bitmap.getPixel(100, 100))
        assertEquals(Color.RED, bitmap.getPixel(60, 103))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(10, 10))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(100, 120))
    }

    @Test
    fun aHiddenMarkIsNotDrawn() {
        val bitmap = render(redStroke, hidden = strokeId)
        assertTrue(bitmap.isBlank())
    }

    @Test
    fun aMarkOutsideTheClipLeavesTheBitmapUntouched() {
        val bitmap = render(redStroke) { it.clipRect(0f, 0f, 40f, 40f) }
        assertTrue(bitmap.isBlank())
    }

    @Test
    fun theImageToCanvasMatrixPlacesTheMark() {
        val halfSize = Affine.scale(0.5f, 0.5f).toMatrix()
        val bitmap = render(redStroke, imageToCanvas = halfSize)
        assertEquals(Color.RED, bitmap.getPixel(50, 50))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(100, 100))
    }

    @Test
    fun theStrokeWidthIsNotScaledByTheMarksTransform() {
        val stretched = redStroke.copy(transform = redStroke.transform.copy(scaleY = 4f))
        val bitmap = render(stretched)
        assertEquals(Color.RED, bitmap.getPixel(100, 103))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(100, 110))
    }

    @Test
    fun aFilledStrokeIsTintedAtAQuarterAlpha() {
        val square =
            redStroke.copy(
                points =
                    listOf(Point(-40f, -40f), Point(40f, -40f), Point(40f, 40f), Point(-40f, 40f)),
                fill = true,
            )
        val inside = render(square).getPixel(100, 100)
        assertEquals(64f, Color.alpha(inside).toFloat(), 2f)
        assertEquals(255, Color.red(inside))
    }

    @Test
    fun anOpenArrowheadMeetsTheShaftWithoutAGap() {
        val arrow =
            ArrowMark(
                id = MarkId("arrow"),
                start = Point(20f, 100f),
                end = Point(180f, 100f),
                bend = null,
                head = ArrowHead.Open,
                color = red,
                width = 8f,
            )
        val bitmap = render(arrow)
        for (x in 20..180) assertEquals(Color.RED, bitmap.getPixel(x, 100), "x=$x")
        val barbEnd = Point(180f - 3.5f * 8f, 100f - 2f * 8f)
        assertEquals(Color.RED, bitmap.getPixel(barbEnd.x.toInt() + 2, barbEnd.y.toInt() + 2))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(160, 100 - 30))
    }

    @Test
    fun aFilledArrowheadIsSolidAndNoHeadDrawsJustTheShaft() {
        val arrow =
            ArrowMark(
                id = MarkId("arrow"),
                start = Point(20f, 100f),
                end = Point(180f, 100f),
                bend = null,
                head = ArrowHead.Filled,
                color = red,
                width = 8f,
            )
        val headProbe = Point(180f - 3f * 8f, 100f - 1.5f * 8f)
        assertEquals(Color.RED, render(arrow).getPixel(headProbe.x.toInt(), headProbe.y.toInt()))
        val none = render(arrow.copy(head = ArrowHead.None))
        assertEquals(Color.TRANSPARENT, none.getPixel(headProbe.x.toInt(), headProbe.y.toInt()))
        assertEquals(Color.RED, none.getPixel(176, 100))
    }

    @Test
    fun aBoxTextMarkDrawsItsBoxInTheColourAroundTheCentre() {
        val text =
            TextMark(
                id = MarkId("text"),
                text = "Hi",
                style = TextStyleKind.Box,
                color = yellow,
                fontSize = 30f,
                transform = Transform2D(Point(100f, 100f)),
            )
        val size = AndroidTextMeasurer().measure("Hi", TextStyleKind.Box, 30f)
        val bitmap = render(text)
        val nearLeftEdge = (100f - size.width / 2f + 4f).toInt()
        assertEquals(yellow.argb, bitmap.getPixel(nearLeftEdge, 100))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel((100f - size.width / 2f - 3f).toInt(), 100))
    }

    @Test
    fun aMirroredTextMarkStillDraws() {
        val text =
            TextMark(
                id = MarkId("text"),
                text = "Hi",
                style = TextStyleKind.Box,
                color = yellow,
                fontSize = 30f,
                transform = Transform2D(Point(100f, 100f), scaleX = -1f),
            )
        val size = AndroidTextMeasurer().measure("Hi", TextStyleKind.Box, 30f)
        val bitmap = render(text)
        assertEquals(yellow.argb, bitmap.getPixel((100f + size.width / 2f - 4f).toInt(), 100))
    }

    @Test
    fun aStickerHasItsOutlineAroundTheGlyph() {
        val sticker =
            StickerMark(
                id = MarkId("sticker"),
                content = StickerContent.Emoji("🔴"),
                outline = StickerOutline(color = ArgbColor.White, width = 6f),
                size = 80f,
                transform = Transform2D(Point(100f, 100f)),
                flipped = false,
            )
        val bitmap = render(sticker)
        val discEdge = bitmap.getPixel(100 - 36, 100)
        assertTrue(Color.red(discEdge) > 200, Integer.toHexString(discEdge))
        assertTrue(Color.green(discEdge) < 100, Integer.toHexString(discEdge))
        assertEquals(Color.WHITE, bitmap.getPixel(100 - 42, 100))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(100, 100 - 60))
    }

    @Test
    fun anEmojiStickerDrawsSomething() {
        val sticker =
            StickerMark(
                id = MarkId("sticker"),
                content = StickerContent.Emoji("🔥"),
                outline = StickerOutline(width = 4f),
                size = 80f,
                transform = Transform2D(Point(100f, 100f)),
                flipped = true,
            )
        val bitmap = render(sticker)
        assertTrue(Color.alpha(bitmap.getPixel(100, 100)) > 0)
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(5, 5))
    }

    @Test
    fun marksLookTheSameAtAnyCanvasScale() {
        val text =
            TextMark(
                id = MarkId("text"),
                text = "Hi",
                style = TextStyleKind.Plain,
                color = ArgbColor(Color.WHITE),
                fontSize = 40f,
                transform = Transform2D(Point(70f, 100f)),
            )
        val sticker =
            StickerMark(
                id = MarkId("sticker"),
                content = StickerContent.Emoji("🔵"),
                outline = StickerOutline(width = 5f),
                size = 60f,
                transform = Transform2D(Point(150f, 100f)),
                flipped = false,
            )
        val atOne = render(text, sticker)
        val doubled =
            listOf(text, sticker).map {
                when (it) {
                    is TextMark ->
                        it.copy(fontSize = 80f, transform = Transform2D(Point(140f, 200f)))
                    is StickerMark ->
                        it.copy(
                            size = 120f,
                            outline = it.outline.copy(width = 10f),
                            transform = Transform2D(Point(300f, 200f)),
                        )
                    else -> it
                }
            }
        val atHalf =
            render(*doubled.toTypedArray(), imageToCanvas = Affine.scale(0.5f, 0.5f).toMatrix())
        assertEquals(
            atOne.inkedPixels().toFloat(),
            atHalf.inkedPixels().toFloat(),
            atOne.inkedPixels() * 0.05f,
        )
    }

    @Test
    fun aBoxIsWiderAndTallerThanPlainText() {
        val measurer = AndroidTextMeasurer()
        val plain = measurer.measure("Hi", TextStyleKind.Plain, 30f)
        val box = measurer.measure("Hi", TextStyleKind.Box, 30f)
        assertTrue(box.width > plain.width, "$box vs $plain")
        assertTrue(box.height > plain.height, "$box vs $plain")
    }

    @Test
    fun doublingTheFontSizeDoublesTheMeasuredSize() {
        val measurer = AndroidTextMeasurer()
        for (style in TextStyleKind.entries) {
            val small = measurer.measure("Hi", style, 30f)
            val large = measurer.measure("Hi", style, 60f)
            assertEquals(2f, large.width / small.width, 0.04f, "$style width")
            assertEquals(2f, large.height / small.height, 0.04f, "$style height")
        }
    }

    @Test
    fun eachLineAddsHeight() {
        val measurer = AndroidTextMeasurer()
        val one = measurer.measure("Hi", TextStyleKind.Plain, 30f)
        val two = measurer.measure("Hi\nthere", TextStyleKind.Plain, 30f)
        assertEquals(2f, two.height / one.height, 0.1f)
        assertTrue(two.width > one.width)
    }

    @Test
    fun aTurnedMarkIsDrawnAlongItsTurnedPath() {
        val turned = redStroke.copy(transform = redStroke.transform.copy(rotationDegrees = 90f))
        val bitmap = render(turned)
        assertEquals(Color.RED, bitmap.getPixel(100, 60))
        assertEquals(Color.RED, bitmap.getPixel(100, 140))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(60, 100))
    }

    @Test
    fun aTurnedImageToCanvasMatrixTurnsTheMarks() {
        val quarterTurn =
            (Affine.translate(100f, 100f) * Affine.rotate(90f) * Affine.translate(-100f, -100f))
                .toMatrix()
        val bitmap = render(redStroke, imageToCanvas = quarterTurn)
        assertEquals(Color.RED, bitmap.getPixel(100, 60))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(60, 100))
    }

    @Test
    fun plainTextIsDrawnInItsColourAndOutlinedTextIsRingedInTheContrastingColour() {
        val plain =
            TextMark(
                id = MarkId("text"),
                text = "H",
                style = TextStyleKind.Plain,
                color = yellow,
                fontSize = 80f,
                transform = Transform2D(Point(100f, 100f)),
            )
        val plainPixels = render(plain).pixels()
        val outlinePixels = render(plain.copy(style = TextStyleKind.Outline)).pixels()

        assertTrue(yellow.argb in plainPixels)
        assertTrue(Color.BLACK !in plainPixels)
        assertTrue(yellow.argb in outlinePixels)
        assertTrue(Color.BLACK in outlinePixels)
    }

    private fun Bitmap.pixels(): Set<Int> {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels.toSet()
    }

    private fun Bitmap.inkedPixels(): Int {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels.count { Color.alpha(it) > 16 }
    }

    private fun Bitmap.isBlank(): Boolean {
        val pixels = IntArray(width * height)
        getPixels(pixels, 0, width, 0, 0, width, height)
        return pixels.all { it == Color.TRANSPARENT }
    }
}
