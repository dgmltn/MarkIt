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
    private fun arrow(end: Point, bend: Point? = null) =
        ArrowMark(
            id = MarkId("a"),
            start = Point(0f, 0f),
            end = end,
            bend = bend,
            head = ArrowHead.Filled,
            color = ArgbColor.White,
            width = 10f,
        )

    @Test
    fun straightArrowHeadSitsBehindTheTip() {
        val shape = arrowShape(arrow(Point(100f, 0f)))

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
        val shape = arrowShape(mark)
        val base = Point((shape.left.x + shape.right.x) / 2f, (shape.left.y + shape.right.y) / 2f)
        val direction = shape.tip - base
        val length = hypot(direction.x, direction.y)
        val expected = Point(50f, -50f) * (1f / hypot(50f, 50f))

        assertPointEquals(expected, direction * (1f / length))
        assertEquals(Point(50f, 50f), shape.control)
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
