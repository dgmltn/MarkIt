package com.dgmltn.markit.app.tray

import androidx.compose.foundation.layout.Row
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens

private const val CELLS = 5

/** The pixelated swatch that makes the Pen paint blur; ringed when [selected]. */
@Composable
fun BlurSwatch(
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    SwatchFrame(stringResource(R.string.ink_blur), selected, onClick, modifier) {
        drawCheckerboard(it)
    }
}

private fun DrawScope.drawCheckerboard(radius: Float) {
    val circle = Path().apply { addOval(Rect(center, radius)) }
    val cell = 2 * radius / CELLS
    val corner = center - Offset(radius, radius)
    clipPath(circle) {
        drawRect(Tokens.Disabled)
        for (index in 0 until CELLS * CELLS step 2) {
            val at = Offset((index % CELLS) * cell, (index / CELLS) * cell)
            drawRect(Tokens.Text, corner + at, Size(cell, cell))
        }
    }
}

@Preview
@Composable
private fun Preview_BlurSwatch() {
    MarkItPreview {
        Row {
            BlurSwatch(selected = false, onClick = {})
            BlurSwatch(selected = true, onClick = {})
        }
    }
}
