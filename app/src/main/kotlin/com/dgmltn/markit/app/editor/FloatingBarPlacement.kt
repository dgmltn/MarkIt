package com.dgmltn.markit.app.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Rect
import com.dgmltn.markit.domain.geometry.Size

/**
 * Where the top-left of a [bar] goes, in view px: [gap] above the [selection] and centred on it, or
 * [gap] below when it would not fit above, always fully inside [canvas] and never over [avoid].
 */
fun floatingBarOffset(selection: Rect, bar: Size, canvas: Rect, avoid: Rect, gap: Float): Point {
    val centred = selection.center.x - bar.width / 2f
    val above = selection.top - gap - bar.height
    val below = selection.bottom + gap
    val preferred = if (above >= canvas.top) listOf(above, below) else listOf(below, above)
    val xs = listOf(centred, avoid.left - gap - bar.width, avoid.right + gap)
    val ys = preferred + listOf(avoid.bottom + gap, avoid.top - gap - bar.height)
    val candidates = ys.flatMap { y -> xs.map { x -> clampedInside(Point(x, y), bar, canvas) } }
    return candidates.firstOrNull { !it.covers(bar, avoid) } ?: candidates.first()
}

private fun clampedInside(offset: Point, bar: Size, canvas: Rect): Point =
    Point(
        offset.x.coerceIn(canvas.left, maxOf(canvas.left, canvas.right - bar.width)),
        offset.y.coerceIn(canvas.top, maxOf(canvas.top, canvas.bottom - bar.height)),
    )

private fun Point.covers(bar: Size, other: Rect): Boolean =
    x < other.right && other.left < x + bar.width && y < other.bottom && other.top < y + bar.height
