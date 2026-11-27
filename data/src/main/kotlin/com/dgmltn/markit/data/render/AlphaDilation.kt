package com.dgmltn.markit.data.render

import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt
import kotlin.math.sqrt

private const val BYTE_MASK = 0xFF
private const val NO_SEED = -1
private const val OPAQUE: Byte = -1
private const val HALF_ALPHA = 0.5f

/** A seed reaches less than a pixel past its centre, so nothing beyond this is covered. */
private const val MAX_REACH_PAST_RADIUS = 2

/**
 * Grows an 8-bit alpha mask by [radius] pixels with round corners and an anti-aliased outer edge.
 * Its cost is linear in the mask's area whatever the radius.
 *
 * Pixels of at least half alpha are seeds. An exact Euclidean distance transform (Felzenszwalb and
 * Huttenlocher's lower envelope of parabolas, down the columns then along the rows) finds each
 * pixel's nearest seed, ties going to the more opaque seed so a mirrored mask grows into the
 * mirrored result. A seed of alpha `a`, whose fainter rim one pixel further out towards the pixel
 * being covered has alpha `n` (capped at half), is taken to put its edge `a - 0.5 + n` px past its
 * centre, as a pixel's coverage would. A pixel at distance `d` from it then gets coverage `radius +
 * a + n - d`, clamped to 0..1. The mask's half-alpha edge, however soft its rim, so moves out by
 * [radius] to within half a pixel, and a faint stray pixel grows nothing. No pixel ends up below
 * its source alpha.
 */
fun dilateAlpha(alpha: ByteArray, width: Int, height: Int, radius: Int): ByteArray {
    require(alpha.size == width * height) { "Mask is ${alpha.size} bytes, not $width x $height" }
    if (radius <= 0) return alpha.copyOf()
    return Dilation(alpha, width, height, radius).run()
}

private class Dilation(
    private val alpha: ByteArray,
    private val width: Int,
    private val height: Int,
    private val radius: Int,
) {
    private val result = alpha.copyOf()

    /**
     * For each pixel in a seed column within reach of a seed, the row of the closest seed in its
     * column, or [NO_SEED]. Made once the seed bounds are known.
     */
    private var nearestRow = NearestRows(IntRange.EMPTY, IntRange.EMPTY)

    /**
     * The lower envelope of one row's parabolas: apex columns, apex heights, and where each starts.
     */
    private val columns = IntArray(width)
    private val heights = IntArray(width)
    private val starts = DoubleArray(width + 1)

    /** Columns and rows that hold seeds, and those within reach of one; empty if none do. */
    private var seedColumns = IntRange.EMPTY
    private var coveredColumns = IntRange.EMPTY
    private var coveredRows = IntRange.EMPTY

    fun run(): ByteArray {
        findSeedBounds()
        if (seedColumns.isEmpty()) return result
        findNearestSeedRows()
        for (y in coveredRows) {
            if (buildEnvelope(y)) coverRow(y)
        }
        return result
    }

    /** Signed bytes from -128 to -1 are alpha 128 to 255. */
    private fun isSeed(index: Int): Boolean = alpha[index] < 0

    private fun findSeedBounds() {
        var left = width
        var right = -1
        var top = height
        var bottom = -1
        for (y in 0 until height) {
            val row = y * width
            for (x in 0 until width) {
                if (!isSeed(row + x)) continue
                if (x < left) left = x
                if (x > right) right = x
                if (y < top) top = y
                bottom = y
            }
        }
        if (right < 0) return
        val reach = radius + MAX_REACH_PAST_RADIUS
        seedColumns = left..right
        coveredColumns = max(0, left - reach)..min(width - 1, right + reach)
        coveredRows = max(0, top - reach)..min(height - 1, bottom + reach)
        nearestRow = NearestRows(seedColumns, coveredRows)
    }

    private fun findNearestSeedRows() {
        val above = IntArray(width) { NO_SEED }
        for (y in coveredRows) {
            val row = y * width
            for (x in seedColumns) {
                if (isSeed(row + x)) above[x] = y
                nearestRow[x, y] = above[x]
            }
        }
        val below = IntArray(width) { NO_SEED }
        for (y in coveredRows.reversed()) {
            val row = y * width
            for (x in seedColumns) {
                if (isSeed(row + x)) below[x] = y
                val up = nearestRow[x, y]
                val down = below[x]
                if (down != NO_SEED && (up == NO_SEED || isCloser(down - y, down, y - up, up, x))) {
                    nearestRow[x, y] = down
                }
            }
        }
    }

    /** Builds row [y]'s envelope of `(x - column)² + columnDistance²`; false if it has none. */
    private fun buildEnvelope(y: Int): Boolean {
        var count = 0
        for (q in seedColumns) {
            val seedRow = nearestRow[q, y]
            if (seedRow == NO_SEED) continue
            val apexHeight = (y - seedRow) * (y - seedRow)
            var start = Double.NEGATIVE_INFINITY
            while (count > 0) {
                start = intersection(columns[count - 1], heights[count - 1], q, apexHeight)
                if (start > starts[count - 1]) break
                count--
            }
            if (count == 0) start = Double.NEGATIVE_INFINITY
            columns[count] = q
            heights[count] = apexHeight
            starts[count] = start
            count++
        }
        starts[count] = Double.POSITIVE_INFINITY
        return count > 0
    }

    private fun coverRow(y: Int) {
        var k = 0
        for (x in coveredColumns) {
            while (starts[k + 1] < x) k++
            val index = y * width + x
            if (result[index] != OPAQUE) {
                val value = coverage(x, y, k)
                if (value > result[index].unsigned()) result[index] = value.toByte()
            }
        }
    }

    /**
     * Coverage at ([x], [y]), 0 to 255, from envelope parabola [k] or a tied, more opaque next one.
     */
    private fun coverage(x: Int, y: Int, k: Int): Int {
        val tied = starts[k + 1] == x.toDouble() && seedAlpha(y, k + 1) > seedAlpha(y, k)
        val nearest = if (tied) k + 1 else k
        val seedX = columns[nearest]
        val seedY = nearestRow[seedX, y]
        val dx = x - seedX
        val dy = y - seedY
        val distance = sqrt((dx * dx + dy * dy).toFloat())
        val withoutRim =
            radius + alpha[seedY * width + seedX].unsigned() / BYTE_MASK.toFloat() - distance
        val covered =
            when {
                withoutRim >= 1f -> 1f
                withoutRim <= -HALF_ALPHA -> 0f
                else -> {
                    val towards =
                        alpha.sample(width, height, seedX + dx / distance, seedY + dy / distance)
                    withoutRim + min(towards, HALF_ALPHA)
                }
            }
        return (covered.coerceIn(0f, 1f) * BYTE_MASK).roundToInt()
    }

    /**
     * Whether the seed [distance] away at row [seedRow] beats the one [otherDistance] away at
     * [otherRow] in column [x].
     */
    private fun isCloser(distance: Int, seedRow: Int, otherDistance: Int, otherRow: Int, x: Int) =
        distance < otherDistance ||
            distance == otherDistance &&
                alpha[seedRow * width + x].unsigned() > alpha[otherRow * width + x].unsigned()

    /** The alpha of the seed nearest row [y] in envelope parabola [k]'s column. */
    private fun seedAlpha(y: Int, k: Int): Int {
        val column = columns[k]
        return alpha[nearestRow[column, y] * width + column].unsigned()
    }

    private fun intersection(p: Int, pHeight: Int, q: Int, qHeight: Int): Double =
        ((qHeight + q.toLong() * q) - (pHeight + p.toLong() * p)).toDouble() / (2.0 * (q - p))
}

/** One row number per pixel of the [columns] x [rows] box, which is all a dilation needs. */
private class NearestRows(columns: IntRange, rows: IntRange) {
    private val left = columns.first
    private val top = rows.first
    private val width = columns.last - left + 1
    private val values = IntArray(width * (rows.last - top + 1))

    operator fun get(x: Int, y: Int): Int = values[(y - top) * width + x - left]

    operator fun set(x: Int, y: Int, row: Int) {
        values[(y - top) * width + x - left] = row
    }
}

/** The mask's alpha, 0 to 1, bilinearly sampled at ([x], [y]) and clear outside the mask. */
private fun ByteArray.sample(width: Int, height: Int, x: Float, y: Float): Float {
    val left = floor(x).toInt()
    val top = floor(y).toInt()
    val fx = x - left
    val fy = y - top
    val upper = at(width, height, left, top) * (1 - fx) + at(width, height, left + 1, top) * fx
    val lower =
        at(width, height, left, top + 1) * (1 - fx) + at(width, height, left + 1, top + 1) * fx
    return (upper * (1 - fy) + lower * fy) / BYTE_MASK
}

private fun ByteArray.at(width: Int, height: Int, x: Int, y: Int): Int =
    if (x in 0 until width && y in 0 until height) this[y * width + x].unsigned() else 0

private fun Byte.unsigned(): Int = toInt() and BYTE_MASK
