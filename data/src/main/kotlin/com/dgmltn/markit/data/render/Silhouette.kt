package com.dgmltn.markit.data.render

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import com.dgmltn.markit.domain.geometry.Point
import kotlin.math.max

private const val GRID = 512
private const val MARGIN = 3

/** Thick enough, in cells, that no step from cell to neighbouring cell slips through a line. */
private const val LINE_CELLS = 1.5f

/** How far each run reaches into the next, in cells, so no seam shows between them. */
private const val OVERLAP = 0.1f

/**
 * All that a line through [points], its gaps closed by [bridges], encloses, to within a cell of a
 * grid over it. A fill rule leaves out pockets where the line doubles back on itself; this floods
 * the grid from outside the line and takes every cell the flood cannot reach.
 */
internal fun silhouette(points: List<Point>, bridges: List<Pair<Int, Int>>): Path {
    val left = points.minOf { it.x }
    val top = points.minOf { it.y }
    val extent = max(points.maxOf { it.x } - left, points.maxOf { it.y } - top)
    val cell = max(extent, 1f) / (GRID - 2 * MARGIN)
    val onGrid = points.map { Point((it.x - left) / cell + MARGIN, (it.y - top) / cell + MARGIN) }
    val outside = floodedFromOutside(rasterized(onGrid, bridges))
    val inside = Path()
    for (y in 0 until GRID) {
        var x = 0
        while (x < GRID) {
            val start = x
            while (x < GRID && !outside[y * GRID + x]) x++
            if (x > start) {
                inside.addRect(
                    left + (start - MARGIN) * cell,
                    top + (y - MARGIN) * cell,
                    left + (x - MARGIN) * cell,
                    top + (y + 1 + OVERLAP - MARGIN) * cell,
                    Path.Direction.CW,
                )
            }
            x++
        }
    }
    return inside
}

/** Which cells the line through [points] and its [bridges] cross. */
private fun rasterized(points: List<Point>, bridges: List<Pair<Int, Int>>): BooleanArray {
    val bitmap = Bitmap.createBitmap(GRID, GRID, Bitmap.Config.ARGB_8888)
    val line =
        Paint().apply {
            isAntiAlias = false
            color = Color.BLACK
            style = Paint.Style.STROKE
            strokeWidth = LINE_CELLS
            strokeJoin = Paint.Join.ROUND
        }
    Canvas(bitmap).drawPath(Path().tracing(points).bridging(points, bridges), line)
    val pixels = IntArray(GRID * GRID)
    bitmap.getPixels(pixels, 0, GRID, 0, 0, GRID, GRID)
    bitmap.recycle()
    return BooleanArray(pixels.size) { pixels[it] != 0 }
}

/** The cells reached from a corner, which the margin keeps clear, without crossing [line]. */
private fun floodedFromOutside(line: BooleanArray): BooleanArray {
    val reached = BooleanArray(line.size)
    val waiting = IntArray(line.size)
    var count = 0
    fun reach(cell: Int) {
        if (!reached[cell] && !line[cell]) {
            reached[cell] = true
            waiting[count++] = cell
        }
    }
    reach(0)
    while (count > 0) {
        val cell = waiting[--count]
        val x = cell % GRID
        if (x > 0) reach(cell - 1)
        if (x < GRID - 1) reach(cell + 1)
        if (cell >= GRID) reach(cell - GRID)
        if (cell < line.size - GRID) reach(cell + GRID)
    }
    return reached
}

/** Adds a line across each of [bridges] to this path through [points]. */
internal fun Path.bridging(points: List<Point>, bridges: List<Pair<Int, Int>>): Path = apply {
    for ((from, to) in bridges) {
        moveTo(points[from].x, points[from].y)
        lineTo(points[to].x, points[to].y)
    }
}
