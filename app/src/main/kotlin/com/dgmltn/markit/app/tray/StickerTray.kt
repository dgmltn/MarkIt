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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.editor.StickerDefaults
import com.dgmltn.markit.domain.model.ArgbColor

/**
 * The selected sticker's tray: outline colours above the outline width slider, whose left end is no
 * outline (a null [outlineWidthDp]). The slider previews with [onWidthChange] and settles with
 * [onWidthCommit]; the colours are dimmed while there is no outline.
 */
@Composable
fun StickerTray(
    outlineColor: ArgbColor,
    outlineWidthDp: Float?,
    onOutlineColorChange: (ArgbColor) -> Unit,
    onWidthChange: (Float?) -> Unit,
    onWidthCommit: (Float?) -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickingColor by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ColorRow(
            selected = outlineColor,
            onSelect = onOutlineColorChange,
            onCustomColor = { pickingColor = true },
            enabled = outlineWidthDp != null,
        )
        ThicknessSlider(
            widthDp = outlineWidthDp,
            onWidthChange = onWidthChange,
            onWidthCommit = onWidthCommit,
            color = Tokens.Text,
            contentDescription = stringResource(R.string.outline_width),
            valueRange = StickerDefaults.MIN_OUTLINE_WIDTH_DP..StickerDefaults.MAX_OUTLINE_WIDTH_DP,
            noneStopLabel = stringResource(R.string.no_outline),
        )
    }
    if (pickingColor) {
        ColorPickerDialog(
            initial = outlineColor,
            onConfirm = {
                onOutlineColorChange(it)
                pickingColor = false
            },
            onDismiss = { pickingColor = false },
        )
    }
}

@Preview
@Composable
private fun Preview_StickerTray_OutlineOn() {
    MarkItPreview {
        StickerTray(
            outlineColor = Palette.White,
            outlineWidthDp = StickerDefaults.OUTLINE_WIDTH_DP,
            onOutlineColorChange = {},
            onWidthChange = {},
            onWidthCommit = {},
        )
    }
}

@Preview
@Composable
private fun Preview_StickerTray_CustomColor() {
    MarkItPreview {
        StickerTray(
            outlineColor = ArgbColor(0xFF8E44AD.toInt()),
            outlineWidthDp = StickerDefaults.OUTLINE_WIDTH_DP,
            onOutlineColorChange = {},
            onWidthChange = {},
            onWidthCommit = {},
        )
    }
}

@Preview
@Composable
private fun Preview_StickerTray_NoOutline() {
    MarkItPreview {
        StickerTray(
            outlineColor = Palette.Red,
            outlineWidthDp = null,
            onOutlineColorChange = {},
            onWidthChange = {},
            onWidthCommit = {},
        )
    }
}
