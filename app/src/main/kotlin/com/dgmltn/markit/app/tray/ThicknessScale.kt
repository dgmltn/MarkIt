package com.dgmltn.markit.app.tray

import kotlin.math.roundToInt

/** How far the no-thickness stop sits before the thinnest width, in steps. */
private const val NONE_GAP = 2f

/** The track the no-thickness stop captures from its left end, in steps. */
private const val NONE_ZONE = 1.5f

/** How much further than [NONE_ZONE] a thumb on the stop must go to leave it, in steps. */
private const val NONE_HYSTERESIS = 0.25f

/**
 * The positions of a [ThicknessSlider]: the whole widths in [range], led by a no-thickness stop at
 * position 0 when [noneStop]. The stop sits [NONE_GAP] steps before the thinnest width and captures
 * the first [NONE_ZONE] steps of the track, so it is harder to land beside or slip out of; a thumb
 * already on it leaves only [NONE_HYSTERESIS] steps beyond that, so jitter on the edge stays put.
 */
internal class ThicknessScale(
    private val range: ClosedFloatingPointRange<Float>,
    val noneStop: Boolean,
) {
    private val widthCount = (range.endInclusive - range.start).roundToInt() + 1
    private val lead = if (noneStop) 1 else 0
    private val gap = if (noneStop) NONE_GAP else 0f
    private val trackSteps = widthCount - 1 + gap

    val positionCount = widthCount + lead

    /**
     * The Material slider's value range and steps: whole widths without the stop, as the slider
     * snaps them itself, else unsnapped track fractions that [positionAt] maps.
     */
    val sliderRange: ClosedFloatingPointRange<Float> = if (noneStop) 0f..1f else range
    val sliderSteps = if (noneStop) 0 else positionCount - 2

    fun sliderValueOf(position: Int): Float =
        if (noneStop) fractionOf(position) else range.start + position

    fun positionAtSliderValue(value: Float, from: Int? = null): Int =
        if (noneStop) positionAt(value, from) else positionOf(value)

    /** The position under [fraction] of the track, for a thumb that was at position [from]. */
    fun positionAt(fraction: Float, from: Int? = null): Int {
        val clamped = fraction.coerceIn(0f, 1f)
        if (!noneStop) return positionOf(range.start + clamped * (range.endInclusive - range.start))
        val steps = clamped * trackSteps
        val zone = if (from == 0) NONE_ZONE + NONE_HYSTERESIS else NONE_ZONE
        return if (steps < zone) 0 else positionOf(range.start + steps - gap)
    }

    /** Where [position] sits on the track, as a fraction of it. */
    fun fractionOf(position: Int): Float =
        if (position < lead) 0f else (position - lead + gap) / trackSteps

    /** The width at [position], or null at the no-thickness stop. */
    fun widthOf(position: Int): Float? =
        if (position < lead) null else range.start + position - lead

    /** The position nearest [widthDp], or the no-thickness stop (else the thinnest) for null. */
    fun positionOf(widthDp: Float?): Int {
        if (widthDp == null) return 0
        return lead + (widthDp - range.start).roundToInt().coerceIn(0, widthCount - 1)
    }
}
