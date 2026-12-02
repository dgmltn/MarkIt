package com.dgmltn.markit.app.tray

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.Ink
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.editor.ToolStyle
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.ports.EXTRA_SWATCHES
import kotlinx.collections.immutable.ImmutableList

/**
 * The Pen and Arrow tray: the inks and the swatches but the extras above the thickness slider,
 * which previews each step with [onWidthChange] and settles with [onWidthCommit]. [color] is the
 * one in use, and [solidColor] and [highlightColor] what those inks would paint, all opaque. Blur
 * has no colour, so it turns the swatches off.
 */
@Composable
fun DrawTray(
    ink: Ink,
    color: ArgbColor,
    solidColor: ArgbColor,
    highlightColor: ArgbColor,
    canBlur: Boolean,
    swatches: ImmutableList<ArgbColor>,
    onReplaceSwatch: (Int, ArgbColor) -> Unit,
    widthDp: Float,
    thicknessDescription: String,
    onInkChange: (Ink) -> Unit,
    onColorChange: (ArgbColor) -> Unit,
    onWidthChange: (Float) -> Unit,
    onWidthCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    val paints = ink != Ink.Blur
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            InkRow(
                selected = ink,
                solidColor = solidColor,
                highlightColor = highlightColor,
                canBlur = canBlur,
                onSelect = onInkChange,
                modifier = Modifier.weight(EXTRA_SWATCHES.toFloat()),
            )
            SwatchRow(
                swatches = swatches,
                selected = color.takeIf { paints },
                onSelect = onColorChange,
                onReplace = onReplaceSwatch,
                modifier = Modifier.weight((DOTS - EXTRA_SWATCHES).toFloat()).trayDivider(),
                enabled = paints,
                withExtras = false,
            )
        }
        ThicknessSlider(
            widthDp = widthDp,
            onWidthChange = { it?.let(onWidthChange) },
            onWidthCommit = { it?.let(onWidthCommit) },
            color = if (paints) Color(color.argb) else Tokens.Text,
            contentDescription = thicknessDescription,
        )
    }
}

@Composable
private fun PreviewTray(
    ink: Ink,
    color: ArgbColor,
    canBlur: Boolean = true,
) {
    MarkItPreview {
        DrawTray(
            ink = ink,
            color = color,
            solidColor = Palette.Red,
            highlightColor = Palette.Yellow,
            canBlur = canBlur,
            swatches = DefaultSwatches,
            onReplaceSwatch = { _, _ -> },
            widthDp = ToolStyle.DEFAULT_WIDTH_DP,
            thicknessDescription = "Thickness",
            onInkChange = {},
            onColorChange = {},
            onWidthChange = {},
            onWidthCommit = {},
        )
    }
}

@Preview(widthDp = 360)
@Composable
private fun Preview_DrawTray_Solid() {
    PreviewTray(Ink.Solid, Palette.Red)
}

@Preview(widthDp = 360)
@Composable
private fun Preview_DrawTray_Highlight() {
    PreviewTray(Ink.Highlight, Palette.Yellow)
}

@Preview(widthDp = 360)
@Composable
private fun Preview_DrawTray_Blur() {
    PreviewTray(Ink.Blur, Palette.Red)
}

@Preview(widthDp = 360)
@Composable
private fun Preview_DrawTray_Arrow() {
    PreviewTray(Ink.Solid, Palette.Yellow, canBlur = false)
}
