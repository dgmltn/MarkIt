package com.dgmltn.markit.app.tray

import kotlin.math.roundToInt
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class ThicknessScaleTest {
    private val outline = ThicknessScale(1f..12f, noneStop = true)
    private val pen = ThicknessScale(1f..24f, noneStop = false)

    /** The outline track is 13 steps long: the stop, a two-step gap, then 1..12dp a step apart. */
    private fun outlineAt(steps: Float): Float? = outline.widthOf(outline.positionAt(steps / 13f))

    @Test
    fun theLeftEndIsTheNoneStopAndTheRightEndTheWidest() {
        assertNull(outlineAt(0f))
        assertEquals(12f, outlineAt(13f))
        assertEquals(12f, outline.widthOf(outline.positionAt(1.5f)))
        assertNull(outline.widthOf(outline.positionAt(-0.5f)))
    }

    @Test
    fun theNoneStopCapturesOneAndAHalfSteps() {
        assertNull(outlineAt(1.49f))
        assertEquals(1f, outlineAt(1.51f))
    }

    /** As [outlineAt], for a thumb that is at [from] before this move. */
    private fun outlineFrom(from: Float?, steps: Float): Float? =
        outline.widthOf(outline.positionAt(steps / 13f, from = outline.positionOf(from)))

    @Test
    fun onTheStopTheThumbLeavesOnlyAQuarterStepPastTheZone() {
        assertNull(outlineFrom(null, 1.51f))
        assertNull(outlineFrom(null, 1.74f))
        assertEquals(1f, outlineFrom(null, 1.76f))
    }

    @Test
    fun offTheStopTheThumbEntersAtTheZonesEdge() {
        assertEquals(1f, outlineFrom(1f, 1.51f))
        assertNull(outlineFrom(1f, 1.49f))
        assertNull(outlineFrom(5f, 1.49f))
    }

    @Test
    fun jitterOnTheZonesEdgeStaysOnOneSide() {
        val jitter = listOf(1.4f, 1.6f, 1.45f, 1.7f, 1.55f, 1.3f, 1.72f)
        var position = outline.positionOf(4f)
        val visited = mutableListOf<Int>()
        for (steps in jitter) {
            position = outline.positionAt(steps / 13f, from = position)
            visited += position
        }

        assertEquals(List(jitter.size) { 0 }, visited)
    }

    @Test
    fun withoutTheStopThereIsNoHysteresis() {
        for (from in 0 until pen.positionCount) {
            assertEquals(pen.positionAt(0.03f), pen.positionAt(0.03f, from = from))
        }
    }

    @Test
    fun widthsAfterTheStopEachCaptureOneStep() {
        assertEquals(1f, outlineAt(2.49f))
        assertEquals(2f, outlineAt(2.51f))
        assertEquals(2f, outlineAt(3.49f))
        assertEquals(12f, outlineAt(12.51f))
        assertEquals(11f, outlineAt(12.49f))
    }

    @Test
    fun positionsMapBackToTheirTrackFractions() {
        assertEquals(0f, outline.fractionOf(outline.positionOf(null)))
        assertEquals(2f / 13f, outline.fractionOf(outline.positionOf(1f)))
        assertEquals(1f, outline.fractionOf(outline.positionOf(12f)))
        assertEquals(13, outline.positionCount)
        for (position in 0 until outline.positionCount) {
            assertEquals(position, outline.positionAt(outline.fractionOf(position)))
        }
    }

    @Test
    fun withoutTheStopEveryFractionRoundsToTheNearestWholeWidth() {
        for (i in 0..1000) {
            val fraction = i / 1000f
            val value = 1f + fraction * 23f
            assertEquals(value.roundToInt().toFloat(), pen.widthOf(pen.positionAt(fraction)))
            assertEquals(value.roundToInt().toFloat(), pen.widthOf(pen.positionOf(value)))
        }
        assertEquals(1f, pen.widthOf(pen.positionOf(null)))
        assertEquals(24, pen.positionCount)
    }

    @Test
    fun withoutTheStopTheSliderKeepsItsWidthRangeAndSteps() {
        assertEquals(1f..24f, pen.sliderRange)
        assertEquals(22, pen.sliderSteps)
        assertEquals(8f, pen.sliderValueOf(pen.positionOf(8f)))
        assertEquals(pen.positionOf(8f), pen.positionAtSliderValue(8.4f))
    }

    @Test
    fun withTheStopTheSliderRunsOverTrackFractions() {
        assertEquals(0f..1f, outline.sliderRange)
        assertEquals(0, outline.sliderSteps)
        assertEquals(0f, outline.sliderValueOf(outline.positionOf(null)))
        assertNull(outline.widthOf(outline.positionAtSliderValue(1.4f / 13f)))
    }
}
