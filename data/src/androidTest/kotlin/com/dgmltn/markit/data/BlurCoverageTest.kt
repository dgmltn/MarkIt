package com.dgmltn.markit.data

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.HardwareRenderer
import android.graphics.Matrix
import android.graphics.PixelFormat
import android.graphics.RenderNode
import android.hardware.HardwareBuffer
import android.media.ImageReader
import android.os.Build
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.marks.bridges
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.Cover
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.withCover
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlin.time.measureTime
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

private const val SIDE = 400

/** Lighter than an edge softened by anti-aliasing, so really uncovered. */
private const val BARE = 200

/** A filled blur stroke covers all that its line encloses, however the line crosses itself. */
@RunWith(AndroidJUnit4::class)
class BlurCoverageTest {
    private val renderer = MarkRenderer(StickerBitmapFactory())

    private fun arc(cx: Float, cy: Float, r: Float, from: Double, turns: Double): List<Point> =
        (0..60).map {
            val angle = 2 * PI * (from + turns * it / 60)
            Point(cx + r * cos(angle).toFloat(), cy + r * sin(angle).toFloat())
        }

    private val shapes =
        mapOf(
            "clockwise circle" to arc(0f, 0f, 120f, 0.0, 1.0),
            "anticlockwise circle" to arc(0f, 0f, 120f, 0.0, -1.0),
            "figure eight" to arc(-70f, 0f, 70f, 0.0, 1.0) + arc(70f, 0f, 70f, 0.5, -1.0),
            "figure eight, other way" to
                arc(-70f, 0f, 70f, 0.0, -1.0) + arc(70f, 0f, 70f, 0.5, 1.0),
            "twice round" to arc(0f, 0f, 120f, 0.0, 2.0),
            "loop within, same way" to arc(0f, 0f, 120f, 0.0, 1.0) + arc(50f, 0f, 70f, 0.0, 1.0),
            "loop within, other way" to arc(0f, 0f, 120f, 0.0, 1.0) + arc(50f, 0f, 70f, 0.0, -1.0),
            "overlapping, other way" to arc(-50f, 0f, 90f, 0.0, 1.0) + arc(50f, 0f, 90f, 0.0, -1.0),
            "bow tie" to
                listOf(Point(-120f, -90f), Point(120f, 90f), Point(120f, -90f), Point(-120f, 90f)),
            "spiral past its start" to
                (0..120).map {
                    val angle = 2 * PI * 1.4 * it / 120
                    val radius = 90 + it * 0.25f
                    Point(radius * cos(angle).toFloat(), radius * sin(angle).toFloat())
                },
            "six" to listOf(Point(90f, -150f), Point(20f, -110f)) + arc(0f, 30f, 80f, -0.25, -0.93),
            "lasso with a tail" to
                arc(0f, 0f, 100f, 0.0, 1.1) + listOf(Point(150f, 90f), Point(170f, 150f)),
            "star" to (0..5).map { arc(0f, 0f, 130f, it * 0.4, 0.0).first() },
            "hook at the join" to
                arc(0f, 0f, 120f, 0.0, 1.0) + listOf(Point(60f, -30f), Point(110f, 60f)),
            "scribble" to (0..24).map { Point(if (it % 2 == 0) -130f else 130f, -120f + it * 10f) },
        )

    /** The line as a person sees it, its gaps closed as the fill closes them. */
    private fun lineOf(
        points: List<Point>,
        width: Float,
        transform: Transform2D = Transform2D(Point(SIDE / 2f, SIDE / 2f)),
    ): IntArray {
        val closing = bridges(points).map { (a, b) -> listOf(points[a], points[b]) }
        val lines = listOf(points) + closing
        return software(
            *lines
                .map { stroke(it, width, fill = false).copy(transform = transform) }
                .toTypedArray(),
        )
    }

    private fun stroke(points: List<Point>, width: Float, fill: Boolean) =
        StrokeMark(
            id = MarkId("blur"),
            points = points,
            color = ArgbColor(Color.RED),
            width = width,
            fill = fill,
            transform = Transform2D(Point(SIDE / 2f, SIDE / 2f)),
            blur = true,
        )

    private fun draw(canvas: Canvas, vararg marks: Mark) {
        val transform = ImageTransform.full(Size(SIDE.toFloat(), SIDE.toFloat()))
        canvas.drawColor(Color.WHITE)
        renderer.draw(
            canvas,
            EditorDocument(ImageRef("file:///unused"), transform, marks.toList()),
            Matrix(),
            imageSize = Size(SIDE.toFloat(), SIDE.toFloat()),
        )
    }

    private fun software(vararg marks: Mark): IntArray =
        Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
            .also { draw(Canvas(it), *marks) }
            .pixels()

    /** Draws as the screen does, on the GPU. */
    private fun hardware(vararg marks: Mark): IntArray {
        val usage = HardwareBuffer.USAGE_GPU_SAMPLED_IMAGE or HardwareBuffer.USAGE_GPU_COLOR_OUTPUT
        val reader = ImageReader.newInstance(SIDE, SIDE, PixelFormat.RGBA_8888, 1, usage)
        val node = RenderNode("blur").apply { setPosition(0, 0, SIDE, SIDE) }
        draw(node.beginRecording(), *marks)
        node.endRecording()
        val gpu = HardwareRenderer()
        try {
            gpu.setSurface(reader.surface)
            gpu.setContentRoot(node)
            gpu.createRenderRequest().setWaitForPresent(true).syncAndDraw()
            return reader.acquireNextImage().use { image ->
                image.hardwareBuffer!!.use { buffer ->
                    Bitmap.wrapHardwareBuffer(buffer, null)!!.copy(Bitmap.Config.ARGB_8888, false)
                        .pixels()
                }
            }
        } finally {
            gpu.destroy()
            reader.close()
        }
    }

    private fun Bitmap.pixels() =
        IntArray(SIDE * SIDE).also { getPixels(it, 0, SIDE, 0, 0, SIDE, SIDE) }

    private fun covered(pixel: Int) = Color.red(pixel) <= 130

    /** Every pixel reached from the corner without crossing [line]. */
    private fun outsideOf(line: IntArray): BooleanArray {
        val outside = BooleanArray(line.size)
        val queue = ArrayDeque(listOf(0))
        outside[0] = true
        while (queue.isNotEmpty()) {
            val at = queue.removeFirst()
            val x = at % SIDE
            val next =
                listOf(at - SIDE, at + SIDE) +
                    listOfNotNull((at - 1).takeIf { x > 0 }, (at + 1).takeIf { x < SIDE - 1 })
            for (n in next) {
                if (n in line.indices && !outside[n] && line[n] == Color.WHITE) {
                    outside[n] = true
                    queue += n
                }
            }
        }
        return outside
    }

    /** Every pixel of [line], or that cannot be reached from the corner without crossing it. */
    private fun enclosedBy(line: IntArray): BooleanArray {
        val outside = outsideOf(line)
        return BooleanArray(line.size) {
            !outside[it] && line[it] == Color.WHITE || covered(line[it])
        }
    }

    private fun assertNoHoles(render: (StrokeMark) -> IntArray) {
        val holes = mutableListOf<String>()
        for (width in listOf(4f, 24f, 60f)) {
            for ((name, points) in shapes) {
                // The line as a person sees it, closed as the fill closes it.
                val line = lineOf(points, width)
                val enclosed = enclosedBy(line)
                val filled = render(stroke(points, width, fill = true))
                val bare = enclosed.indices.count { enclosed[it] && Color.red(filled[it]) > BARE }
                if (bare > 0) holes += "$name at $width: $bare px"
            }
        }
        assertEquals(emptyList(), holes, holes.joinToString("\n"))
    }

    @Test
    fun theSavedFileHasNoHoles() {
        assertNoHoles { software(it) }
    }

    @Test
    fun theScreenHasNoHoles() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        assertNoHoles { hardware(it) }
    }

    @Test
    fun aMovedStretchedTurnedAndFlippedStrokeHasNoHoles() {
        val transform = Transform2D(Point(210f, 190f), 0.7f, -0.5f, 35f)
        val points = shapes.getValue("loop within, other way")
        val line = lineOf(points, 20f, transform)
        val filled = software(stroke(points, 20f, fill = true).copy(transform = transform))

        val enclosed = enclosedBy(line)
        assertEquals(0, enclosed.indices.count { enclosed[it] && Color.red(filled[it]) > BARE })
    }

    private fun assertInvertCoversAllOutside(render: (StrokeMark) -> IntArray) {
        val wrong = mutableListOf<String>()
        for (width in listOf(4f, 24f)) {
            for ((name, points) in shapes) {
                val line = lineOf(points, width)
                val enclosed = enclosedBy(line)
                val inverted = stroke(points, width, fill = false).withCover(Cover.Outside)
                val drawn = render(inverted)
                val outside = outsideOf(line)
                val bare = drawn.indices.count { outside[it] && Color.red(drawn[it]) > BARE }
                if (bare > 0) wrong += "$name at $width: $bare bare outside"
                val lost =
                    drawn.indices.count {
                        val kept = enclosed[it] && line[it] == Color.WHITE || covered(line[it])
                        kept && Color.red(drawn[it]) < 150
                    }
                if (lost > 0) wrong += "$name at $width: $lost covered inside or under the line"
            }
        }
        assertEquals(emptyList(), wrong, wrong.joinToString("\n"))
    }

    @Test
    fun invertedTheSavedFileIsCoveredOutsideAndClearInside() {
        assertInvertCoversAllOutside { software(it) }
    }

    @Test
    fun invertedTheScreenIsCoveredOutsideAndClearInside() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        assertInvertCoversAllOutside { hardware(it) }
    }

    private fun circleAt(x: Float, y: Float, id: String) =
        stroke(arc(0f, 0f, 60f, 0.0, 1.0), 10f, fill = false)
            .withCover(Cover.Outside)
            .copy(id = MarkId(id), transform = Transform2D(Point(x, y)))

    private fun IntArray.at(x: Int, y: Int) = this[y * SIDE + x]

    @Test
    fun twoInvertedLoopsKeepBothInsidesWhateverTheirInks() {
        val blur = circleAt(110f, 200f, "a")
        val others =
            listOf(
                circleAt(290f, 200f, "b"),
                circleAt(290f, 200f, "b").copy(blur = false, color = ArgbColor(Color.BLACK)),
                circleAt(290f, 200f, "b").copy(blur = false, color = ArgbColor(0x66000000)),
            )
        for (other in others) {
            for (marks in listOf(listOf(blur, other), listOf(other, blur))) {
                for (drawn in
                    listOf(software(*marks.toTypedArray()), hardware(*marks.toTypedArray()))) {
                    assertEquals(Color.WHITE, drawn.at(110, 200), "$other")
                    assertEquals(Color.WHITE, drawn.at(290, 200), "$other")
                    assertTrue(covered(drawn.at(200, 50)) && covered(drawn.at(200, 200)), "$other")
                }
            }
        }
    }

    @Test
    fun twoInvertedHighlightsAreOneEvenTint() {
        val tint = ArgbColor(0x66000000)
        val a = circleAt(110f, 200f, "a").copy(blur = false, color = tint)
        val b = circleAt(290f, 200f, "b").copy(blur = false, color = tint)

        val drawn = software(a, b)

        assertEquals(drawn.at(200, 50), drawn.at(200, 200))
        assertEquals(Color.WHITE, drawn.at(110, 138), "under the line")
        assertEquals(153f, Color.red(drawn.at(200, 50)).toFloat(), 2f)
        assertEquals(Color.WHITE, drawn.at(110, 200))
    }

    @Test
    fun anInvertedLoopCoversNoOtherMarkWhicheverWasDrawnFirst() {
        val inverted = circleAt(200f, 200f, "a").copy(blur = false, color = ArgbColor(Color.BLACK))
        val green =
            stroke(listOf(Point(-20f, 0f), Point(20f, 0f)), 10f, fill = false)
                .copy(
                    id = MarkId("g"),
                    blur = false,
                    color = ArgbColor(Color.GREEN),
                    transform = Transform2D(Point(60f, 60f)),
                )

        assertEquals(Color.GREEN, software(green, inverted).at(60, 60))
        assertEquals(Color.GREEN, software(inverted, green).at(60, 60))
    }

    /** A thick line keeps all it covers, so the hole is as wide as the line's outer edge. */
    @Test
    fun theHoleReachesTheLinesOuterEdge() {
        val thick =
            circleAt(200f, 200f, "a")
                .copy(width = 40f, blur = false, color = ArgbColor(Color.BLACK))
        for (drawn in listOf(software(thick), hardware(thick))) {
            assertEquals(Color.WHITE, drawn.at(200, 200), "middle")
            assertEquals(Color.WHITE, drawn.at(200 + 45, 200), "inner half of the line")
            assertEquals(Color.WHITE, drawn.at(200 + 75, 200), "outer half of the line")
            assertEquals(Color.BLACK, drawn.at(200 + 85, 200), "past its outer edge")
        }
    }

    @Test
    fun theCoverStopsAtThePhotosEdge() {
        val bitmap = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val half = Size(SIDE / 2f, SIDE.toFloat())
        renderer.draw(
            Canvas(bitmap),
            EditorDocument(
                ImageRef("file:///unused"),
                ImageTransform.full(half),
                listOf(circleAt(100f, 200f, "a")),
            ),
            Matrix(),
            imageSize = half,
        )

        assertEquals(0xFF808080.toInt(), bitmap.getPixel(150, 20))
        assertEquals(Color.TRANSPARENT, bitmap.getPixel(260, 20))
    }

    /** Solid and Highlight too fill a pocket where the line doubles back. */
    @Test
    fun aPaintFillLeavesNoPocket() {
        val points = shapes.getValue("loop within, other way")
        for (argb in listOf(Color.BLACK, 0x66000000)) {
            val mark = stroke(points, 10f, fill = true).copy(blur = false, color = ArgbColor(argb))
            val drawn = software(mark)
            assertEquals(153f, Color.red(drawn.at(250, 200)).toFloat(), 2f, "pocket")
            assertEquals(drawn.at(250, 200), drawn.at(130, 200), "one tint")
        }
    }

    @Test
    fun theFillStopsAtTheLine() {
        for ((name, points) in shapes) {
            val line = lineOf(points, 24f)
            val filled = software(stroke(points, 24f, fill = true))
            val enclosed = enclosedBy(line)
            val spilled =
                filled.indices.count {
                    line[it] == Color.WHITE && !enclosed[it] && covered(filled[it])
                }
            assertEquals(0, spilled, name)
        }
    }

    /** A long dense scribble, the costliest silhouette, must not stall the frame it first shows. */
    @Test
    fun aLongScribbleIsWorkedOutQuicklyAndOnlyOnce() {
        val points =
            (0..1500).map {
                val t = it / 1500f * 60 * PI.toFloat()
                Point(130f * sin(t) + 20f * cos(t * 7.3f), it / 6f - 125f + 30f * sin(t * 3.1f))
            }
        val mark = stroke(points, 24f, fill = true)
        val bitmap = Bitmap.createBitmap(SIDE, SIDE, Bitmap.Config.ARGB_8888)
        val first = measureTime { draw(Canvas(bitmap), mark) }
        val again = measureTime { draw(Canvas(bitmap), mark) }
        assertTrue(first < 1.seconds, "first $first, again $again")
    }

    /** The line alone, as it is while a finger is still drawing it. */
    @Test
    fun theLineAloneIsTheSameOnTheScreenAsInTheSavedFile() {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val holes = mutableListOf<String>()
        for (width in listOf(4f, 24f, 60f)) {
            for ((name, points) in shapes) {
                val mark = stroke(points, width, fill = false)
                val saved = software(mark)
                val screen = hardware(mark)
                val bare =
                    saved.indices.count {
                        Color.red(saved[it]) <= 130 && Color.red(screen[it]) > 220
                    }
                if (bare > 0) holes += "$name at $width: $bare px"
            }
        }
        assertEquals(emptyList(), holes, holes.joinToString("\n"))
    }
}
