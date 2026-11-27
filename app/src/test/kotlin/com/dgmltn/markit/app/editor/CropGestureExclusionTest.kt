package com.dgmltn.markit.app.editor

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class CropGestureExclusionTest {
    @Test
    fun bandsAreCentredOnTheTopMiddleAndBottomOfTheFrame() {
        val bands = cropExclusionBands(300f, 900f, 100f, 1400f)

        assertEquals(listOf(250f..350f, 550f..650f, 850f..950f), bands)
    }

    @Test
    fun aFrameAtTheTopOfTheCanvasIsClamped() {
        val bands = cropExclusionBands(0f, 600f, 100f, 1400f)

        assertEquals(listOf(0f..50f, 250f..350f, 550f..650f), bands)
    }

    @Test
    fun aFrameAtTheBottomOfTheCanvasIsClamped() {
        val bands = cropExclusionBands(800f, 1400f, 100f, 1400f)

        assertEquals(listOf(750f..850f, 1050f..1150f, 1350f..1400f), bands)
    }

    @Test
    fun aShortFrameStillGivesThreeOverlappingBandsInsideTheCanvas() {
        val bands = cropExclusionBands(500f, 560f, 100f, 1400f)

        assertEquals(3, bands.size)
        assertEquals(listOf(450f..550f, 480f..580f, 510f..610f), bands)
        assertTrue(bands.all { it.start >= 0f && it.endInclusive <= 1400f })
    }

    @Test
    fun aFrameOutsideTheCanvasGivesEmptyBandsAtTheNearestEdge() {
        assertEquals(List(3) { 0f..0f }, cropExclusionBands(-600f, -200f, 100f, 1400f))
        assertEquals(List(3) { 1400f..1400f }, cropExclusionBands(1600f, 2000f, 100f, 1400f))
    }
}
