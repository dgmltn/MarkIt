package com.dgmltn.markit.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.render.AndroidTextMeasurer
import com.dgmltn.markit.data.render.BlurredPhoto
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
        blurred: BlurredPhoto? = null,
        prepare: (Canvas) -> Unit = {},
    ): Bitmap {
        val bitmap = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bitmap)
        prepare(canvas)
        renderer.draw(canvas, document(*marks), imageToCanvas, hidden, blurred = blurred)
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
    fun aFilledSolidStrokeIsTintedAtFortyPercent() {
        val square =
            redStroke.copy(
                points =
                    listOf(Point(-40f, -40f), Point(40f, -40f), Point(40f, 40f), Point(-40f, 40f)),
                fill = true,
            )
        val inside = render(square).getPixel(100, 100)
        assertEquals(102f, Color.alpha(inside).toFloat(), 2f)
        assertEquals(255, Color.red(inside))
    }

    private val seeThroughRed = ArgbColor(0x66FF0000)

    private fun renderOnWhite(vararg marks: Mark): Bitmap =
        render(*marks) { it.drawColor(Color.WHITE) }

    @Test
    fun aSeeThroughStrokeThatCrossesItselfIsOneTint() {
        val cross =
            redStroke.copy(
                points =
                    listOf(Point(-40f, -40f), Point(40f, 40f), Point(40f, -40f), Point(-40f, 40f)),
                color = seeThroughRed,
            )
        val bitmap = renderOnWhite(cross)
        assertEquals(bitmap.getPixel(80, 80), bitmap.getPixel(100, 100))
        assertEquals(153f, Color.green(bitmap.getPixel(80, 80)).toFloat(), 2f)
    }

    @Test
    fun aSeeThroughArrowIsOneTintWhereHeadMeetsShaft() {
        val arrow =
            ArrowMark(
                id = MarkId("arrow"),
                start = Point(20f, 100f),
                end = Point(180f, 100f),
                bend = null,
                head = ArrowHead.Filled,
                color = seeThroughRed,
                width = 8f,
            )
        val bitmap = renderOnWhite(arrow)
        val shaft = bitmap.getPixel(80, 100)
        assertEquals(153f, Color.green(shaft).toFloat(), 2f)
        for (x in 150..170) assertEquals(shaft, bitmap.getPixel(x, 100), "x=$x")
    }

    @Test
    fun aFilledHighlightIsOneEvenTint() {
        val square =
            redStroke.copy(
                points =
                    listOf(Point(-40f, -40f), Point(40f, -40f), Point(40f, 40f), Point(-40f, 40f)),
                color = seeThroughRed,
                fill = true,
            )
        val bitmap = renderOnWhite(square)
        val outerHalf = bitmap.getPixel(100, 57)
        assertEquals(outerHalf, bitmap.getPixel(100, 63))
        assertEquals(outerHalf, bitmap.getPixel(100, 100))
        assertEquals(153f, Color.green(outerHalf).toFloat(), 2f)
    }

    @Test
    fun twoSeeThroughStrokesBuildUpWhereTheyCross() {
        val across = redStroke.copy(color = seeThroughRed)
        val down =
            across.copy(id = MarkId("down"), points = listOf(Point(0f, -50f), Point(0f, 50f)))
        val bitmap = renderOnWhite(across, down)
        assertTrue(
            Color.green(bitmap.getPixel(100, 100)) < Color.green(bitmap.getPixel(70, 100)) - 20,
        )
    }

    /** Black on the left half and white on the right, the size of the test image. */
    private val halves =
        Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888).apply {
            eraseColor(Color.BLACK)
            Canvas(this).apply { clipRect(100, 0, 200, 200) }.drawColor(Color.WHITE)
        }
    private val blurredHalves = BlurredPhoto.of(halves, Size(200f, 200f))
    private val blurStroke = redStroke.copy(color = seeThroughRed, blur = true)

    private fun renderOnHalves(
        mark: Mark,
        blurred: BlurredPhoto? = blurredHalves,
        imageToCanvas: Matrix = Matrix(),
    ): Bitmap =
        render(mark, imageToCanvas = imageToCanvas, blurred = blurred) {
            it.drawBitmap(halves, imageToCanvas, null)
        }

    private fun assertGrey(pixel: Int, range: IntRange) {
        assertEquals(255, Color.alpha(pixel))
        val channels = listOf(Color.red(pixel), Color.green(pixel), Color.blue(pixel))
        assertTrue(channels.all { it in range }, "channels $channels")
        assertTrue(channels.max() - channels.min() <= 2, "not grey: $channels")
    }

    @Test
    fun aBlurStrokeShowsTheBlurredCopyNotItsColour() {
        val bitmap = renderOnHalves(blurStroke)
        assertGrey(bitmap.getPixel(100, 100), 64..192)
        assertEquals(Color.BLACK, bitmap.getPixel(60, 120))
    }

    @Test
    fun aFilledBlurStrokeBlursItsWholeInside() {
        val loop =
            blurStroke.copy(
                points =
                    listOf(Point(-40f, -40f), Point(40f, -40f), Point(40f, 40f), Point(-40f, 40f)),
                fill = true,
            )
        val bitmap = renderOnHalves(loop)
        assertEquals(renderOnHalves(blurStroke).getPixel(100, 100), bitmap.getPixel(100, 100))
        assertEquals(bitmap.getPixel(100, 100), bitmap.getPixel(100, 75))
        assertGrey(bitmap.getPixel(100, 75), 64..192)
    }

    @Test
    fun aBlurStrokeHidesInkOnATransparentPhoto() {
        val photo = Bitmap.createBitmap(200, 200, Bitmap.Config.ARGB_8888)
        val ink = Paint().apply { color = Color.BLACK }
        for (x in 60 until 140 step 8) Canvas(photo).drawRect(x + 0f, 96f, x + 2f, 104f, ink)

        val bitmap =
            render(blurStroke, blurred = BlurredPhoto.of(photo, Size(200f, 200f))) {
                it.drawBitmap(photo, 0f, 0f, null)
            }

        val along = (60..139).map { bitmap.getPixel(it, 100) }
        assertTrue(along.all { Color.alpha(it) == 255 })
        for ((left, right) in along.zipWithNext()) {
            assertEquals(Color.red(left).toFloat(), Color.red(right).toFloat(), 4f)
        }
    }

    @Test
    fun aBlurStrokeWithNoBlurredCopyIsOpaqueGrey() {
        val bitmap = renderOnHalves(blurStroke, blurred = null)
        assertEquals(0xFF808080.toInt(), bitmap.getPixel(100, 100))
        assertEquals(0xFF808080.toInt(), bitmap.getPixel(60, 100))
    }

    @Test
    fun aBlurStrokeHidesTheSameSpotAfterATurn() {
        val upright = renderOnHalves(blurStroke).getPixel(97, 100)
        val quarterTurn = Matrix().apply { setRotate(90f, 100f, 100f) }

        val turned = renderOnHalves(blurStroke, imageToCanvas = quarterTurn).getPixel(100, 97)

        assertGrey(upright, 16..127)
        assertEquals(Color.red(upright).toFloat(), Color.red(turned).toFloat(), 6f)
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
    fun aStartHeadDrawsAtTheStartAsWellAsTheEnd() {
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
        val startProbe = Point(20f + 3f * 8f, 100f - 1.5f * 8f)
        val endProbe = Point(180f - 3f * 8f, 100f - 1.5f * 8f)
        val plain = render(arrow)
        assertEquals(Color.TRANSPARENT, plain.getPixel(startProbe.x.toInt(), startProbe.y.toInt()))

        val both = render(arrow.copy(startHead = ArrowHead.Filled))
        assertEquals(Color.RED, both.getPixel(startProbe.x.toInt(), startProbe.y.toInt()))
        assertEquals(Color.RED, both.getPixel(endProbe.x.toInt(), endProbe.y.toInt()))
    }

    @Test
    fun aReversedStartHeadSpreadsAtTheStartWithNothingBehindIt() {
        val arrow =
            ArrowMark(
                id = MarkId("arrow"),
                start = Point(40f, 100f),
                end = Point(180f, 100f),
                bend = null,
                head = ArrowHead.Filled,
                color = red,
                width = 8f,
                startHead = ArrowHead.FilledReversed,
            )
        val bitmap = render(arrow)

        assertEquals(Color.RED, bitmap.getPixel(42, 100 - 12))
        assertEquals(Color.RED, bitmap.getPixel(60, 100))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(40 - 6, 100))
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
