package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class EnclosureTest {
    private fun circle(turns: Double) =
        (0..100).map {
            val angle = 2 * PI * turns * it / 100
            Point(100f * cos(angle).toFloat(), 100f * sin(angle).toFloat())
        }

    private val cross = listOf(Point(0f, 0f), Point(10f, 10f), Point(10f, 0f), Point(0f, 10f))

    @Test
    fun aCrossingLineEnclosesAndAPlainOneDoesNot() {
        assertTrue(crossesItself(cross))
        assertTrue(encloses(cross))
        assertFalse(crossesItself(circle(0.6)))
        assertFalse(encloses(circle(0.6)))
        assertFalse(encloses(listOf(Point(0f, 0f), Point(5f, 5f), Point(5f, 5f), Point(9f, 2f))))
    }

    @Test
    fun aRoughlyClosedLoopEnclosesWithoutCrossing() {
        assertFalse(crossesItself(circle(0.97)))
        assertTrue(encloses(circle(0.97)))
    }

    @Test
    fun aClosedLoopHasItsEndsJoined() {
        assertEquals(listOf(0 to 100), bridges(circle(0.97)))
    }

    @Test
    fun aSpiralThatPassesItsStartIsBridgedThereFromStartAndEnd() {
        val spiral =
            (0..200).map {
                val angle = 2 * PI * 1.4 * it / 200
                val radius = 100 + it * 0.1f
                Point(radius * cos(angle).toFloat(), radius * sin(angle).toFloat())
            }
        assertFalse(isRoughlyClosed(spiral))
        assertFalse(crossesItself(spiral))
        assertTrue(encloses(spiral))
        val (start, end) = bridges(spiral)
        assertEquals(0, start.first)
        assertTrue(start.second in 130..155, "$start")
        assertEquals(200, end.second)
        assertTrue(end.first in 45..70, "$end")
    }

    @Test
    fun aLineThatEnclosesNothingHasItsEndsJoinedIfItIsFilled() {
        val square = listOf(Point(0f, 0f), Point(9f, 0f), Point(9f, 9f), Point(0f, 9f))
        assertEquals(listOf(0 to 3), bridges(square))
    }

    @Test
    fun aLineWithNoPointsOrOneEnclosesNothing() {
        assertFalse(encloses(emptyList()))
        assertFalse(encloses(listOf(Point(1f, 1f))))
    }

    @Test
    fun aLongScribbleIsJudgedQuickly() {
        val long = List(6000) { Point(it * 0.5f, 50f * sin(it * 0.05f)) }
        repeat(5) { encloses(long) }
        val time = kotlin.time.measureTime { assertFalse(encloses(long)) }
        assertTrue(time.inWholeMilliseconds < 50, "$time")
    }

    /** Against checking every pair of segments. */
    @Test
    fun everyCrossingIsFoundWhereverItIs() {
        val random = Random(7)
        repeat(300) {
            var at = Point(0f, 0f)
            val line =
                List(90) {
                    at += Point(random.nextFloat() * 10 - 3, random.nextFloat() * 10 - 5)
                    at
                }
            val naive =
                (0 until line.size - 1).any { i ->
                    (i + 2 until line.size - 1).any { j ->
                        crosses(line[i], line[i + 1], line[j], line[j + 1])
                    }
                }
            assertEquals(naive, crossesItself(line))
        }
    }
}
