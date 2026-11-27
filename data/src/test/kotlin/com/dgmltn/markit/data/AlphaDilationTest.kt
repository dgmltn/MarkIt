package com.dgmltn.markit.data

import com.dgmltn.markit.data.render.dilateAlpha
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class AlphaDilationTest {
    private val edge = 15
    private val cx = 7
    private val cy = 7

    private fun dilatedDot(radius: Int, value: Byte = OPAQUE): ByteArray {
        val alpha = ByteArray(edge * edge)
        alpha[cy * edge + cx] = value
        return dilateAlpha(alpha, edge, edge, radius)
    }

    private fun ByteArray.at(x: Int, y: Int): Int = this[y * edge + x].toInt() and 0xFF

    @Test
    fun aSinglePixelGrowsIntoADisc() {
        val out = dilatedDot(3)
        assertEquals(255, out.at(cx + 3, cy))
        assertEquals(255, out.at(cx, cy - 3))
        assertEquals(255, out.at(cx + 2, cy + 2))
        assertEquals(0, out.at(cx + 3, cy + 3))
        assertEquals(0, out.at(cx + 4, cy))
    }

    @Test
    fun theDiscIsOpaqueWithinTheRadiusAndClearAPixelBeyondIt() {
        val radius = 5
        val out = dilatedDot(radius)
        for (dy in -cy until edge - cy) {
            for (dx in -cx until edge - cx) {
                val distance = sqrt((dx * dx + dy * dy).toDouble())
                val value = out.at(cx + dx, cy + dy)
                when {
                    distance <= radius -> assertEquals(255, value, "($dx, $dy) inside")
                    distance >= radius + 1 -> assertEquals(0, value, "($dx, $dy) outside")
                }
            }
        }
    }

    @Test
    fun theDiscIsSymmetric() {
        val out = dilatedDot(5)
        for (dy in -cy..cy) {
            for (dx in -cx..cx) {
                val value = out.at(cx + dx, cy + dy)
                assertEquals(value, out.at(cx - dx, cy + dy), "mirrored x at ($dx, $dy)")
                assertEquals(value, out.at(cx + dx, cy - dy), "mirrored y at ($dx, $dy)")
                assertEquals(value, out.at(cx + dy, cy + dx), "transposed at ($dx, $dy)")
            }
        }
    }

    @Test
    fun theOuterEdgeIsAntiAliased() {
        val out = dilatedDot(5)
        val nearer = out.at(cx + 5, cy + 2)
        val further = out.at(cx + 4, cy + 4)
        assertTrue(nearer in 1..254, "distance ${sqrt(29.0)} gives $nearer")
        assertTrue(further in 1..254, "distance ${sqrt(32.0)} gives $further")
        assertTrue(nearer > further, "coverage falls with distance: $nearer, $further")
    }

    @Test
    fun theResultIsNeverBelowTheSource() {
        val alpha = ByteArray(edge * edge) { ((it * 37) % 256).toByte() }
        for (radius in 1..4) {
            val out = dilateAlpha(alpha, edge, edge, radius)
            for (i in alpha.indices) {
                val source = alpha[i].toInt() and 0xFF
                assertTrue(
                    (out[i].toInt() and 0xFF) >= source,
                    "pixel $i at radius $radius fell below $source",
                )
            }
        }
    }

    @Test
    fun aHalfAlphaEdgePixelPlacesTheEdgeBetweenFullAndEmpty() {
        val radius = 3
        val full = verticalEdgeCoverage(lastColumnAlpha = 255, radius)
        val half = verticalEdgeCoverage(lastColumnAlpha = 128, radius)
        val empty = verticalEdgeCoverage(lastColumnAlpha = 0, radius)
        assertTrue(full > half, "full $full, half $half")
        assertTrue(half > empty, "half $half, empty $empty")
    }

    @Test
    fun aRimCrossingHalfAlphaMovesTheEdgeWithoutAJump() {
        val below = verticalEdgeCoverage(lastColumnAlpha = 127, radius = 3)
        val above = verticalEdgeCoverage(lastColumnAlpha = 128, radius = 3)
        assertTrue(abs(above - below) <= 4, "127 gives $below, 128 gives $above")
    }

    @Test
    fun aSoftRimIsGrownByTheRadiusFromItsHalfAlphaEdge() {
        val radius = 30
        for (rim in listOf(1, 3, 8, 15)) {
            val source = rampedEdge(rim)
            val out = dilateAlpha(source, RAMP_WIDTH, RAMP_HEIGHT, radius)
            val expected = halfAlphaEdge(source) + radius
            val actual = halfAlphaEdge(out)
            assertTrue(abs(actual - expected) <= 1f, "rim $rim: edge at $actual, not $expected")
        }
    }

    @Test
    fun aMirroredMaskGrowsIntoTheMirroredResult() {
        val side = 40
        val random = java.util.Random(7)
        val mask =
            ByteArray(side * side) {
                if (random.nextInt(8) == 0) random.nextInt(256).toByte() else 0
            }
        val mirrored = ByteArray(side * side) { mask[it / side * side + side - 1 - it % side] }
        val out = dilateAlpha(mask, side, side, 3)
        val outOfMirrored = dilateAlpha(mirrored, side, side, 3)
        for (i in out.indices) {
            assertEquals(out[i / side * side + side - 1 - i % side], outOfMirrored[i], "pixel $i")
        }
    }

    @Test
    fun aFaintStrayPixelDoesNotGrow() {
        val alpha = ByteArray(edge * edge)
        alpha[cy * edge + cx] = 2
        val out = dilateAlpha(alpha, edge, edge, 5)
        assertContentEquals(alpha, out)
    }

    @Test
    fun aRadiusLargerThanTheMaskCoversAllOfIt() {
        val out = dilatedDot(100)
        assertTrue(out.all { it == OPAQUE })
    }

    @Test
    fun radiusZeroLeavesTheMaskAlone() {
        val out = dilatedDot(0)
        assertEquals(1, out.count { it != 0.toByte() })
        assertEquals(255, out.at(cx, cy))
    }

    @Test
    fun anEmptyMaskStaysEmpty() {
        val out = dilateAlpha(ByteArray(edge * edge), edge, edge, 3)
        assertTrue(out.all { it == 0.toByte() })
    }

    @Test
    fun aDotAtTheEdgeIsClippedRatherThanWrapped() {
        val alpha = ByteArray(edge * edge)
        alpha[0] = OPAQUE
        val out = dilateAlpha(alpha, edge, edge, 3)
        assertEquals(255, out[3].toInt() and 0xFF)
        assertEquals(0, out[edge - 1].toInt() and 0xFF)
        assertEquals(0, out[edge + edge - 1].toInt() and 0xFF)
    }

    /**
     * Total alpha in the middle row right of a mask filled up to column 4, with column 5 at
     * [lastColumnAlpha], so a further-out edge gives a larger sum.
     */
    private fun verticalEdgeCoverage(lastColumnAlpha: Int, radius: Int): Int {
        val alpha = ByteArray(edge * edge)
        for (y in 0 until edge) {
            for (x in 0..4) alpha[y * edge + x] = OPAQUE
            alpha[y * edge + 5] = lastColumnAlpha.toByte()
        }
        val out = dilateAlpha(alpha, edge, edge, radius)
        return (6 until edge).sumOf { out.at(it, cy) }
    }

    /**
     * Rows that are opaque up to column [RAMP_START], then fall linearly to clear over [rim]
     * pixels.
     */
    private fun rampedEdge(rim: Int): ByteArray {
        val row =
            IntArray(RAMP_WIDTH) { x ->
                when {
                    x < RAMP_START -> 255
                    x < RAMP_START + rim -> (255f * (RAMP_START + rim - x) / (rim + 1)).roundToInt()
                    else -> 0
                }
            }
        return ByteArray(RAMP_WIDTH * RAMP_HEIGHT) { row[it % RAMP_WIDTH].toByte() }
    }

    /** Where the middle row first falls through half alpha, interpolated between pixel centres. */
    private fun halfAlphaEdge(mask: ByteArray): Float {
        val y = RAMP_HEIGHT / 2
        val values = (0 until RAMP_WIDTH).map { mask[y * RAMP_WIDTH + it].toInt() and 0xFF }
        val x = (1 until RAMP_WIDTH).first { values[it] < HALF }
        val before = values[x - 1]
        return x - 1 + (before - HALF) / (before - values[x]).toFloat()
    }

    private companion object {
        const val OPAQUE: Byte = -1
        const val HALF = 127.5f
        const val RAMP_START = 20
        const val RAMP_WIDTH = 80
        const val RAMP_HEIGHT = 5
    }
}
