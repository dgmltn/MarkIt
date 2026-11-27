package com.dgmltn.markit.app.tray

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor

/**
 * The palette swatches and the rainbow custom swatch. The custom swatch carries the ring when
 * [selected] is not a palette colour; [enabled] false dims every swatch and ignores taps.
 */
@Composable
fun ColorRow(
    selected: ArgbColor,
    onSelect: (ArgbColor) -> Unit,
    onCustomColor: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Row(
        modifier = modifier.fillMaxWidth().height(44.dp).selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        for (color in Palette.swatches) {
            Swatch(
                fill = SolidColor(Color(color.argb)),
                name = stringResource(color.nameRes),
                selected = color == selected,
                outlined = color == Palette.Black,
                onClick = { onSelect(color) },
                enabled = enabled,
            )
        }
        CustomColorSwatch(
            selected = selected !in Palette.swatches,
            onClick = onCustomColor,
            enabled = enabled,
        )
    }
}

@get:StringRes
private val ArgbColor.nameRes: Int
    get() =
        when (this) {
            Palette.Red -> R.string.color_red
            Palette.Yellow -> R.string.color_yellow
            Palette.White -> R.string.color_white
            Palette.Black -> R.string.color_black
            Palette.Blue -> R.string.color_blue
            Palette.Green -> R.string.color_green
            else -> R.string.color_custom
        }

@Preview
@Composable
private fun Preview_ColorRow_Red() {
    MarkItPreview { ColorRow(selected = Palette.Red, onSelect = {}, onCustomColor = {}) }
}

@Preview
@Composable
private fun Preview_ColorRow_Black() {
    MarkItPreview { ColorRow(selected = Palette.Black, onSelect = {}, onCustomColor = {}) }
}

@Preview
@Composable
private fun Preview_ColorRow_Custom() {
    MarkItPreview {
        ColorRow(
            selected = ArgbColor(0xFF8E44AD.toInt()),
            onSelect = {},
            onCustomColor = {},
        )
    }
}

@Preview
@Composable
private fun Preview_ColorRow_Disabled() {
    MarkItPreview {
        ColorRow(selected = Palette.White, onSelect = {}, onCustomColor = {}, enabled = false)
    }
}
