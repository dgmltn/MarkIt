package com.dgmltn.markit.app.tray

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.domain.editor.Ink
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.withOpacity

private const val REACH = 0.62f
private const val SWING = 0.9f
private val HaloWidth = 2.dp

/**
 * A short squiggle, [width] wide, of what [ink] paints in [color]; ringed when [selected]. Black is
 * edged so it shows on the panel.
 */
@Composable
internal fun StrokeSwatch(
    ink: Ink,
    color: ArgbColor,
    width: Dp,
    name: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SwatchFrame(name, selected, onClick, modifier) { radius ->
        val reach = radius * REACH
        val squiggle =
            Path().apply {
                moveTo(center.x - reach, center.y + reach / 2)
                cubicTo(
                    center.x - reach / 2,
                    center.y - reach * 2 * SWING,
                    center.x + reach / 2,
                    center.y + reach * 2 * SWING,
                    center.x + reach,
                    center.y - reach / 2,
                )
            }
        if (color == Palette.Black) {
            val halo = Stroke((width + HaloWidth).toPx(), cap = StrokeCap.Round)
            drawPath(squiggle, BlackSwatchEdge, style = halo)
        }
        drawPath(
            squiggle,
            Color(color.withOpacity(ink.opacity).argb),
            style = Stroke(width.toPx(), cap = StrokeCap.Round),
        )
    }
}

@Preview
@Composable
private fun Preview_StrokeSwatch() {
    MarkItPreview {
        Row {
            StrokeSwatch(Ink.Solid, Palette.Red, 3.dp, "Solid", selected = true, onClick = {})
            StrokeSwatch(Ink.Solid, Palette.Black, 3.dp, "Solid", selected = false, onClick = {})
            StrokeSwatch(Ink.Highlight, Palette.Yellow, 9.dp, "Hi", selected = false, onClick = {})
            StrokeSwatch(Ink.Highlight, Palette.Black, 9.dp, "Hi", selected = true, onClick = {})
        }
    }
}
