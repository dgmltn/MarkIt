package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Affine
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Rect
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.marks.HandleKind
import com.dgmltn.markit.domain.marks.OUTLINE_MARGIN_DP
import com.dgmltn.markit.domain.marks.bendForMidpoint
import com.dgmltn.markit.domain.marks.localBounds
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.ports.TextMeasurer
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.max
import kotlin.math.min

private const val MIN_SIZE_DP = 24f
private const val MAX_SIZE_PER_IMAGE_DIMENSION = 4f

/** The rotate handle sits on the mark's local -y side, a quarter turn back from +x. */
private const val ROTATE_HANDLE_ANGLE = 90f

internal fun EditorState.dragHandle(
    mark: Mark,
    kind: HandleKind,
    target: Point,
    measurer: TextMeasurer,
): Mark =
    when (mark) {
        is ArrowMark ->
            when (kind) {
                HandleKind.ArrowStart -> mark.copy(start = target)
                HandleKind.ArrowEnd -> mark.copy(end = target)
                HandleKind.ArrowBend ->
                    mark.copy(bend = bendForMidpoint(mark.start, mark.end, target))
                else -> mark
            }
        is StrokeMark,
        is TextMark,
        is StickerMark -> {
            val direction = kind.direction
            val bounds = mark.localBounds(measurer)
            when {
                kind == HandleKind.Rotate -> mark.withTransform { it.turnedToward(target) }
                direction != null ->
                    mark.withTransform { resizedTransform(it, bounds, direction, target) }
                else -> mark
            }
        }
    }

private fun Transform2D.turnedToward(target: Point): Transform2D {
    val toward = target - translation
    val degrees = Math.toDegrees(atan2(toward.y, toward.x).toDouble()).toFloat()
    return copy(rotationDegrees = degrees + ROTATE_HANDLE_ANGLE)
}

/** Which way a resize handle points from the mark's centre, in its rotated, unscaled frame. */
private val HandleKind.direction: Point?
    get() =
        when (this) {
            HandleKind.TopLeft -> Point(-1f, -1f)
            HandleKind.Top -> Point(0f, -1f)
            HandleKind.TopRight -> Point(1f, -1f)
            HandleKind.Right -> Point(1f, 0f)
            HandleKind.BottomRight -> Point(1f, 1f)
            HandleKind.Bottom -> Point(0f, 1f)
            HandleKind.BottomLeft -> Point(-1f, 1f)
            HandleKind.Left -> Point(-1f, 0f)
            HandleKind.Rotate,
            HandleKind.ArrowStart,
            HandleKind.ArrowEnd,
            HandleKind.ArrowBend -> null
        }

/**
 * Scales [transform] so the handle pointing in [direction] follows [target] while the opposite
 * handle stays put. Works in the mark's rotated frame, where the handles sit on an outline
 * [OUTLINE_MARGIN_DP] outside the scaled [bounds]. Corners scale uniformly, edges one axis.
 */
private fun EditorState.resizedTransform(
    transform: Transform2D,
    bounds: Rect,
    direction: Point,
    target: Point,
): Transform2D {
    val margin = OUTLINE_MARGIN_DP * imagePxPerDp
    val content = Point(bounds.width * abs(transform.scaleX), bounds.height * abs(transform.scaleY))
    val local = Affine.rotate(-transform.rotationDegrees).map(target - transform.translation)
    val anchor =
        Point(-direction.x * (content.x / 2f + margin), -direction.y * (content.y / 2f + margin))
    val span = local - anchor - direction * (2f * margin)
    val oldSpan = Point(direction.x * content.x, direction.y * content.y)
    val factor = (dot(span, oldSpan) / dot(oldSpan, oldSpan)).coerceAtLeast(0f)
    val (scaleX, scaleY) =
        when {
            direction.x != 0f && direction.y != 0f -> {
                val uniform = clampedFactor(max(content.x, content.y), factor)
                transform.scaleX * uniform to transform.scaleY * uniform
            }
            direction.x != 0f ->
                transform.scaleX * clampedFactor(content.x, factor) to transform.scaleY
            else -> transform.scaleX to transform.scaleY * clampedFactor(content.y, factor)
        }
    val grown =
        Point(
            direction.x * (bounds.width * abs(scaleX) - content.x) / 2f,
            direction.y * (bounds.height * abs(scaleY) - content.y) / 2f,
        )
    return transform.copy(
        translation = transform.translation + Affine.rotate(transform.rotationDegrees).map(grown),
        scaleX = scaleX,
        scaleY = scaleY,
    )
}

private fun dot(a: Point, b: Point): Float = a.x * b.x + a.y * b.y

private val EditorState.maxSize: Float
    get() = MAX_SIZE_PER_IMAGE_DIMENSION * max(imageSize.width, imageSize.height)

/**
 * Limits [factor] so a mark whose longer side is [longerSide] stays within the size clamps. A mark
 * already under the minimum may stay that small, but never shrinks further.
 */
private fun EditorState.clampedFactor(longerSide: Float, factor: Float): Float =
    (longerSide * factor).coerceIn(min(MIN_SIZE_DP * imagePxPerDp, longerSide), maxSize) /
        longerSide

internal fun EditorState.pinched(
    mark: Mark,
    zoom: Float,
    turn: Float,
    pan: Point,
    measurer: TextMeasurer,
): Mark {
    val bounds = mark.localBounds(measurer)
    return when (mark) {
        is ArrowMark -> {
            val centre = bounds.center
            val factor = clampedFactor(max(bounds.width, bounds.height), zoom)
            val affine =
                Affine.translate(centre.x + pan.x, centre.y + pan.y) *
                    Affine.rotate(turn) *
                    Affine.scale(factor, factor) *
                    Affine.translate(-centre.x, -centre.y)
            mark.copy(
                start = affine.map(mark.start),
                end = affine.map(mark.end),
                bend = mark.bend?.let(affine::map),
            )
        }
        is StrokeMark,
        is TextMark,
        is StickerMark ->
            mark.withTransform {
                val side = max(bounds.width * abs(it.scaleX), bounds.height * abs(it.scaleY))
                val factor = clampedFactor(side, zoom)
                it.copy(
                    translation = it.translation + pan,
                    scaleX = it.scaleX * factor,
                    scaleY = it.scaleY * factor,
                    rotationDegrees = it.rotationDegrees + turn,
                )
            }
    }
}

/** Shifts [mark] so its centre lies within the image. */
internal fun EditorState.clampCentre(mark: Mark, measurer: TextMeasurer): Mark {
    val centre =
        when (mark) {
            is ArrowMark -> mark.localBounds(measurer).center
            is StrokeMark -> mark.transform.translation
            is TextMark -> mark.transform.translation
            is StickerMark -> mark.transform.translation
        }
    val inside =
        Point(centre.x.coerceIn(0f, imageSize.width), centre.y.coerceIn(0f, imageSize.height))
    return if (inside == centre) mark else mark.translated(inside - centre)
}

internal fun Mark.translated(offset: Point): Mark =
    when (this) {
        is ArrowMark -> copy(start = start + offset, end = end + offset, bend = bend?.plus(offset))
        is StrokeMark,
        is TextMark,
        is StickerMark -> withTransform { it.copy(translation = it.translation + offset) }
    }

/** Applies [edit] to the transform of a mark that has one; an arrow is returned unchanged. */
private fun Mark.withTransform(edit: (Transform2D) -> Transform2D): Mark =
    when (this) {
        is StrokeMark -> copy(transform = edit(transform))
        is TextMark -> copy(transform = edit(transform))
        is StickerMark -> copy(transform = edit(transform))
        is ArrowMark -> this
    }
