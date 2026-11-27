package com.dgmltn.markit.data.render

import android.graphics.Matrix
import com.dgmltn.markit.domain.geometry.Affine
import kotlin.math.abs
import kotlin.math.sqrt

private const val MATRIX_VALUES = 9

/** Values copied in and out of a matrix at once; one array per drawing thread. */
private val matrixValues = ThreadLocal.withInitial { FloatArray(MATRIX_VALUES) }

fun Affine.toMatrix(): Matrix = setOn(Matrix())

/** Sets [matrix] to this affine and returns it. */
fun Affine.setOn(matrix: Matrix): Matrix {
    val values = matrixValues.get()
    values[Matrix.MSCALE_X] = a
    values[Matrix.MSKEW_X] = c
    values[Matrix.MTRANS_X] = tx
    values[Matrix.MSKEW_Y] = b
    values[Matrix.MSCALE_Y] = d
    values[Matrix.MTRANS_Y] = ty
    values[Matrix.MPERSP_0] = 0f
    values[Matrix.MPERSP_1] = 0f
    values[Matrix.MPERSP_2] = 1f
    matrix.setValues(values)
    return matrix
}

/** Canvas pixels per image pixel, averaged over both axes. */
internal fun Matrix.pixelScale(): Float {
    val values = matrixValues.get().also { getValues(it) }
    val determinant =
        values[Matrix.MSCALE_X] * values[Matrix.MSCALE_Y] -
            values[Matrix.MSKEW_X] * values[Matrix.MSKEW_Y]
    return sqrt(abs(determinant))
}
