package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class StrokeSmoothingTest {
    private val square = listOf(Point(0f, 0f), Point(10f, 0f), Point(10f, 10f), Point(0f, 10f))

    @Test
    fun smoothingIsDeterministic() {
        assertEquals(smoothStroke(square), smoothStroke(square))
    }

    @Test
    fun endpointsStayPinned() {
        val result = smoothStroke(square)

        assertEquals(square.first(), result.first())
        assertEquals(square.last(), result.last())
    }

    @Test
    fun squareGetsMorePointsInsideItsBoundingBox() {
        val result = smoothStroke(square)

        assertTrue(result.size > square.size)
        assertTrue(result.all { it.x in 0f..10f && it.y in 0f..10f })
    }

    @Test
    fun circleIsRoughlyClosed() {
        val circle =
            List(24) {
                val angle = 2.0 * PI * it / 24
                Point((50 * cos(angle)).toFloat(), (50 * sin(angle)).toFloat())
            }

        assertTrue(isRoughlyClosed(circle))
    }

    @Test
    fun straightLineIsNotClosed() {
        assertFalse(isRoughlyClosed(List(24) { Point(it * 5f, 0f) }))
    }

    @Test
    fun fewPointsAreNeverClosed() {
        assertFalse(isRoughlyClosed(List(7) { Point(0f, 0f) }))
    }
}
