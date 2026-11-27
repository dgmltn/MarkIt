package com.dgmltn.markit.app.tray

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.MarkItPreview

private val RainbowStops =
    listOf(
        Color(0xFFFF3B30),
        Color(0xFFFFD60A),
        Color(0xFF30D158),
        Color(0xFF0A84FF),
        Color(0xFFBF5AF2),
        Color(0xFFFF3B30),
    )

/** The rainbow swatch that opens the colour picker; ringed when [selected]. */
@Composable
fun CustomColorSwatch(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    Swatch(
        fill = Brush.sweepGradient(RainbowStops),
        name = stringResource(R.string.color_custom),
        selected = selected,
        outlined = false,
        onClick = onClick,
        modifier = modifier,
        rotateFill = true,
        enabled = enabled,
    )
}

@Preview
@Composable
private fun Preview_CustomColorSwatch() {
    MarkItPreview {
        Row {
            CustomColorSwatch(selected = false, onClick = {})
            CustomColorSwatch(selected = true, onClick = {})
            CustomColorSwatch(selected = true, onClick = {}, enabled = false)
        }
    }
}
