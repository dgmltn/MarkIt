package com.dgmltn.markit.app.editor

import androidx.compose.foundation.systemGestureExclusion
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.unit.dp

/**
 * Height of each band kept clear of the system Back swipe. Android honours only 200dp of exclusion
 * per screen edge, so three bands of this height are the most that all count.
 */
internal val ExclusionBandHeight = 64.dp

/**
 * The vertical ranges (view px) to exclude from system gestures: one centred on the frame's top
 * edge, one on its middle, one on its bottom edge, each [bandHeight] tall and clipped to the
 * canvas. A short frame makes the bands overlap.
 */
internal fun cropExclusionBands(
    frameTop: Float,
    frameBottom: Float,
    bandHeight: Float,
    canvasHeight: Float,
): List<ClosedFloatingPointRange<Float>> {
    val middle = (frameTop + frameBottom) / 2f
    return listOf(frameTop, middle, frameBottom).map { centre ->
        val start = (centre - bandHeight / 2f).coerceIn(0f, canvasHeight)
        val end = (centre + bandHeight / 2f).coerceIn(0f, canvasHeight)
        start..end
    }
}

/**
 * Keeps the system Back swipe off the frame's side handles: three full-width bands (see
 * [cropExclusionBands]) following a frame whose top and bottom are at [frameTop] and [frameBottom]
 * in this node's px, [bandHeight] tall. Each modifier carries one band, as the API takes one rect.
 */
internal fun Modifier.cropGestureExclusion(
    frameTop: Float,
    frameBottom: Float,
    bandHeight: Float,
): Modifier =
    (0 until BAND_COUNT).fold(this) { modifier, index ->
        modifier.systemGestureExclusion { coordinates ->
            val band =
                cropExclusionBands(
                    frameTop,
                    frameBottom,
                    bandHeight,
                    coordinates.size.height.toFloat(),
                )[index]
            Rect(0f, band.start, coordinates.size.width.toFloat(), band.endInclusive)
        }
    }

private const val BAND_COUNT = 3
