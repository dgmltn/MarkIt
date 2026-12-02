package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import kotlin.math.hypot

private const val NEAR_WEIGHT = 0.75f
private const val FAR_WEIGHT = 0.25f
private const val SMOOTHING_ITERATIONS = 2
private const val MIN_SMOOTHABLE_POINTS = 3
internal const val MIN_CLOSED_POINTS = 8
internal const val CLOSED_GAP_FRACTION = 0.2f

/** Chaikin corner cutting; the first and last points stay where they are. */
fun smoothStroke(raw: List<Point>): List<Point> {
    var points = raw
    repeat(SMOOTHING_ITERATIONS) { points = chaikinPass(points) }
    return points
}

private fun chaikinPass(points: List<Point>): List<Point> {
    if (points.size < MIN_SMOOTHABLE_POINTS) return points
    val result = ArrayList<Point>(points.size * SMOOTHING_ITERATIONS)
    result += points.first()
    for (i in 0 until points.size - 1) {
        val a = points[i]
        val b = points[i + 1]
        result += a * NEAR_WEIGHT + b * FAR_WEIGHT
        result += a * FAR_WEIGHT + b * NEAR_WEIGHT
    }
    result += points.last()
    return result
}

fun isRoughlyClosed(points: List<Point>): Boolean {
    if (points.size < MIN_CLOSED_POINTS) return false
    val width = points.maxOf { it.x } - points.minOf { it.x }
    val height = points.maxOf { it.y } - points.minOf { it.y }
    val diagonal = hypot(width, height)
    return points.first().distanceTo(points.last()) < CLOSED_GAP_FRACTION * diagonal
}
