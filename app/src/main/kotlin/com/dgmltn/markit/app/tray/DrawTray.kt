package com.dgmltn.markit.app.tray

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.editor.ToolStyle
import com.dgmltn.markit.domain.model.ArgbColor

/**
 * The Pen and Arrow tray: colour swatches above the thickness slider, which previews each step with
 * [onWidthChange] and settles with [onWidthCommit].
 */
@Composable
fun DrawTray(
    color: ArgbColor,
    widthDp: Float,
    thicknessDescription: String,
    onColorChange: (ArgbColor) -> Unit,
    onWidthChange: (Float) -> Unit,
    onWidthCommit: (Float) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickingColor by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ColorRow(
            selected = color,
            onSelect = onColorChange,
            onCustomColor = { pickingColor = true },
        )
        ThicknessSlider(
            widthDp = widthDp,
            onWidthChange = { it?.let(onWidthChange) },
            onWidthCommit = { it?.let(onWidthCommit) },
            color = Color(color.argb),
            contentDescription = thicknessDescription,
        )
    }
    if (pickingColor) {
        ColorPickerDialog(
            initial = color,
            onConfirm = {
                onColorChange(it)
                pickingColor = false
            },
            onDismiss = { pickingColor = false },
        )
    }
}

@Preview
@Composable
private fun Preview_DrawTray_Pen() {
    MarkItPreview {
        DrawTray(
            color = Palette.Red,
            widthDp = ToolStyle.DEFAULT_WIDTH_DP,
            thicknessDescription = "Pen thickness",
            onColorChange = {},
            onWidthChange = {},
            onWidthCommit = {},
        )
    }
}

@Preview
@Composable
private fun Preview_DrawTray_Arrow() {
    MarkItPreview {
        DrawTray(
            color = Palette.Yellow,
            widthDp = ToolStyle.DEFAULT_WIDTH_DP,
            thicknessDescription = "Arrow thickness",
            onColorChange = {},
            onWidthChange = {},
            onWidthCommit = {},
        )
    }
}
