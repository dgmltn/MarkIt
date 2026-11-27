package com.dgmltn.markit.domain.geometry

import kotlin.math.cos
import kotlin.math.sin
import kotlinx.serialization.Serializable

/** Maps `(x, y)` to `(a*x + c*y + tx, b*x + d*y + ty)`. */
data class Affine(
    val a: Float,
    val b: Float,
    val c: Float,
    val d: Float,
    val tx: Float,
    val ty: Float,
) {
    fun map(p: Point): Point = Point(a * p.x + c * p.y + tx, b * p.x + d * p.y + ty)

    fun inverse(): Affine {
        val det = a * d - b * c
        val ia = d / det
        val ib = -b / det
        val ic = -c / det
        val id = a / det
        return Affine(ia, ib, ic, id, -(ia * tx + ic * ty), -(ib * tx + id * ty))
    }

    /** Applies [other] first, then this. */
    operator fun times(other: Affine): Affine =
        Affine(
            a = a * other.a + c * other.b,
            b = b * other.a + d * other.b,
            c = a * other.c + c * other.d,
            d = b * other.c + d * other.d,
            tx = a * other.tx + c * other.ty + tx,
            ty = b * other.tx + d * other.ty + ty,
        )

    companion object {
        val Identity = Affine(1f, 0f, 0f, 1f, 0f, 0f)

        fun translate(x: Float, y: Float) = Affine(1f, 0f, 0f, 1f, x, y)

        fun scale(sx: Float, sy: Float) = Affine(sx, 0f, 0f, sy, 0f, 0f)

        /**
         * Turns `(1, 0)` towards `(0, 1)` for positive angles, which is clockwise on a y-down
         * screen.
         */
        fun rotate(degrees: Float): Affine {
            val radians = Math.toRadians(degrees.toDouble())
            val cos = cos(radians).toFloat()
            val sin = sin(radians).toFloat()
            return Affine(cos, sin, -sin, cos, 0f, 0f)
        }
    }
}

@Serializable
data class Transform2D(
    val translation: Point,
    val scaleX: Float = 1f,
    val scaleY: Float = 1f,
    val rotationDegrees: Float = 0f,
) {
    /** Local to image space: scale, then rotate, then translate. */
    fun toAffine(): Affine =
        Affine.translate(translation.x, translation.y) *
            Affine.rotate(rotationDegrees) *
            Affine.scale(scaleX, scaleY)
}
