package com.dgmltn.markit.app.editor

import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.AwaitPointerEventScope
import androidx.compose.ui.input.pointer.PointerEvent
import androidx.compose.ui.input.pointer.PointerInputChange
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import androidx.compose.ui.platform.ViewConfiguration
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.geometry.Affine
import com.dgmltn.markit.domain.geometry.Point
import kotlin.math.atan2

private const val HALF_TURN_DEGREES = 180f
private const val FULL_TURN_DEGREES = 360f
private const val DOUBLE_TAP_SLOP_FACTOR = 4

/**
 * Turns touches on the canvas into image-space editor intents. One finger drags from the moment it
 * goes down, so a stroke starts exactly where it was touched; if it never moves past touch slop the
 * drag is cancelled and reported as a tap or double tap instead. A second finger cancels the drag
 * and pinches.
 *
 * [viewToImage] is null until the canvas has been laid out. Both lambdas are captured once, so they
 * must read changing values through state.
 */
internal fun Modifier.canvasGestures(
    viewToImage: () -> Affine?,
    onIntent: (EditorIntent) -> Unit,
): Modifier =
    pointerInput(Unit) {
        var lastTap: LastTap? = null
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false)
            down.consume()
            val mapping = viewToImage() ?: return@awaitEachGesture
            val isSecondTap = lastTap?.isFollowedBy(down, viewConfiguration) == true
            lastTap = null
            when (val outcome = trackOneFinger(down, mapping, onIntent)) {
                is SingleOutcome.Tap -> {
                    val point = mapping.map(down.position.toPoint())
                    if (isSecondTap) {
                        onIntent(EditorIntent.DoubleTap(point))
                    } else {
                        onIntent(EditorIntent.Tap(point))
                        lastTap = LastTap(down.position, outcome.upTime)
                    }
                }
                SingleOutcome.Drag -> Unit
                SingleOutcome.Pinch -> trackPinch(viewToImage, onIntent)
            }
        }
    }

private sealed interface SingleOutcome {
    data class Tap(val upTime: Long) : SingleOutcome

    data object Drag : SingleOutcome

    data object Pinch : SingleOutcome
}

private class LastTap(val position: Offset, val upTime: Long) {
    fun isFollowedBy(down: PointerInputChange, config: ViewConfiguration): Boolean =
        down.uptimeMillis - upTime <= config.doubleTapTimeoutMillis &&
            (down.position - position).getDistance() <= config.touchSlop * DOUBLE_TAP_SLOP_FACTOR
}

/**
 * Drags with the first finger until it lifts or a second finger lands. The drag ends only when the
 * finger moved past touch slop; otherwise it is cancelled.
 */
private suspend fun AwaitPointerEventScope.trackOneFinger(
    down: PointerInputChange,
    viewToImage: Affine,
    onIntent: (EditorIntent) -> Unit,
): SingleOutcome {
    onIntent(EditorIntent.DragStart(viewToImage.map(down.position.toPoint())))
    val drag = OneFingerDrag(down, viewToImage, onIntent, viewConfiguration.touchSlop)
    var outcome: SingleOutcome? = null
    try {
        while (outcome == null) outcome = drag.follow(awaitPointerEvent())
    } finally {
        onIntent(
            if (outcome == SingleOutcome.Drag) EditorIntent.DragEnd else EditorIntent.DragCancel,
        )
    }
    return outcome
}

private class OneFingerDrag(
    private val down: PointerInputChange,
    private val viewToImage: Affine,
    private val onIntent: (EditorIntent) -> Unit,
    private val touchSlop: Float,
) {
    private var pastSlop = false

    /** Moves the drag along [event]; null while the drag carries on. */
    fun follow(event: PointerEvent): SingleOutcome? {
        val change = event.changes.firstOrNull { it.id == down.id }
        return when {
            event.changes.count { it.pressed } > 1 -> SingleOutcome.Pinch
            change == null || !change.pressed ->
                if (pastSlop) SingleOutcome.Drag
                else SingleOutcome.Tap(change?.uptimeMillis ?: down.uptimeMillis)
            else -> {
                if (change.positionChanged()) {
                    emitMoves(change, viewToImage, onIntent)
                    pastSlop =
                        pastSlop || (change.position - down.position).getDistance() > touchSlop
                }
                change.consume()
                null
            }
        }
    }
}

/** Sends every position the pointer passed through since the last event, oldest first. */
private fun emitMoves(
    change: PointerInputChange,
    viewToImage: Affine,
    onIntent: (EditorIntent) -> Unit,
) {
    for (historical in change.historical) {
        onIntent(EditorIntent.DragMove(viewToImage.map(historical.position.toPoint())))
    }
    onIntent(EditorIntent.DragMove(viewToImage.map(change.position.toPoint())))
}

/** Reports incremental pinches from the first two fingers down until fewer than two remain. */
private suspend fun AwaitPointerEventScope.trackPinch(
    viewToImage: () -> Affine?,
    onIntent: (EditorIntent) -> Unit,
) {
    try {
        while (pinchStep(awaitPointerEvent(), viewToImage, onIntent)) Unit
    } finally {
        onIntent(EditorIntent.PinchEnd)
    }
}

/** Reports the pinch in [event]; false once fewer than two fingers remain. */
private fun pinchStep(
    event: PointerEvent,
    viewToImage: () -> Affine?,
    onIntent: (EditorIntent) -> Unit,
): Boolean {
    val pressed = event.changes.filter { it.pressed }
    if (pressed.size < 2) return false
    viewToImage()?.let { mapping ->
        pinchBetween(pressed[0], pressed[1], mapping)?.let(onIntent)
        event.changes.forEach { it.consume() }
    }
    return true
}

private fun pinchBetween(
    a: PointerInputChange,
    b: PointerInputChange,
    viewToImage: Affine,
): EditorIntent.Pinch? {
    val before = a.previousPosition - b.previousPosition
    val after = a.position - b.position
    val moved = a.position != a.previousPosition || b.position != b.previousPosition
    if (!moved || before.getDistance() == 0f) return null
    val zoom = after.getDistance() / before.getDistance()
    val rotation = normalizedDegrees(after.angleDegrees() - before.angleDegrees())
    val centreBefore = viewToImage.map(((a.previousPosition + b.previousPosition) / 2f).toPoint())
    val centreAfter = viewToImage.map(((a.position + b.position) / 2f).toPoint())
    return EditorIntent.Pinch(zoom, rotation, centreAfter - centreBefore)
}

/** Angles grow clockwise on the y-down screen. */
private fun Offset.angleDegrees(): Float = Math.toDegrees(atan2(y, x).toDouble()).toFloat()

private fun normalizedDegrees(degrees: Float): Float =
    when {
        degrees > HALF_TURN_DEGREES -> degrees - FULL_TURN_DEGREES
        degrees < -HALF_TURN_DEGREES -> degrees + FULL_TURN_DEGREES
        else -> degrees
    }

private fun Offset.toPoint(): Point = Point(x, y)
