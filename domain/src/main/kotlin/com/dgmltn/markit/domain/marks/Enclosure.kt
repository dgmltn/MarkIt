package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Rect
import kotlin.math.hypot

private const val RUN = 32

/** Whether a line through [points] goes round something, so has an inside and an outside. */
fun encloses(points: List<Point>): Boolean = closings(points).isNotEmpty() || crossesItself(points)

/**
 * The gaps a line through [points] is taken to close, as pairs of indices: from its end to its
 * start, or from either to where the line passes close by, as in a 6 or a spiral. A line that
 * encloses nothing otherwise has its ends joined.
 */
fun bridges(points: List<Point>): List<Pair<Int, Int>> =
    closings(points).ifEmpty {
        if (crossesItself(points)) emptyList() else listOf(0 to points.lastIndex)
    }

private fun closings(points: List<Point>): List<Pair<Int, Int>> {
    val last = points.lastIndex
    if (isRoughlyClosed(points)) return listOf(0 to last)
    val fromStart = tightestLoop(points)?.let { 0 to it }
    val fromEnd = tightestLoop(points.asReversed())?.let { last - it to last }
    return listOfNotNull(fromStart, fromEnd)
}

/** Where a line that begins at the first of [points] comes back closest to it for its size. */
private fun tightestLoop(points: List<Point>): Int? {
    val start = points.firstOrNull() ?: return null
    var box = Rect(start.x, start.y, start.x, start.y)
    var best: Int? = null
    var bestGap = CLOSED_GAP_FRACTION
    points.forEachIndexed { index, point ->
        box =
            Rect(
                minOf(box.left, point.x),
                minOf(box.top, point.y),
                maxOf(box.right, point.x),
                maxOf(box.bottom, point.y),
            )
        val diagonal = hypot(box.right - box.left, box.bottom - box.top)
        val gap = if (diagonal > 0f) start.distanceTo(point) / diagonal else 1f
        if (index + 1 >= MIN_CLOSED_POINTS && gap < bestGap) {
            best = index
            bestGap = gap
        }
    }
    return best
}

/** Compares runs of segments by their bounds first, as most are nowhere near each other. */
internal fun crossesItself(points: List<Point>): Boolean {
    val segments = points.size - 1
    val runs = (0 until segments step RUN).map { it until minOf(it + RUN, segments) }
    val bounds = runs.map { run -> points.subList(run.first, run.last + 2).bounds() }
    return runs.indices.any { a ->
        (a until runs.size).any { b ->
            bounds[a].touches(bounds[b]) && crossing(points, runs[a], runs[b])
        }
    }
}

private fun crossing(points: List<Point>, first: IntRange, second: IntRange): Boolean =
    first.any { i ->
        (maxOf(i + 2, second.first)..second.last).any { j ->
            crosses(points[i], points[i + 1], points[j], points[j + 1])
        }
    }

/** Whether segment [a]-[b] passes through segment [c]-[d], rather than only touching it. */
internal fun crosses(a: Point, b: Point, c: Point, d: Point): Boolean =
    side(a, b, c) * side(a, b, d) < 0 && side(c, d, a) * side(c, d, b) < 0

private fun side(a: Point, b: Point, p: Point): Double =
    (b.x - a.x).toDouble() * (p.y - a.y) - (b.y - a.y).toDouble() * (p.x - a.x)

private fun List<Point>.bounds() =
    Rect(minOf { it.x }, minOf { it.y }, maxOf { it.x }, maxOf { it.y })

private fun Rect.touches(other: Rect): Boolean =
    left <= other.right && other.left <= right && top <= other.bottom && other.top <= bottom
