package com.dgmltn.markit.app.tray

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens

private const val DISABLED_ALPHA = 0.38f
private const val CONIC_START_DEGREES = -90f
private val SwatchSize = 30.dp
private val RingGap = 3.dp
private val RingWidth = 2.dp
private val BlackSwatchEdge = Color(0xFF4A4E56)

/**
 * A [SwatchSize] colour dot in a 44dp target, ringed when [selected]. [outlined] edges a dark fill
 * so it shows on the panel; [enabled] false dims it and ignores taps; [rotateFill] starts a sweep
 * [fill] at twelve o'clock, as CSS does.
 */
@Composable
fun Swatch(
    fill: Brush,
    name: String,
    selected: Boolean,
    outlined: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    rotateFill: Boolean = false,
    enabled: Boolean = true,
) {
    Spacer(
        modifier =
            modifier
                .size(44.dp)
                .graphicsLayer { alpha = if (enabled) 1f else DISABLED_ALPHA }
                .clip(CircleShape)
                .selectable(
                    selected = selected,
                    enabled = enabled,
                    role = Role.RadioButton,
                    onClick = onClick,
                )
                .semantics { contentDescription = name }
                .drawBehind {
                    val radius = SwatchSize.toPx() / 2
                    // CSS conic gradients start at twelve o'clock, sweep gradients at three.
                    rotate(if (rotateFill) CONIC_START_DEGREES else 0f) { drawCircle(fill, radius) }
                    if (outlined) {
                        val edge = 1.dp.toPx()
                        drawCircle(BlackSwatchEdge, radius - edge / 2, style = Stroke(edge))
                    }
                    if (selected) {
                        val ring = RingWidth.toPx()
                        drawCircle(
                            Tokens.Text,
                            radius + RingGap.toPx() + ring / 2,
                            style = Stroke(ring),
                        )
                    }
                },
    )
}

@Preview
@Composable
private fun Preview_Swatch_States() {
    MarkItPreview {
        Row {
            Swatch(
                SolidColor(Color.White),
                "White",
                selected = true,
                outlined = false,
                onClick = {},
            )
            Swatch(
                SolidColor(Color.Black),
                "Black",
                selected = false,
                outlined = true,
                onClick = {},
            )
        }
    }
}
