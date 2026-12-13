package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Rect
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.ports.TextMeasurer
import kotlin.math.abs

private const val HALF = 0.5f
private const val MIN_POLYGON_POINTS = 3

/**
 * Unscaled bounds around the local origin. An [ArrowMark] has no local space, so its bounds are in
 * image space.
 */
fun Mark.localBounds(measurer: TextMeasurer): Rect =
    when (this) {
        is StrokeMark -> {
            val pad = width / 2f
            Rect(
                points.minOf { it.x } - pad,
                points.minOf { it.y } - pad,
                points.maxOf { it.x } + pad,
                points.maxOf { it.y } + pad,
            )
        }
        is TextMark -> {
            val size = measurer.measure(text, style, fontSize)
            Rect(-size.width / 2f, -size.height / 2f, size.width / 2f, size.height / 2f)
        }
        is StickerMark -> Rect(-size / 2f, -size / 2f, size / 2f, size / 2f)
        is ArrowMark -> {
            val all = sampleArrow(this) + headPolygons(this).flatten()
            Rect(all.minOf { it.x }, all.minOf { it.y }, all.maxOf { it.x }, all.maxOf { it.y })
        }
    }

/** The topmost mark under [p], where [slop] is the extra reach in image pixels. */
fun hitMark(marks: List<Mark>, p: Point, slop: Float, measurer: TextMeasurer): MarkId? =
    marks.lastOrNull { hits(it, p, slop, measurer) }?.id

private fun hits(mark: Mark, p: Point, slop: Float, measurer: TextMeasurer): Boolean =
    when (mark) {
        is StrokeMark -> hitsStroke(mark, p, slop)
        is ArrowMark -> hitsArrow(mark, p, slop)
        is TextMark -> hitsBox(mark, mark.transform, p, slop, measurer)
        is StickerMark -> hitsBox(mark, mark.transform, p, slop, measurer)
    }

private fun hitsStroke(mark: StrokeMark, p: Point, slop: Float): Boolean {
    val affine = mark.transform.toAffine()
    val path = mark.points.map { affine.map(it) }
    if (mark.fill && path.size >= MIN_POLYGON_POINTS && pointInPolygon(p, path)) return true
    return distanceToPolyline(p, path) <= mark.width * HALF + slop
}

private fun hitsArrow(mark: ArrowMark, p: Point, slop: Float): Boolean {
    if (headPolygons(mark).any { pointInPolygon(p, it) }) return true
    return distanceToPolyline(p, sampleArrow(mark)) <= mark.width * HALF + slop
}

/** The end head always counts, as it always has; the start head only when there is one. */
private fun headPolygons(mark: ArrowMark): List<List<Point>> {
    val shape = arrowShape(mark)
    return listOfNotNull(
        shape.end.barbs,
        shape.start.barbs.takeIf { mark.startHead != ArrowHead.None },
    )
}

private fun hitsBox(
    mark: Mark,
    transform: Transform2D,
    p: Point,
    slop: Float,
    measurer: TextMeasurer,
): Boolean {
    val local = transform.toAffine().inverse().map(p)
    val bounds = mark.localBounds(measurer)
    val slopX = slop / abs(transform.scaleX)
    val slopY = slop / abs(transform.scaleY)
    return abs(local.x) <= bounds.width / 2f + slopX && abs(local.y) <= bounds.height / 2f + slopY
}

private fun distanceToPolyline(p: Point, path: List<Point>): Float {
    if (path.size == 1) return p.distanceTo(path.first())
    return path.zipWithNext().minOfOrNull { (a, b) -> distanceToSegment(p, a, b) }
        ?: Float.MAX_VALUE
}

private fun distanceToSegment(p: Point, a: Point, b: Point): Float {
    val ab = b - a
    val lengthSquared = ab.x * ab.x + ab.y * ab.y
    if (lengthSquared == 0f) return p.distanceTo(a)
    val ap = p - a
    val t = ((ap.x * ab.x + ap.y * ab.y) / lengthSquared).coerceIn(0f, 1f)
    return p.distanceTo(a + ab * t)
}

private fun pointInPolygon(p: Point, polygon: List<Point>): Boolean {
    var inside = false
    var j = polygon.lastIndex
    for (i in polygon.indices) {
        val a = polygon[i]
        val b = polygon[j]
        if ((a.y > p.y) != (b.y > p.y) && p.x < (b.x - a.x) * (p.y - a.y) / (b.y - a.y) + a.x) {
            inside = !inside
        }
        j = i
    }
    return inside
}
