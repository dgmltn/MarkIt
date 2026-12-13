package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.assertPointEquals
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.MarkId
import kotlin.math.abs
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ArrowGeometryTest {
    private fun arrow(
        end: Point,
        bend: Point? = null,
        startHead: ArrowHead = ArrowHead.None,
    ) =
        ArrowMark(
            id = MarkId("a"),
            start = Point(0f, 0f),
            end = end,
            bend = bend,
            head = ArrowHead.Filled,
            color = ArgbColor.White,
            width = 10f,
            startHead = startHead,
        )

    @Test
    fun straightArrowHeadSitsBehindTheTip() {
        val shape = arrowShape(arrow(Point(100f, 0f))).end

        assertPointEquals(Point(100f, 0f), shape.tip)
        assertEquals(65f, shape.left.x, 1e-3f)
        assertEquals(65f, shape.right.x, 1e-3f)
        assertEquals(20f, abs(shape.left.y), 1e-3f)
        assertEquals(-shape.left.y, shape.right.y, 1e-3f)
        assertTrue(shape.shaftEnd.x in 65f..100f)
    }

    @Test
    fun bentArrowHeadFollowsTheTangentAtTheEnd() {
        val mark = arrow(Point(100f, 0f), bend = Point(50f, 50f))
        val shape = arrowShape(mark).end
        val base = Point((shape.left.x + shape.right.x) / 2f, (shape.left.y + shape.right.y) / 2f)
        val direction = shape.tip - base
        val length = hypot(direction.x, direction.y)
        val expected = Point(50f, -50f) * (1f / hypot(50f, 50f))

        assertPointEquals(expected, direction * (1f / length))
        assertEquals(Point(50f, 50f), arrowShape(mark).control)
    }

    @Test
    fun noStartHeadRunsTheShaftToTheStart() {
        val shape = arrowShape(arrow(Point(100f, 0f))).start

        assertPointEquals(Point(0f, 0f), shape.shaftEnd)
    }

    @Test
    fun aStartHeadPointsBackAlongTheShaft() {
        val shape = arrowShape(arrow(Point(100f, 0f), startHead = ArrowHead.Filled)).start

        assertPointEquals(Point(0f, 0f), shape.tip)
        assertEquals(35f, shape.left.x, 1e-3f)
        assertEquals(35f, shape.right.x, 1e-3f)
        assertTrue(shape.shaftEnd.x in 0f..35f)
    }

    @Test
    fun aReversedStartHeadSpreadsAtTheStartAndPointsAlongTheShaft() {
        val open = arrowShape(arrow(Point(100f, 0f), startHead = ArrowHead.OpenReversed)).start

        assertPointEquals(Point(35f, 0f), open.tip)
        assertPointEquals(Point(0f, 20f), Point(open.left.x, abs(open.left.y)))
        assertEquals(0f, open.right.x, 1e-3f)
        assertPointEquals(open.tip, open.shaftEnd)

        val filled = arrowShape(arrow(Point(100f, 0f), startHead = ArrowHead.FilledReversed)).start
        assertTrue(filled.shaftEnd.x in 0f..35f)
    }

    @Test
    fun aReversedEndHeadPointsBackTowardsTheStart() {
        val mark = arrow(Point(100f, 0f)).copy(head = ArrowHead.FilledReversed)
        val shape = arrowShape(mark).end

        assertPointEquals(Point(65f, 0f), shape.tip)
        assertEquals(100f, shape.left.x, 1e-3f)
        assertTrue(shape.shaftEnd.x in 65f..100f)
    }

    @Test
    fun bentArrowStartHeadFollowsTheTangentAtTheStart() {
        val mark = arrow(Point(100f, 0f), bend = Point(50f, 50f), startHead = ArrowHead.Open)
        val shape = arrowShape(mark).start
        val base = Point((shape.left.x + shape.right.x) / 2f, (shape.left.y + shape.right.y) / 2f)
        val direction = shape.tip - base
        val length = hypot(direction.x, direction.y)
        val expected = Point(-50f, -50f) * (1f / hypot(50f, 50f))

        assertPointEquals(expected, direction * (1f / length))
    }

    @Test
    fun midpointLiesOnTheCurve() {
        assertPointEquals(Point(50f, 25f), arrowMidpoint(arrow(Point(100f, 0f), Point(50f, 50f))))
    }

    @Test
    fun bendForMidpointInvertsTheMidpoint() {
        assertPointEquals(
            Point(50f, 50f),
            bendForMidpoint(Point(0f, 0f), Point(100f, 0f), Point(50f, 25f)),
        )
    }
}
