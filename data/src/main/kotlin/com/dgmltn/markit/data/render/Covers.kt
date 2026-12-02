package com.dgmltn.markit.data.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.marks.bridges
import com.dgmltn.markit.domain.model.Cover
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.cover

/** A filled solid stroke tints its inside; a see-through one is the same tint all over. */
private const val SOLID_FILL_ALPHA = 0.4f

internal val Mark.inverts: Boolean
    get() = this is StrokeMark && cover == Cover.Outside && points.isNotEmpty()

/** What a line through [points] encloses, in the line's own space. */
internal class Enclosure(points: List<Point>) {
    val bridges = bridges(points)
    val inside = silhouette(points, bridges)

    /** Whether the line is a plain loop, its end joined to its start. */
    val joined = bridges.singleOrNull() == 0 to points.lastIndex
}

/** What [this] encloses, in image space. */
private fun StrokeMark.insideInto(path: Path): Path {
    val scratch = drawScratch.get()
    val toImage = transform.toAffine().setOn(scratch.local)
    scratch.enclosureOf(points).inside.transform(toImage, path)
    return path
}

/** The inside and the line are drawn apart, as drawn together they cancel where they overlap. */
internal fun drawBlurStroke(
    canvas: Canvas,
    mark: StrokeMark,
    path: Path,
    blurred: BlurredPhoto?,
) {
    val scratch = drawScratch.get()
    if (mark.fill) {
        val fill = scratch.blur(blurred, mark.width, Paint.Style.FILL)
        canvas.drawPath(mark.insideInto(scratch.closed), fill)
        val enclosure = scratch.enclosureOf(mark.points)
        if (enclosure.joined) canvas.drawPath(path, fill)
        path.bridging(mark.points.map(mark.transform.toAffine()::map), enclosure.bridges)
    }
    canvas.drawPath(path, scratch.blur(blurred, mark.width, Paint.Style.STROKE))
}

internal fun drawFilledStroke(canvas: Canvas, mark: StrokeMark, path: Path) {
    val scratch = drawScratch.get()
    val inside = mark.insideInto(scratch.closed)
    val fillAlpha = if (Color.alpha(mark.color.argb) == OPAQUE_ALPHA) SOLID_FILL_ALPHA else 1f
    val bounds = scratch.bounds.apply { path.computeBounds(this, true) }
    canvas.asOneTint(mark.color.argb, bounds.outsetBy(mark.width)) { color ->
        canvas.drawPath(inside, scratch.fill(color.withAlphaShare(fillAlpha)))
        canvas.drawPath(path, scratch.stroke(color, mark.width))
    }
}

/**
 * Covers all of [photo] outside the outer edge of every one of [marks], in each mark's ink. The
 * lines themselves are not drawn, so the hole takes in all they cover. Marks of one ink cover it
 * together, so a see-through ink is one tint.
 */
internal fun drawInverted(
    canvas: Canvas,
    marks: List<StrokeMark>,
    photo: RectF,
    blurred: BlurredPhoto?,
) {
    if (marks.isEmpty()) return
    val holes = marks.flatMap { it.holes() }
    val scratch = drawScratch.get()
    canvas.save()
    canvas.clipRect(photo)
    // Each is clipped out on its own: merging paths loses pockets where a line crosses itself.
    holes.forEach { canvas.clipOutPath(it) }
    for (group in marks.groupBy { if (it.blur) null else it.color }.values) {
        val first = group.first()
        if (first.blur) {
            canvas.drawRect(photo, scratch.blur(blurred, first.width, Paint.Style.FILL))
        } else {
            canvas.asOneTint(first.color.argb, photo) { color ->
                canvas.drawRect(photo, scratch.fill(color))
            }
        }
    }
    canvas.restore()
}

/** What this stroke encloses and what its line covers, in image space. */
private fun StrokeMark.holes(): List<Path> {
    val scratch = drawScratch.get()
    val points = points.map(transform.toAffine()::map)
    val line = Path().tracing(points).bridging(points, scratch.enclosureOf(this.points).bridges)
    val band = Path().also { scratch.stroke(color.argb, width).getFillPath(line, it) }
    return listOf(insideInto(Path()), band)
}
