package com.dgmltn.markit.app.tray

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.setProgress
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.ToolStyle
import kotlin.math.roundToInt

private const val SEMANTICS_PRECISION = 100f
private const val PAGE_POSITIONS = 3
private val ThumbSize = 16.dp
private val TrackHeight = 8.dp
private val InactiveTrack = Color(0xFFEFEFEF)

/**
 * A small dot, a slider over [valueRange] in whole steps in [color], and a large dot. While dragged
 * it reports each step to [onWidthChange], then the final width once to [onWidthCommit].
 *
 * With a [noneStopLabel] the small dot becomes a no-thickness stop at the left end, reported as a
 * null width and announced with that label. Entering or leaving it by hand ticks the haptics.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThicknessSlider(
    widthDp: Float?,
    onWidthChange: (Float?) -> Unit,
    onWidthCommit: (Float?) -> Unit,
    color: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
    valueRange: ClosedFloatingPointRange<Float> = ToolStyle.MIN_WIDTH_DP..ToolStyle.MAX_WIDTH_DP,
    noneStopLabel: String? = null,
) {
    val noneStop = noneStopLabel != null
    val scale = remember(valueRange, noneStop) { ThicknessScale(valueRange, noneStop) }
    val haptics = LocalHapticFeedback.current
    var dragged by remember { mutableStateOf<Int?>(null) }
    var committed by remember(widthDp) { mutableStateOf<Int?>(null) }
    val latestChange by rememberUpdatedState(onWidthChange)
    val latestCommit by rememberUpdatedState(onWidthCommit)
    val current = { dragged ?: committed ?: scale.positionOf(widthDp) }
    val shown = current()
    val moveTo: (Int) -> Unit = { position ->
        val previous = current()
        if (position != previous) {
            val enteringOrLeaving = (previous == 0) != (position == 0)
            if (noneStop && enteringOrLeaving) {
                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
            }
            dragged = position
            latestChange(scale.widthOf(position))
        }
    }
    val settle = {
        dragged?.let { latestCommit(scale.widthOf(it)) }
        committed = dragged ?: committed
        dragged = null
    }
    Row(
        modifier = modifier.fillMaxWidth().height(44.dp),
        horizontalArrangement = Arrangement.spacedBy(14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        ThinEnd(noneStop = noneStop, atNoneStop = noneStop && shown == 0)
        Slider(
            value = scale.sliderValueOf(shown),
            onValueChange = { moveTo(scale.positionAtSliderValue(it, from = current())) },
            onValueChangeFinished = settle,
            modifier =
                Modifier.weight(1f)
                    .semantics { this.contentDescription = contentDescription }
                    .then(
                        if (noneStopLabel == null) Modifier
                        else
                            Modifier.positionSemantics(
                                scale,
                                shown,
                                current,
                                noneStopLabel,
                                LocalLayoutDirection.current,
                                moveTo,
                                settle,
                            ),
                    ),
            valueRange = scale.sliderRange,
            steps = scale.sliderSteps,
            thumb = { Box(Modifier.size(ThumbSize).background(color, CircleShape)) },
            track = { Track(it, color) },
        )
        Box(Modifier.padding(end = 2.dp).size(20.dp).background(Tokens.Muted, CircleShape))
    }
}

/** The small dot, or the no-thickness icon, lit while the slider sits on that stop. */
@Composable
private fun ThinEnd(
    noneStop: Boolean,
    atNoneStop: Boolean,
) {
    if (noneStop) {
        Icon(
            imageVector = MarkItIcons.NoOutline,
            contentDescription = null,
            modifier = Modifier.padding(start = 2.dp).size(20.dp),
            tint = if (atNoneStop) Tokens.Text else Tokens.Muted,
        )
    } else {
        Box(Modifier.padding(start = 8.dp).size(6.dp).background(Tokens.Muted, CircleShape))
    }
}

/**
 * Describes and steps the slider by [scale] positions rather than track fractions, for
 * accessibility services and keys, replacing the slider's own fraction-based handling. Left and
 * right follow [layoutDirection]; page keys move [PAGE_POSITIONS] positions. Steps start from
 * [current], so several in one frame each build on the one before.
 */
@Suppress("LongParameterList")
private fun Modifier.positionSemantics(
    scale: ThicknessScale,
    shown: Int,
    current: () -> Int,
    noneStopLabel: String,
    layoutDirection: LayoutDirection,
    moveTo: (Int) -> Unit,
    settle: () -> Unit,
): Modifier {
    val last = scale.positionCount - 1
    fun step(position: Int): Boolean {
        val target = position.coerceIn(0, last)
        if (target == current()) return false
        moveTo(target)
        settle()
        return true
    }
    val forward = if (layoutDirection == LayoutDirection.Rtl) -1 else 1
    return semantics {
        stateDescription = scale.widthOf(shown)?.formatForSemantics() ?: noneStopLabel
        progressBarRangeInfo =
            ProgressBarRangeInfo(shown.toFloat(), 0f..last.toFloat(), steps = last - 1)
        setProgress { step(it.roundToInt()) }
    }
        .onPreviewKeyEvent {
            val target = it.targetFrom(current(), last, forward) ?: return@onPreviewKeyEvent false
            if (it.type == KeyEventType.KeyDown) step(target)
            true
        }
}

/** The position [this] key moves to from [from], or null for a key the slider ignores. */
private fun KeyEvent.targetFrom(
    from: Int,
    last: Int,
    forward: Int,
): Int? =
    when (key) {
        Key.DirectionRight -> from + forward
        Key.DirectionLeft -> from - forward
        Key.DirectionUp -> from + 1
        Key.DirectionDown -> from - 1
        Key.PageUp -> from + PAGE_POSITIONS
        Key.PageDown -> from - PAGE_POSITIONS
        Key.MoveHome -> 0
        Key.MoveEnd -> last
        else -> null
    }

/** The slider's own state description of a value, which a width keeps. */
private fun Float.formatForSemantics(): String =
    "${(this * SEMANTICS_PRECISION).roundToInt() / SEMANTICS_PRECISION}"

/** The thumb's centre travels the track inset by half a thumb, as a browser range input does. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun Track(
    state: SliderState,
    color: Color,
) {
    Canvas(Modifier.fillMaxWidth().height(TrackHeight)) {
        val range = state.valueRange
        val fraction = (state.value - range.start) / (range.endInclusive - range.start)
        val inset = ThumbSize.toPx() / 2
        val activeEnd = inset + fraction * (size.width - 2 * inset)
        val corner = CornerRadius(size.height / 2)
        drawRoundRect(InactiveTrack, cornerRadius = corner)
        drawRoundRect(color, size = Size(activeEnd, size.height), cornerRadius = corner)
    }
}

@Preview
@Composable
private fun Preview_ThicknessSlider_Default() {
    MarkItPreview {
        ThicknessSlider(
            widthDp = ToolStyle.DEFAULT_WIDTH_DP,
            onWidthChange = {},
            onWidthCommit = {},
            color = Color(0xFFFF3B30),
            contentDescription = "Pen thickness",
        )
    }
}

@Preview
@Composable
private fun Preview_ThicknessSlider_Thinnest() {
    MarkItPreview {
        ThicknessSlider(
            widthDp = ToolStyle.MIN_WIDTH_DP,
            onWidthChange = {},
            onWidthCommit = {},
            color = Color(0xFFFFD60A),
            contentDescription = "Arrow thickness",
        )
    }
}

@Preview
@Composable
private fun Preview_ThicknessSlider_NoneStop() {
    MarkItPreview {
        ThicknessSlider(
            widthDp = null,
            onWidthChange = {},
            onWidthCommit = {},
            color = Tokens.Text,
            contentDescription = "Outline width",
            valueRange = 1f..12f,
            noneStopLabel = "No outline",
        )
    }
}

@Preview
@Composable
private fun Preview_ThicknessSlider_Thickest() {
    MarkItPreview {
        ThicknessSlider(
            widthDp = ToolStyle.MAX_WIDTH_DP,
            onWidthChange = {},
            onWidthCommit = {},
            color = Color(0xFF0A84FF),
            contentDescription = "Arrow thickness",
        )
    }
}
