package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Rect
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.TextStyleKind
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class HitTestingTest {
    private val line = listOf(Point(-50f, 0f), Point(50f, 0f))

    @Test
    fun rotatedAndScaledStrokeIsHitOnItsLine() {
        val mark = stroke("a", line, Transform2D(Point(100f, 100f), 2f, 2f, 45f))
        // local (50, 0) -> scaled (100, 0) -> rotated 45 degrees -> (70.7, 70.7) from the centre
        val onLine = Point(100f + 70.71f, 100f + 70.71f)

        assertEquals(mark.id, hitMark(listOf(mark), onLine, 4f, FixedMeasurer))
    }

    @Test
    fun farPointMissesTheStroke() {
        val mark = stroke("a", line)
        val far = Point(0f, mark.width / 2f + 4f * 3f)

        assertNull(hitMark(listOf(mark), far, 4f, FixedMeasurer))
    }

    @Test
    fun laterOverlappingMarkWins() {
        val first = stroke("a", line)
        val second = stroke("b", line)

        assertEquals(second.id, hitMark(listOf(first, second), Point(0f, 0f), 2f, FixedMeasurer))
    }

    @Test
    fun insideAnUnfilledCircleMissesButFilledHits() {
        val circle =
            List(24) {
                val angle = 2.0 * PI * it / 24
                Point((50 * cos(angle)).toFloat(), (50 * sin(angle)).toFloat())
            } + Point(50f, 0f)
        val open = stroke("open", circle, width = 4f)
        val filled = stroke("filled", circle, fill = true, width = 4f)
        val centre = Point(0f, 0f)

        assertNull(hitMark(listOf(open), centre, 2f, FixedMeasurer))
        assertEquals(filled.id, hitMark(listOf(filled), centre, 2f, FixedMeasurer))
    }

    @Test
    fun stickerIsHitByItsRotatedBox() {
        val mark = sticker(transform = Transform2D(Point(0f, 0f), rotationDegrees = 90f))

        assertEquals(mark.id, hitMark(listOf(mark), Point(-45f, 45f), 0f, FixedMeasurer))
        assertNull(hitMark(listOf(mark), Point(60f, 0f), 0f, FixedMeasurer))
    }

    private val arrow =
        ArrowMark(
            MarkId("arrow"),
            Point(0f, 0f),
            Point(200f, 0f),
            null,
            ArrowHead.Filled,
            ArgbColor.White,
            10f,
        )

    private val text =
        TextMark(
            MarkId("text"),
            "Hello",
            TextStyleKind.Plain,
            ArgbColor.White,
            fontSize = 20f,
            transform = Transform2D(Point(100f, 100f), rotationDegrees = 90f),
        )

    @Test
    fun anArrowIsHitOnItsShaftAndHeadButNotBesideThem() {
        assertEquals(arrow.id, hitMark(listOf(arrow), Point(80f, 6f), 2f, FixedMeasurer))
        assertEquals(arrow.id, hitMark(listOf(arrow), Point(195f, 0f), 0f, FixedMeasurer))
        assertNull(hitMark(listOf(arrow), Point(80f, 20f), 2f, FixedMeasurer))
        assertNull(hitMark(listOf(arrow), Point(-20f, 0f), 2f, FixedMeasurer))
    }

    @Test
    fun aStartHeadIsHitOnlyWhenTheArrowHasOne() {
        val barb = Point(30f, 15f)

        assertNull(hitMark(listOf(arrow), barb, 0f, FixedMeasurer))
        val twoHeaded = arrow.copy(startHead = ArrowHead.Filled)
        assertEquals(arrow.id, hitMark(listOf(twoHeaded), barb, 0f, FixedMeasurer))
    }

    @Test
    fun aBentArrowIsHitAlongItsCurve() {
        val bent = arrow.copy(bend = bendForMidpoint(arrow.start, arrow.end, Point(100f, 80f)))

        assertEquals(bent.id, hitMark(listOf(bent), Point(100f, 80f), 2f, FixedMeasurer))
        assertNull(hitMark(listOf(bent), Point(100f, 0f), 2f, FixedMeasurer))
    }

    @Test
    fun aTurnedTextMarkIsHitByItsTurnedBox() {
        // 5 letters at 0.6 of 20 px: 60 x 20, turned upright about (100, 100).
        assertEquals(text.id, hitMark(listOf(text), Point(105f, 125f), 0f, FixedMeasurer))
        assertNull(hitMark(listOf(text), Point(125f, 105f), 0f, FixedMeasurer))
    }

    @Test
    fun localBoundsPadAStrokeByHalfItsWidthAndCentreBoxesOnTheOrigin() {
        val mark = stroke("s", listOf(Point(-20f, -5f), Point(30f, 15f)), width = 10f)

        assertEquals(Rect(-25f, -10f, 35f, 20f), mark.localBounds(FixedMeasurer))
        val textSize = FixedMeasurer.measure(text.text, text.style, text.fontSize)
        assertEquals(
            Rect(-textSize.width / 2f, -10f, textSize.width / 2f, 10f),
            text.localBounds(FixedMeasurer),
        )
        assertEquals(Rect(-50f, -50f, 50f, 50f), sticker().localBounds(FixedMeasurer))
    }

    @Test
    fun anArrowsBoundsTakeInItsHead() {
        val bounds = arrow.localBounds(FixedMeasurer)

        assertEquals(0f, bounds.left)
        assertEquals(200f, bounds.right)
        assertTrue(bounds.top < -arrow.width / 2f && bounds.bottom > arrow.width / 2f)
    }
}
