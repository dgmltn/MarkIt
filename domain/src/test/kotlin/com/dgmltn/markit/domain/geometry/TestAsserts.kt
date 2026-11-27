package com.dgmltn.markit.domain.geometry

import kotlin.test.assertEquals

internal fun assertPointEquals(
    expected: Point,
    actual: Point,
    tolerance: Float = 1e-3f,
    message: String = "",
) {
    assertEquals(expected.x, actual.x, tolerance, "$message x of $actual")
    assertEquals(expected.y, actual.y, tolerance, "$message y of $actual")
}
