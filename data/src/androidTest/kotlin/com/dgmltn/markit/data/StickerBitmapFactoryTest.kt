package com.dgmltn.markit.data

import android.graphics.Bitmap
import android.graphics.BlurMaskFilter
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.Rect
import android.graphics.RectF
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.render.DrawMode
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.data.render.StickerLayers
import com.dgmltn.markit.data.render.StickerLayout
import com.dgmltn.markit.data.render.dilateAlpha
import com.dgmltn.markit.data.render.estimatedByteCount
import com.dgmltn.markit.data.render.renderStickerLayers
import com.dgmltn.markit.data.render.stickerLayout
import com.dgmltn.markit.data.render.toMatrix
import com.dgmltn.markit.domain.geometry.Affine
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StickerOutline
import java.nio.ByteBuffer
import java.util.concurrent.Executor
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue
import org.junit.runner.RunWith

/**
 * Both cases rasterise the glyph at 200 px, but one gets there by mark scale and the other by
 * canvas zoom, so their shadow padding differs.
 */
@RunWith(AndroidJUnit4::class)
class StickerBitmapFactoryTest {
    private val disc =
        StickerMark(
            id = MarkId("sticker"),
            content = StickerContent.Emoji(RED_CIRCLE),
            outline = StickerOutline(enabled = false, width = 5f),
            size = 100f,
            transform = Transform2D(Point(150f, 150f)),
            flipped = false,
        )
    private val outlined = disc.copy(outline = disc.outline.copy(enabled = true))
    private val pointing = outlined.copy(content = StickerContent.Emoji("\uD83D\uDC49"))
    private val scaledUp = disc.copy(transform = disc.transform.copy(scaleX = 2f, scaleY = 2f))
    private val zoomedIn = disc.copy(transform = Transform2D(Point(75f, 75f)))
    private val zoom = Affine.scale(2f, 2f).toMatrix()
    private val queue = QueuedExecutor()

    /** How many layers factories made with [counting] have rendered. */
    private val renders = AtomicInteger()
    private val counting: (StickerMark, StickerLayout) -> StickerLayers = { mark, layout ->
        renders.incrementAndGet()
        renderStickerLayers(mark, layout)
    }

    @Test
    fun eachStickerGetsABitmapWithItsOwnPadding() {
        for (order in listOf(listOf(true, false), listOf(false, true))) {
            val factory = StickerBitmapFactory()
            for (first in order) {
                val (mark, pixelScale) = if (first) scaledUp to 1f else zoomedIn to 2f
                assertEquals(
                    stickerLayout(mark, pixelScale).sidePx,
                    factory.sticker(mark, pixelScale, DrawMode.Exact).glyph.width,
                    "scaledUp first: ${order.first()}, this is scaledUp: $first",
                )
            }
        }
    }

    @Test
    fun eachStickerIsDrawnAtItsOwnSizeWhicheverIsCachedFirst() {
        val alone = MarkRenderer(StickerBitmapFactory()).drawnDiscWidth(scaledUp, Matrix())
        for (scaledUpFirst in listOf(true, false)) {
            val renderer = MarkRenderer(StickerBitmapFactory())
            val cases =
                listOf(scaledUp to Matrix(), zoomedIn to zoom).let {
                    if (scaledUpFirst) it else it.reversed()
                }
            for ((mark, imageToCanvas) in cases) {
                val width = renderer.drawnDiscWidth(mark, imageToCanvas)
                assertEquals(alone.toFloat(), width.toFloat(), 3f, "scaledUp first: $scaledUpFirst")
            }
        }
    }

    @Test
    fun aFirstDrawWithNothingCachedRendersAtOnce() {
        val factory = StickerBitmapFactory(queue, renderLayers = counting)
        val sticker = factory.sticker(outlined, 1f, DrawMode.Screen)
        assertEquals(stickerLayout(outlined, 1f), sticker.layout)
        assertEquals(1, renders.get())
        assertTrue(queue.isEmpty())
    }

    @Test
    fun aResizedStickerIsStretchedUntilItsExactBitmapIsRenderedInTheBackground() {
        val factory = StickerBitmapFactory(queue, renderLayers = counting)
        val resizedMark = outlined.scaledBy(1.5f)
        val first = factory.sticker(outlined, 1f, DrawMode.Screen)
        val standIn = factory.sticker(resizedMark, 1f, DrawMode.Screen)
        assertSame(first, standIn)
        assertEquals(stickerLayout(outlined, 1f), standIn.layout)
        assertEquals(1, renders.get())
        assertEquals(0, factory.ready.value)

        queue.runAll()

        assertEquals(1, factory.ready.value)
        val exact = factory.sticker(resizedMark, 1f, DrawMode.Screen)
        assertEquals(stickerLayout(resizedMark, 1f), exact.layout)
        assertEquals(2, renders.get())
        assertTrue(queue.isEmpty())
    }

    @Test
    fun whileAGestureIsLiveAResizedStickerIsStretchedWithoutRendering() {
        val factory = StickerBitmapFactory(queue, renderLayers = counting)
        val first = factory.sticker(outlined, 1f, DrawMode.Gesture)
        val resized = factory.sticker(outlined.scaledBy(1.5f), 1f, DrawMode.Gesture)
        assertSame(first, resized)
        assertEquals(stickerLayout(outlined, 1f), resized.layout)
        assertTrue(queue.isEmpty())
        assertEquals(1, renders.get())
    }

    @Test
    fun aNewOutlineWidthShowsThePreviousWidthUntilItIsRendered() {
        val factory = StickerBitmapFactory(queue, renderLayers = counting)
        val wider = outlined.copy(outline = outlined.outline.copy(width = 8f))
        val previous = factory.sticker(outlined, 1f, DrawMode.Gesture)
        val standIn = factory.sticker(wider, 1f, DrawMode.Gesture)
        assertSame(previous, standIn)
        assertEquals(1, renders.get())

        queue.runAll()

        val exact = factory.sticker(wider, 1f, DrawMode.Gesture)
        assertEquals(stickerLayout(wider, 1f), exact.layout)
        assertEquals(2, renders.get())
    }

    @Test
    fun rapidResizesRenderOnlyTheNewestSize() {
        val factory = StickerBitmapFactory(queue, renderLayers = counting)
        factory.sticker(outlined, 1f, DrawMode.Screen)
        val sizes = (1..20).map { outlined.scaledBy(1f + it / 20f) }
        for (mark in sizes) factory.sticker(mark, 1f, DrawMode.Screen)

        queue.runAll()

        assertEquals(2, renders.get())
        val last = factory.sticker(sizes.last(), 1f, DrawMode.Screen)
        assertEquals(stickerLayout(sizes.last(), 1f), last.layout)
        assertEquals(2, renders.get())
    }

    @Test
    fun stickersTooBigToCacheTogetherSettleOnAStandInUntilOneIsRemoved() {
        val small = outlined
        val large = outlined.copy(id = MarkId("large")).scaledBy(1.2f)
        val sizes = StickerBitmapFactory(queue)
        val smallBytes = sizes.sticker(small, 1f, DrawMode.Exact).byteCount
        val largeBytes = sizes.sticker(large, 1f, DrawMode.Exact).byteCount
        val factory =
            StickerBitmapFactory(
                queue,
                renderLayers = counting,
                cacheBytes = largeBytes + smallBytes / 2,
            )
        val renderer = MarkRenderer(factory)
        val both =
            EditorDocument(
                ImageRef("file:///unused"),
                ImageTransform.full(Size(300f, 300f)),
                listOf(small, large),
            )

        repeat(DRAWS) {
            renderer.draw(Canvas(canvasBitmap()), both, Matrix(), mode = DrawMode.Screen)
            queue.runAll()
        }
        val settled = renders.get()
        renderer.draw(Canvas(canvasBitmap()), both, Matrix(), mode = DrawMode.Screen)
        assertTrue(queue.isEmpty(), "still asking for renders after $settled")
        assertTrue(settled <= 3, "$settled renders")

        repeat(2) {
            renderer.draw(Canvas(canvasBitmap()), document(large), Matrix(), mode = DrawMode.Screen)
            queue.runAll()
        }
        assertEquals(stickerLayout(large, 1f), factory.sticker(large, 1f, DrawMode.Screen).layout)
    }

    @Test
    fun theSizeEstimateIsNeverBelowTheRenderedSize() {
        val factory = StickerBitmapFactory(queue, renderLayers = counting)
        for (enabled in listOf(true, false)) for (scale in listOf(0.2f, 1f, 4f)) {
            val mark =
                outlined.copy(outline = outlined.outline.copy(enabled = enabled)).scaledBy(scale)
            val layers = factory.sticker(mark, 1f, DrawMode.Exact)
            assertTrue(
                estimatedByteCount(layers.layout) >= layers.byteCount,
                "outline $enabled, scale $scale: ${estimatedByteCount(layers.layout)} < ${layers.byteCount}",
            )
        }
    }

    @Test
    fun equalStickersThatCannotBothBeCachedStopAskingForRenders() {
        val (first, second, budget) = twoStickersOneFits()
        val factory = StickerBitmapFactory(queue, renderLayers = counting, cacheBytes = budget)
        assertSettles(factory, first, second)
    }

    @Test
    fun aRenderTooBigForItsRoomIsDroppedEvenWhenTheEstimateIsTooLow() {
        val (first, second, budget) = twoStickersOneFits()
        val factory =
            StickerBitmapFactory(
                queue,
                renderLayers = counting,
                cacheBytes = budget,
                estimate = { 1 },
            )
        assertSettles(factory, first, second)
    }

    @Test
    fun aBackgroundRenderThatRunsOutOfMemoryLeavesTheStandInAndIsNotAskedForAgain() {
        val resizedMark = outlined.scaledBy(1.5f)
        val tooBig = stickerLayout(resizedMark, 1f)
        val factory =
            StickerBitmapFactory(
                queue,
                renderLayers = { mark, layout ->
                    if (layout == tooBig) throw OutOfMemoryError("test")
                    renderStickerLayers(mark, layout)
                },
            )
        val first = factory.sticker(outlined, 1f, DrawMode.Screen)
        factory.sticker(resizedMark, 1f, DrawMode.Screen)

        queue.runAll()

        assertEquals(0, factory.ready.value)
        assertSame(first, factory.sticker(resizedMark, 1f, DrawMode.Screen))
        assertTrue(queue.isEmpty(), "asked for the failed render again")
    }

    @Test
    fun aStandInInUseOutlastsOlderUnusedLayers() {
        val standIn = disc
        val unused = disc.copy(content = StickerContent.Emoji(YELLOW_CIRCLE))
        val pushing = disc.copy(content = StickerContent.Emoji(BLUE_CIRCLE))
        val bytes = StickerBitmapFactory(queue).sticker(standIn, 1f, DrawMode.Exact).byteCount
        val factory =
            StickerBitmapFactory(queue, renderLayers = counting, cacheBytes = 3 * bytes - 1)
        factory.sticker(standIn, 1f, DrawMode.Exact)
        factory.sticker(unused, 1f, DrawMode.Exact)
        val resized = standIn.scaledBy(1.1f)
        factory.sticker(resized, 1f, DrawMode.Gesture)
        factory.sticker(pushing, 1f, DrawMode.Exact)
        val rendered = renders.get()

        factory.sticker(resized, 1f, DrawMode.Gesture)

        assertEquals(rendered, renders.get())
    }

    @Test
    fun aResizeAskedForWhileARenderIsInFlightRendersOnceAfterIt() {
        val first = outlined.scaledBy(1.5f)
        val second = outlined.scaledBy(2f)
        var factory: StickerBitmapFactory? = null
        var askedMidRender = false
        factory =
            StickerBitmapFactory(
                queue,
                renderLayers = { mark, layout ->
                    if (layout == stickerLayout(first, 1f) && !askedMidRender) {
                        askedMidRender = true
                        checkNotNull(factory).sticker(second, 1f, DrawMode.Screen)
                    }
                    counting(mark, layout)
                },
            )
        factory.sticker(outlined, 1f, DrawMode.Screen)
        factory.sticker(first, 1f, DrawMode.Screen)

        queue.runAll()

        assertTrue(askedMidRender)
        assertEquals(3, renders.get())
        assertEquals(stickerLayout(first, 1f), factory.sticker(first, 1f, DrawMode.Screen).layout)
        assertEquals(stickerLayout(second, 1f), factory.sticker(second, 1f, DrawMode.Screen).layout)
        assertTrue(queue.isEmpty())
    }

    @Test
    fun theSizeEstimateCoversTheSmallestAndTheClampedLargestStickers() {
        val factory = StickerBitmapFactory(queue)
        for (scale in listOf(0.001f, 100f)) {
            val layers = factory.sticker(outlined.scaledBy(scale), 1f, DrawMode.Exact)
            assertTrue(
                estimatedByteCount(layers.layout) >= layers.byteCount,
                "scale $scale (${layers.layout.sidePx} px): " +
                    "${estimatedByteCount(layers.layout)} < ${layers.byteCount}",
            )
        }
    }

    /** Two outlined stickers of one glyph whose layers are the same size, and room for only one. */
    private fun twoStickersOneFits(): Triple<StickerMark, StickerMark, Int> {
        val first = outlined
        val second =
            outlined.copy(id = MarkId("second"), outline = outlined.outline.copy(width = 5.2f))
        val bytes = StickerBitmapFactory(queue).sticker(first, 1f, DrawMode.Exact).byteCount
        return Triple(first, second, 2 * bytes - 1)
    }

    /** Draws [first] and [second] until they settle, then checks [second] becomes exact alone. */
    private fun assertSettles(
        factory: StickerBitmapFactory,
        first: StickerMark,
        second: StickerMark,
    ) {
        val renderer = MarkRenderer(factory)
        val both =
            EditorDocument(
                ImageRef("file:///unused"),
                ImageTransform.full(Size(300f, 300f)),
                listOf(first, second),
            )
        repeat(DRAWS) {
            renderer.draw(Canvas(canvasBitmap()), both, Matrix(), mode = DrawMode.Screen)
            queue.runAll()
        }
        val settled = renders.get()
        renderer.draw(Canvas(canvasBitmap()), both, Matrix(), mode = DrawMode.Screen)
        assertTrue(queue.isEmpty(), "still asking for renders after $settled")
        assertTrue(settled <= 3, "$settled renders")

        repeat(2) {
            renderer.draw(
                Canvas(canvasBitmap()),
                document(second),
                Matrix(),
                mode = DrawMode.Screen,
            )
            queue.runAll()
        }
        assertEquals(stickerLayout(second, 1f), factory.sticker(second, 1f, DrawMode.Screen).layout)
    }

    @Test
    fun anExportRendersTheExactBitmapAtOnce() {
        val factory = StickerBitmapFactory(queue, renderLayers = counting)
        val resizedMark = outlined.scaledBy(1.5f)
        factory.sticker(outlined, 1f, DrawMode.Screen)
        val resized = factory.sticker(resizedMark, 1f, DrawMode.Exact)
        assertEquals(stickerLayout(resizedMark, 1f), resized.layout)
        assertEquals(resized.layout.sidePx, resized.glyph.width)
        assertEquals(2, renders.get())
        assertTrue(queue.isEmpty())
    }

    @Test
    fun aStretchedStickerCoversTheRectAnExactRenderWould() {
        val resizedMark = disc.scaledBy(1.5f)
        val onScreen = MarkRenderer(StickerBitmapFactory(queue))
        onScreen.drawnDiscBounds(disc, Matrix(), DrawMode.Gesture)
        val stretched = onScreen.drawnDiscBounds(resizedMark, Matrix(), DrawMode.Gesture)
        val exact = MarkRenderer(StickerBitmapFactory()).drawnDiscBounds(resizedMark, Matrix())
        for ((stretchedEdge, exactEdge) in stretched.edges().zip(exact.edges())) {
            assertEquals(exactEdge.toFloat(), stretchedEdge.toFloat(), 1f, "$stretched vs $exact")
        }
    }

    @Test
    fun aNewOutlineColourRendersNothing() {
        val factory = StickerBitmapFactory(queue, renderLayers = counting)
        val first = factory.sticker(outlined, 1f, DrawMode.Screen)
        val yellow = outlined.copy(outline = outlined.outline.copy(color = ArgbColor(Color.YELLOW)))
        assertSame(first, factory.sticker(yellow, 1f, DrawMode.Screen))
        assertEquals(1, renders.get())
        assertTrue(queue.isEmpty())
    }

    @Test
    fun aStandInKeepsItsOutlineThicknessWhileTheStickerIsResized() {
        val ringed = disc.copy(outline = StickerOutline(enabled = true, width = 12f))
        val doubled = ringed.scaledBy(2f)
        val onScreen = MarkRenderer(StickerBitmapFactory(queue))
        onScreen.drawnOutlineSpan(ringed, DrawMode.Gesture)
        val standIn = onScreen.drawnOutlineSpan(doubled, DrawMode.Gesture)
        val exact = MarkRenderer(StickerBitmapFactory()).drawnOutlineSpan(doubled)
        assertEquals(exact.first.toFloat(), standIn.first.toFloat(), 2f, "$standIn vs $exact")
        assertEquals(exact.last.toFloat(), standIn.last.toFloat(), 2f, "$standIn vs $exact")
    }

    @Test
    fun aSettledStickerLooksAsItDidWhenItWasDrawnFromOneBitmap() {
        val factory = StickerBitmapFactory()
        val mark =
            outlined.copy(
                outline = StickerOutline(color = ArgbColor(Color.YELLOW), width = 6f),
                transform = Transform2D(Point(150f, 150f), scaleX = 1.3f, scaleY = 1.3f),
            )
        val layered = canvasBitmap()
        MarkRenderer(factory).draw(Canvas(layered), document(mark), Matrix())
        val baked = canvasBitmap()
        drawBaked(Canvas(baked), mark, factory.sticker(mark, 1f, DrawMode.Exact))
        val worst =
            (0 until CANVAS * CANVAS).maxOf { channelDifference(layered.at(it), baked.at(it)) }
        assertTrue(worst <= BAKED_TOLERANCE, "largest channel difference $worst")
    }

    @Test
    fun mirroringAStickerRendersNothing() {
        val factory = StickerBitmapFactory(queue, renderLayers = counting)
        val first = factory.sticker(pointing, 1f, DrawMode.Screen)
        val mirrored = factory.sticker(pointing.copy(flipped = true), 1f, DrawMode.Screen)
        assertSame(first, mirrored)
        assertEquals(1, renders.get())
        assertTrue(queue.isEmpty())
    }

    @Test
    fun aMirroredStickerIsTheMirrorImageOfTheStickerShadowIncluded() {
        val renderer = MarkRenderer(StickerBitmapFactory(queue))
        val plain = canvasBitmap()
        renderer.draw(Canvas(plain), document(pointing), Matrix(), mode = DrawMode.Screen)
        val mirrored = canvasBitmap()
        renderer.draw(
            Canvas(mirrored),
            document(pointing.copy(flipped = true)),
            Matrix(),
            mode = DrawMode.Screen,
        )
        val asymmetric =
            (0 until CANVAS * CANVAS).maxOf {
                channelDifference(plain.at(it), plain.mirroredAt(it))
            }
        assertTrue(asymmetric > BAKED_TOLERANCE, "the sticker must not look the same mirrored")
        val worst =
            (0 until CANVAS * CANVAS).maxOf {
                channelDifference(mirrored.at(it), plain.mirroredAt(it))
            }
        assertTrue(worst <= BAKED_TOLERANCE, "largest channel difference $worst")
    }

    @Test
    fun aSettledMirroredStickerLooksAsItDidWhenTheMirrorWasBakedIn() {
        val mark =
            pointing.copy(
                flipped = true,
                outline = StickerOutline(color = ArgbColor(Color.YELLOW), width = 6f),
                transform = Transform2D(Point(150f, 150f), scaleX = 1.3f, scaleY = 1.3f),
            )
        val worst = differenceFromBaked(mark).max()
        assertTrue(worst <= BAKED_TOLERANCE, "largest channel difference $worst")
    }

    @Test
    fun aTurnedStretchedMirroredStickerIsAsCloseToTheBakedOneAsAnUnmirroredOne() {
        val unmirrored =
            pointing.copy(
                outline = StickerOutline(color = ArgbColor(Color.YELLOW), width = 6f),
                transform =
                    Transform2D(
                        Point(150f, 150f),
                        scaleX = 1.3f,
                        scaleY = 1.1f,
                        rotationDegrees = 30f,
                    ),
            )
        val plain = differenceFromBaked(unmirrored)
        val mirrored = differenceFromBaked(unmirrored.copy(flipped = true))
        assertTrue(
            mirrored.max() <= plain.max() + BAKED_TOLERANCE,
            "${mirrored.max()} vs ${plain.max()}",
        )
        assertTrue(mirrored.average() <= TURNED_MEAN_TOLERANCE, "mean ${mirrored.average()}")
    }

    /**
     * Each canvas pixel's [channelDifference] between [mark] drawn in layers and baked the old way.
     */
    private fun differenceFromBaked(mark: StickerMark): List<Int> {
        val factory = StickerBitmapFactory()
        val layered = canvasBitmap()
        MarkRenderer(factory).draw(Canvas(layered), document(mark), Matrix())
        val baked = canvasBitmap()
        drawBaked(
            Canvas(baked),
            mark,
            factory.sticker(mark.copy(flipped = false), 1f, DrawMode.Exact),
        )
        return (0 until CANVAS * CANVAS).map { channelDifference(layered.at(it), baked.at(it)) }
    }

    @Test
    fun aMirroredStickerExportsAsItLooksOnScreen() {
        val mark = pointing.copy(flipped = true)
        val screenFactory = StickerBitmapFactory(queue)
        val renderer = MarkRenderer(screenFactory)
        renderer.draw(Canvas(canvasBitmap()), document(pointing), Matrix(), mode = DrawMode.Screen)
        val screen = canvasBitmap()
        renderer.draw(Canvas(screen), document(mark), Matrix(), mode = DrawMode.Screen)
        val export = canvasBitmap()
        MarkRenderer(StickerBitmapFactory()).draw(Canvas(export), document(mark), Matrix())
        assertTrue(screen.sameAs(export))
    }

    private fun Bitmap.mirroredAt(index: Int): Int =
        getPixel(width - 1 - index % width, index / width)

    /**
     * Draws [unbaked], the unmirrored layers, as one bitmap the way stickers were drawn before they
     * had layers, with any mirror baked into the glyph before its outline and shadow were made.
     */
    private fun drawBaked(canvas: Canvas, mark: StickerMark, unbaked: StickerLayers) {
        val layers = if (mark.flipped) bakeMirror(unbaked) else unbaked
        val layout = layers.layout
        val bitmap = Bitmap.createBitmap(layout.sidePx, layout.sidePx, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply {
            val shadowPaint = Paint(Paint.FILTER_BITMAP_FLAG).apply { color = 0x66000000 }
            drawBitmap(
                layers.shadow,
                layers.shadowLeft.toFloat(),
                layers.shadowTop + layout.shadowOffsetPx,
                shadowPaint,
            )
            layers.outline?.let {
                drawBitmap(it, 0f, 0f, Paint().apply { color = mark.outline.color.argb })
            }
            drawBitmap(layers.glyph, 0f, 0f, null)
        }
        val extent = layout.sidePx / 2f / (layout.contentPx / mark.size)
        canvas.save()
        canvas.concat(mark.transform.toAffine().toMatrix())
        canvas.drawBitmap(
            bitmap,
            null,
            RectF(-extent, -extent, extent, extent),
            Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG),
        )
        canvas.restore()
    }

    /** [layers] rebuilt from a mirrored glyph: its outline dilated and its shadow blurred again. */
    private fun bakeMirror(layers: StickerLayers): StickerLayers {
        val layout = layers.layout
        val side = layout.sidePx
        val glyph = Bitmap.createBitmap(side, side, Bitmap.Config.ARGB_8888)
        Canvas(glyph).apply {
            scale(-1f, 1f, side / 2f, side / 2f)
            drawBitmap(layers.glyph, 0f, 0f, null)
        }
        val outline =
            if (layout.outlineRadiusPx > 0) {
                val pixels =
                    IntArray(side * side).also { glyph.getPixels(it, 0, side, 0, 0, side, side) }
                val alpha = ByteArray(pixels.size) { Color.alpha(pixels[it]).toByte() }
                val grown = dilateAlpha(alpha, side, side, layout.outlineRadiusPx)
                alphaMask(grown, side)
            } else {
                null
            }
        val blurRadius = layout.shadowSigmaPx / 0.57735f
        val blur =
            Paint()
                .takeIf { blurRadius >= 0.5f }
                ?.apply { maskFilter = BlurMaskFilter(blurRadius, BlurMaskFilter.Blur.NORMAL) }
        val offset = IntArray(2)
        val shadow = (outline ?: glyph).extractAlpha(blur, offset)
        return StickerLayers(glyph, outline, shadow, offset[0], offset[1], layout)
    }

    private fun alphaMask(alpha: ByteArray, side: Int): Bitmap {
        val mask = Bitmap.createBitmap(side, side, Bitmap.Config.ALPHA_8)
        val rows = ByteArray(mask.rowBytes * side)
        for (y in 0 until side) System.arraycopy(alpha, y * side, rows, y * mask.rowBytes, side)
        mask.copyPixelsFromBuffer(ByteBuffer.wrap(rows))
        return mask
    }

    /** The first and last opaque column through the middle row, which an outline's edge bounds. */
    private fun MarkRenderer.drawnOutlineSpan(
        mark: StickerMark,
        mode: DrawMode = DrawMode.Exact,
    ): IntRange {
        val bitmap = canvasBitmap()
        draw(Canvas(bitmap), document(mark), Matrix(), mode = mode)
        val opaque = (0 until CANVAS).filter { Color.alpha(bitmap.getPixel(it, CANVAS / 2)) > 200 }
        return opaque.first()..opaque.last()
    }

    private fun canvasBitmap(): Bitmap =
        Bitmap.createBitmap(CANVAS, CANVAS, Bitmap.Config.ARGB_8888)

    private fun document(mark: StickerMark) =
        EditorDocument(
            ImageRef("file:///unused"),
            ImageTransform.full(Size(CANVAS.toFloat(), CANVAS.toFloat())),
            listOf(mark),
        )

    private fun Bitmap.at(index: Int): Int = getPixel(index % width, index / width)

    /**
     * The largest difference between [a] and [b] in any premultiplied channel, which is what shows:
     * [Bitmap.getPixel] unpremultiplies, so a one-level change in a nearly clear pixel would
     * otherwise read as a large colour change.
     */
    private fun channelDifference(a: Int, b: Int): Int =
        premultiplied(a).zip(premultiplied(b)).maxOf { (x, y) -> abs(x - y) }

    private fun premultiplied(color: Int): List<Int> {
        val alpha = Color.alpha(color)
        return listOf(alpha) +
            listOf(Color.red(color), Color.green(color), Color.blue(color)).map {
                (it * alpha + 127) / 255
            }
    }

    private fun StickerMark.scaledBy(factor: Float): StickerMark =
        copy(transform = transform.copy(scaleX = factor, scaleY = factor))

    private fun Rect.edges(): List<Int> = listOf(left, top, right, bottom)

    private fun MarkRenderer.drawnDiscWidth(mark: StickerMark, imageToCanvas: Matrix): Int =
        drawnDiscBounds(mark, imageToCanvas).width()

    /**
     * The bounds of the disc's opaque ink as drawn on a 300 px canvas, which leaves out its
     * translucent shadow. The disc has no outline.
     */
    private fun MarkRenderer.drawnDiscBounds(
        mark: StickerMark,
        imageToCanvas: Matrix,
        mode: DrawMode = DrawMode.Exact,
    ): Rect {
        val bitmap = canvasBitmap()
        draw(Canvas(bitmap), document(mark), imageToCanvas, mode = mode)
        val disc =
            (0 until 300 * 300).filter { Color.alpha(bitmap.getPixel(it % 300, it / 300)) > 200 }
        val xs = disc.map { it % 300 }
        val ys = disc.map { it / 300 }
        return Rect(xs.min(), ys.min(), xs.max() + 1, ys.max() + 1)
    }
}

private const val CANVAS = 300

/** A disc whose ink fills the sticker's content square, as [drawnDiscBounds] expects. */
private const val RED_CIRCLE = "🔴"
private const val YELLOW_CIRCLE = "🟡"
private const val BLUE_CIRCLE = "🔵"

/** More screen draws than two stickers need to settle. */
private const val DRAWS = 10

/**
 * Layers are resampled one by one and then composited, where the single bitmap was composited first
 * and resampled once, so antialiased edges differ by a level or two.
 */
private const val BAKED_TOLERANCE = 2

/**
 * Turned and stretched, each layer is filtered on its own before compositing, so edge pixels move
 * further (up to about 16 levels at a few hundred edge pixels); the mean over the canvas stays low.
 */
private const val TURNED_MEAN_TOLERANCE = 0.5

/** Holds tasks until [runAll], so background renders happen at a point the test chooses. */
private class QueuedExecutor : Executor {
    private val tasks = ArrayDeque<Runnable>()

    override fun execute(command: Runnable) {
        tasks.addLast(command)
    }

    fun isEmpty(): Boolean = tasks.isEmpty()

    fun runAll() {
        while (tasks.isNotEmpty()) tasks.removeFirst().run()
    }
}
