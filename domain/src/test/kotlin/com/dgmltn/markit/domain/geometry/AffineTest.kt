package com.dgmltn.markit.domain.geometry

import kotlin.test.Test

class AffineTest {
    @Test
    fun inverseUndoesRotateScaleTranslate() {
        val m = Affine.translate(40f, -15f) * Affine.rotate(33f) * Affine.scale(2f, 0.5f)
        val p = Point(12f, 7f)

        assertPointEquals(p, m.inverse().map(m.map(p)))
    }

    @Test
    fun rotateNinetyTurnsXAxisIntoYAxis() {
        assertPointEquals(Point(0f, 1f), Affine.rotate(90f).map(Point(1f, 0f)))
    }

    @Test
    fun timesAppliesTheRightOperandFirst() {
        val m = Affine.translate(10f, 0f) * Affine.scale(2f, 2f)

        assertPointEquals(Point(12f, 2f), m.map(Point(1f, 1f)))
    }

    @Test
    fun transform2DScalesThenRotatesThenTranslates() {
        val t = Transform2D(translation = Point(5f, 5f), scaleX = 2f, rotationDegrees = 90f)

        assertPointEquals(Point(5f, 7f), t.toAffine().map(Point(1f, 0f)))
    }
}
