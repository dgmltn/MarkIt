package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.reversed
import kotlin.math.hypot

private const val HEAD_LENGTH_FACTOR = 3.5f
private const val HEAD_HALF_SPREAD_FACTOR = 2f
private const val SHAFT_OVERLAP = 0.8f
private const val REVERSED_SHAFT_OVERLAP = 0.5f
private const val MIDPOINT_T = 0.5f
private const val CONTROL_WEIGHT = 2f
private const val CURVE_SEGMENTS = 24

/** One end of an arrow: its barbs around [tip], and where the shaft stops short of it. */
data class ArrowTip(
    val shaftEnd: Point,
    val tip: Point,
    val left: Point,
    val right: Point,
) {
    val barbs: List<Point>
        get() = listOf(left, tip, right)
}

data class ArrowShape(
    val start: ArrowTip,
    val end: ArrowTip,
    val control: Point?,
)

fun arrowShape(mark: ArrowMark): ArrowShape {
    val control = mark.bend
    return ArrowShape(
        start = arrowTip(mark.start, control ?: mark.end, mark.startHead, mark.width),
        end = arrowTip(mark.end, control ?: mark.start, mark.head, mark.width),
        control = control,
    )
}

/**
 * The head at [end], pointing away from [from], or back towards it when reversed. A reversed head
 * spreads its barbs at [end] and the shaft stops inside it, so nothing pokes out behind.
 */
private fun arrowTip(end: Point, from: Point, head: ArrowHead, width: Float): ArrowTip {
    val tangent = end - from
    val length = hypot(tangent.x, tangent.y)
    val direction = if (length == 0f) Point(1f, 0f) else tangent * (1f / length)
    val headLength = HEAD_LENGTH_FACTOR * width
    val spread = Point(direction.y, -direction.x) * (HEAD_HALF_SPREAD_FACTOR * width)
    val (tip, base) =
        if (head.reversed) end - direction * headLength to end
        else end to end - direction * headLength
    val shaftEnd =
        when (head) {
            ArrowHead.None,
            ArrowHead.OpenReversed -> tip
            ArrowHead.FilledReversed -> end - direction * (headLength * REVERSED_SHAFT_OVERLAP)
            ArrowHead.Filled,
            ArrowHead.Open -> end - direction * (headLength * SHAFT_OVERLAP)
        }
    return ArrowTip(shaftEnd = shaftEnd, tip = tip, left = base + spread, right = base - spread)
}

fun arrowMidpoint(mark: ArrowMark): Point = arrowPoint(mark, MIDPOINT_T)

/** The control point that puts the curve's t = 0.5 at [mid]. */
fun bendForMidpoint(start: Point, end: Point, mid: Point): Point =
    mid * 2f - (start + end) * MIDPOINT_T

/** Points along the arrow's centre line, from start to end. */
internal fun sampleArrow(mark: ArrowMark): List<Point> =
    List(CURVE_SEGMENTS + 1) { arrowPoint(mark, it / CURVE_SEGMENTS.toFloat()) }

private fun arrowPoint(mark: ArrowMark, t: Float): Point {
    val control = mark.bend ?: return mark.start * (1f - t) + mark.end * t
    val u = 1f - t
    return mark.start * (u * u) + control * (CONTROL_WEIGHT * u * t) + mark.end * (t * t)
}
