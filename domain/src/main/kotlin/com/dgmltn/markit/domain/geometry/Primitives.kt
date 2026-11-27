package com.dgmltn.markit.domain.geometry

import kotlin.math.hypot
import kotlinx.serialization.Serializable

@Serializable
data class Point(val x: Float, val y: Float) {
    operator fun plus(other: Point): Point = Point(x + other.x, y + other.y)

    operator fun minus(other: Point): Point = Point(x - other.x, y - other.y)

    operator fun times(factor: Float): Point = Point(x * factor, y * factor)

    fun distanceTo(other: Point): Float = hypot(x - other.x, y - other.y)
}

@Serializable data class Size(val width: Float, val height: Float)

@Serializable
data class Rect(val left: Float, val top: Float, val right: Float, val bottom: Float) {
    val width: Float
        get() = right - left

    val height: Float
        get() = bottom - top

    val center: Point
        get() = Point((left + right) / 2f, (top + bottom) / 2f)

    operator fun contains(point: Point): Boolean = point.x in left..right && point.y in top..bottom

    /** The overlap with [other], or null when the two do not overlap. */
    fun intersect(other: Rect): Rect? {
        val result =
            Rect(
                left = maxOf(left, other.left),
                top = maxOf(top, other.top),
                right = minOf(right, other.right),
                bottom = minOf(bottom, other.bottom),
            )
        return result.takeIf { it.left <= it.right && it.top <= it.bottom }
    }
}
