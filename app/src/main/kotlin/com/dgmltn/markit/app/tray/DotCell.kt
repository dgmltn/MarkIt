package com.dgmltn.markit.app.tray

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.domain.editor.Palette

/** How many dots a tray's top row has, each in an equal share of its width. */
internal const val DOTS = 7

/** An equal share of the row with [dot] in its middle, or empty to keep its place. */
@Composable
internal fun RowScope.DotCell(
    modifier: Modifier = Modifier,
    dot: @Composable () -> Unit = {},
) {
    Box(modifier.weight(1f), contentAlignment = Alignment.Center) { dot() }
}

@Preview
@Composable
private fun Preview_DotCell() {
    MarkItPreview {
        Row {
            for (color in Palette.swatches) {
                DotCell { ColorSwatch(color, selected = false, onClick = {}) }
            }
        }
    }
}
