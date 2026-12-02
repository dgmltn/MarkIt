package com.dgmltn.markit.app.tray

import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens

private const val DISABLED_ALPHA = 0.38f
private val SwatchSize = 30.dp
private val RingGap = 3.dp
private val RingWidth = 2.dp
internal val BlackSwatchEdge = Color(0xFF4A4E56)

/**
 * A [SwatchSize] colour dot in a 44dp target, ringed when [selected]. [outlined] edges a dark fill
 * so it shows on the panel; [enabled] false dims it and ignores taps.
 */
@Composable
fun Swatch(
    fill: Brush,
    name: String,
    selected: Boolean,
    outlined: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    SwatchFrame(name, selected, onClick, modifier, enabled, onLongClick) { radius ->
        drawCircle(fill, radius)
        if (outlined) drawSwatchEdge(radius)
    }
}

/**
 * A choice in a 44dp target, ringed when [selected], showing what [draw] puts in its radius. A hold
 * runs [onLongClick], which changes the colour.
 */
@Composable
internal fun SwatchFrame(
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
    draw: DrawScope.(radius: Float) -> Unit,
) {
    Spacer(
        modifier =
            modifier
                .size(44.dp)
                .graphicsLayer { alpha = if (enabled) 1f else DISABLED_ALPHA }
                .clip(CircleShape)
                .combinedClickable(
                    enabled = enabled,
                    role = Role.RadioButton,
                    onLongClickLabel = onLongClick?.let { stringResource(R.string.change_color) },
                    onLongClick = onLongClick,
                    onClick = onClick,
                )
                .semantics {
                    contentDescription = name
                    this.selected = selected
                }
                .drawBehind {
                    val radius = SwatchSize.toPx() / 2
                    draw(radius)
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

internal fun DrawScope.drawSwatchEdge(radius: Float) {
    val edge = 1.dp.toPx()
    drawCircle(BlackSwatchEdge, radius - edge / 2, style = Stroke(edge))
}

@Preview
@Composable
private fun Preview_SwatchFrame() {
    MarkItPreview {
        Row {
            SwatchFrame("Edge", selected = false, onClick = {}) { drawSwatchEdge(it) }
            SwatchFrame("Edge", selected = true, onClick = {}) { drawSwatchEdge(it) }
        }
    }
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
