package com.dgmltn.markit.domain.geometry

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PrimitivesTest {
    private val rect = Rect(10f, 20f, 110f, 70f)

    @Test
    fun pointsAddSubtractScaleAndMeasure() {
        val a = Point(1f, 2f)
        val b = Point(4f, 6f)

        assertEquals(Point(5f, 8f), a + b)
        assertEquals(Point(3f, 4f), b - a)
        assertEquals(Point(2f, 4f), a * 2f)
        assertEquals(5f, a.distanceTo(b))
    }

    @Test
    fun aRectKnowsItsSizeAndCentre() {
        assertEquals(100f, rect.width)
        assertEquals(50f, rect.height)
        assertEquals(Point(60f, 45f), rect.center)
    }

    @Test
    fun aRectContainsItsEdgesButNotBeyond() {
        assertTrue(Point(10f, 20f) in rect)
        assertTrue(Point(110f, 70f) in rect)
        assertFalse(Point(9.9f, 45f) in rect)
        assertFalse(Point(60f, 70.1f) in rect)
    }

    @Test
    fun overlappingRectsIntersectInTheirSharedPart() {
        assertEquals(Rect(60f, 40f, 110f, 70f), rect.intersect(Rect(60f, 40f, 200f, 200f)))
    }

    @Test
    fun rectsThatOnlyTouchIntersectInALine() {
        assertEquals(Rect(110f, 20f, 110f, 70f), rect.intersect(Rect(110f, 0f, 150f, 100f)))
    }

    @Test
    fun separateRectsDoNotIntersect() {
        assertNull(rect.intersect(Rect(120f, 20f, 150f, 70f)))
        assertNull(rect.intersect(Rect(10f, 80f, 110f, 90f)))
    }
}
