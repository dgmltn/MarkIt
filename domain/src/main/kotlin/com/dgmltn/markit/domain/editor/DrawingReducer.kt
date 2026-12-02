package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.marks.smoothStroke
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.withOpacity

/** Shorter drags are taken as stray touches and commit nothing. */
private const val MIN_DRAG_DP = 4f

sealed interface DrawingGesture : Gesture

/** [points] are the raw image-space touch points; [length] is the path length travelled. */
data class StrokeGesture(
    val id: MarkId,
    val points: List<Point>,
    val length: Float,
    override val live: EditorDocument,
) : DrawingGesture

data class ArrowGesture(
    val id: MarkId,
    val start: Point,
    val end: Point,
    override val live: EditorDocument,
) : DrawingGesture

internal fun EditorState.startDrawing(point: Point, newId: () -> MarkId): EditorState =
    when (tool) {
        Tool.Pen -> copy(gesture = strokeGesture(newId(), listOf(point), length = 0f))
        Tool.Arrow -> copy(gesture = arrowGesture(newId(), point, point))
        Tool.Crop,
        Tool.Text,
        Tool.Sticker -> this
    }

internal fun EditorState.continueDrawing(gesture: DrawingGesture, point: Point): EditorState =
    when (gesture) {
        is StrokeGesture ->
            copy(
                gesture =
                    strokeGesture(
                        gesture.id,
                        gesture.points + point,
                        gesture.length + gesture.points.last().distanceTo(point),
                    ),
            )
        is ArrowGesture -> copy(gesture = arrowGesture(gesture.id, gesture.start, point))
    }

internal fun EditorState.finishDrawing(gesture: DrawingGesture): EditorState {
    val minLength = MIN_DRAG_DP * imagePxPerDp
    val mark =
        when (gesture) {
            is StrokeGesture ->
                if (gesture.length < minLength) null
                else strokeMark(gesture.id, smoothStroke(gesture.points)).withBlurLoopFilled()
            is ArrowGesture ->
                if (gesture.start.distanceTo(gesture.end) < minLength) null
                else arrowMark(gesture.id, gesture.start, gesture.end)
        }
    val committed = if (mark == null) history else history.commit(history.present.plus(mark))
    return copy(history = committed, gesture = null, selection = null)
}

private fun EditorState.strokeGesture(id: MarkId, points: List<Point>, length: Float) =
    StrokeGesture(id, points, length, history.present.plus(strokeMark(id, points)))

private fun EditorState.arrowGesture(id: MarkId, start: Point, end: Point) =
    ArrowGesture(id, start, end, history.present.plus(arrowMark(id, start, end)))

private fun EditorState.strokeMark(id: MarkId, points: List<Point>): StrokeMark {
    val center = boundsCenter(points)
    val style = styles.getValue(Tool.Pen)
    return StrokeMark(
        id = id,
        points = points.map { it - center },
        color = style.color.withOpacity(style.ink.opacity),
        width = style.widthDp * imagePxPerDp,
        fill = false,
        transform = Transform2D(translation = center),
        blur = style.ink == Ink.Blur,
    )
}

private fun EditorState.arrowMark(id: MarkId, start: Point, end: Point): ArrowMark {
    val style = styles.getValue(Tool.Arrow)
    return ArrowMark(
        id = id,
        start = start,
        end = end,
        bend = null,
        head = ArrowHead.Filled,
        color = style.color.withOpacity(style.ink.opacity),
        width = style.widthDp * imagePxPerDp,
    )
}

private fun boundsCenter(points: List<Point>): Point =
    Point(
        (points.minOf { it.x } + points.maxOf { it.x }) / 2f,
        (points.minOf { it.y } + points.maxOf { it.y }) / 2f,
    )

internal fun EditorDocument.plus(mark: Mark): EditorDocument = copy(marks = marks + mark)
