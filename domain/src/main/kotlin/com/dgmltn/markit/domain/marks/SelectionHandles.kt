package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Affine
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.ports.TextMeasurer
import kotlin.math.abs

internal const val OUTLINE_MARGIN_DP = 8f
private const val ROTATE_OFFSET_DP = 49f

enum class HandleKind {
    TopLeft,
    Top,
    TopRight,
    Right,
    BottomRight,
    Bottom,
    BottomLeft,
    Left,
    Rotate,
    ArrowStart,
    ArrowEnd,
    ArrowBend,
}

data class Handle(val kind: HandleKind, val position: Point)

fun selectionHandles(
    mark: Mark,
    measurer: TextMeasurer,
    imagePxPerDp: Float,
    showBend: Boolean,
): List<Handle> =
    when (mark) {
        is ArrowMark -> arrowHandles(mark, showBend)
        is StrokeMark -> boxHandles(mark, mark.transform, measurer, imagePxPerDp, allEight = true)
        is TextMark -> boxHandles(mark, mark.transform, measurer, imagePxPerDp, allEight = false)
        is StickerMark -> boxHandles(mark, mark.transform, measurer, imagePxPerDp, allEight = false)
    }

fun hitHandle(handles: List<Handle>, p: Point, radius: Float): Handle? =
    handles.filter { it.position.distanceTo(p) <= radius }.minByOrNull { it.position.distanceTo(p) }

private fun arrowHandles(mark: ArrowMark, showBend: Boolean): List<Handle> = buildList {
    add(Handle(HandleKind.ArrowStart, mark.start))
    add(Handle(HandleKind.ArrowEnd, mark.end))
    if (mark.showsBendHandle(showBend)) add(Handle(HandleKind.ArrowBend, arrowMidpoint(mark)))
}

/** An arrow that is already bent always shows its bend handle, whether or not Curve is on. */
fun ArrowMark.showsBendHandle(curveOn: Boolean): Boolean = curveOn || bend != null

private fun boxHandles(
    mark: Mark,
    transform: Transform2D,
    measurer: TextMeasurer,
    imagePxPerDp: Float,
    allEight: Boolean,
): List<Handle> {
    val bounds = mark.localBounds(measurer)
    val margin = OUTLINE_MARGIN_DP * imagePxPerDp
    val scaledLeft = bounds.left * abs(transform.scaleX)
    val scaledRight = bounds.right * abs(transform.scaleX)
    val scaledTop = bounds.top * abs(transform.scaleY)
    val scaledBottom = bounds.bottom * abs(transform.scaleY)
    val left = scaledLeft - margin
    val right = scaledRight + margin
    val top = scaledTop - margin
    val bottom = scaledBottom + margin
    val midX = (left + right) / 2f
    val midY = (top + bottom) / 2f

    val placed = buildList {
        add(HandleKind.TopLeft to Point(left, top))
        if (allEight) add(HandleKind.Top to Point(midX, top))
        add(HandleKind.TopRight to Point(right, top))
        if (allEight) add(HandleKind.Right to Point(right, midY))
        add(HandleKind.BottomRight to Point(right, bottom))
        if (allEight) add(HandleKind.Bottom to Point(midX, bottom))
        add(HandleKind.BottomLeft to Point(left, bottom))
        if (allEight) add(HandleKind.Left to Point(left, midY))
        add(HandleKind.Rotate to Point(midX, scaledTop - ROTATE_OFFSET_DP * imagePxPerDp))
    }
    val placement =
        Affine.translate(transform.translation.x, transform.translation.y) *
            Affine.rotate(transform.rotationDegrees)
    return placed.map { (kind, local) -> Handle(kind, placement.map(local)) }
}
