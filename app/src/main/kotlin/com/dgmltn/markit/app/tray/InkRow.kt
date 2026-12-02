package com.dgmltn.markit.app.tray

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.domain.editor.Ink
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor

/**
 * The inks as samples of what each would paint, with [selected] ringed. Without [canBlur] the blur
 * dot leaves a gap, so what follows the row stays put.
 */
@Composable
fun InkRow(
    selected: Ink,
    solidColor: ArgbColor,
    highlightColor: ArgbColor,
    canBlur: Boolean,
    onSelect: (Ink) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(modifier.selectableGroup()) {
        DotCell {
            StrokeSwatch(
                ink = Ink.Solid,
                color = solidColor,
                width = 3.dp,
                name = stringResource(R.string.ink_solid),
                selected = selected == Ink.Solid,
                onClick = { onSelect(Ink.Solid) },
            )
        }
        DotCell {
            StrokeSwatch(
                ink = Ink.Highlight,
                color = highlightColor,
                width = 9.dp,
                name = stringResource(R.string.ink_highlight),
                selected = selected == Ink.Highlight,
                onClick = { onSelect(Ink.Highlight) },
            )
        }
        DotCell {
            if (canBlur) {
                BlurSwatch(selected = selected == Ink.Blur, onClick = { onSelect(Ink.Blur) })
            }
        }
    }
}

@Preview
@Composable
private fun Preview_InkRow_Solid() {
    MarkItPreview { InkRow(Ink.Solid, Palette.Red, Palette.Yellow, canBlur = true, onSelect = {}) }
}

@Preview
@Composable
private fun Preview_InkRow_Blur() {
    MarkItPreview { InkRow(Ink.Blur, Palette.Red, Palette.Yellow, canBlur = true, onSelect = {}) }
}

@Preview
@Composable
private fun Preview_InkRow_Arrow() {
    MarkItPreview {
        InkRow(Ink.Highlight, Palette.Yellow, Palette.Yellow, canBlur = false, onSelect = {})
    }
}
