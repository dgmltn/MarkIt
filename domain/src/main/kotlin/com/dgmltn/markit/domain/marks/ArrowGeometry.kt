package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import kotlin.math.hypot

private const val HEAD_LENGTH_FACTOR = 3.5f
private const val HEAD_HALF_SPREAD_FACTOR = 2f
private const val SHAFT_OVERLAP = 0.8f
private const val MIDPOINT_T = 0.5f
private const val CONTROL_WEIGHT = 2f
private const val CURVE_SEGMENTS = 24

data class ArrowShape(
    val shaftEnd: Point,
    val tip: Point,
    val left: Point,
    val right: Point,
    val control: Point?,
)

fun arrowShape(mark: ArrowMark): ArrowShape {
    val tip = mark.end
    val tangent = tip - (mark.bend ?: mark.start)
    val length = hypot(tangent.x, tangent.y)
    val direction = if (length == 0f) Point(1f, 0f) else tangent * (1f / length)
    val base = tip - direction * (HEAD_LENGTH_FACTOR * mark.width)
    val spread = Point(direction.y, -direction.x) * (HEAD_HALF_SPREAD_FACTOR * mark.width)
    val shaftEnd =
        if (mark.head == ArrowHead.None) tip
        else tip - direction * (HEAD_LENGTH_FACTOR * mark.width * SHAFT_OVERLAP)
    return ArrowShape(
        shaftEnd = shaftEnd,
        tip = tip,
        left = base + spread,
        right = base - spread,
        control = mark.bend,
    )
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
