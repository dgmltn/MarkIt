package com.dgmltn.markit.app.tray

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.theme.Tokens

private val DividerHeight = 20.dp

/** A faint line at the start edge, which takes no room. */
internal fun Modifier.trayDivider(): Modifier = drawBehind {
    val x = if (layoutDirection == LayoutDirection.Rtl) size.width else 0f
    val half = DividerHeight.toPx() / 2
    drawLine(
        Tokens.NeutralContainer,
        Offset(x, center.y - half),
        Offset(x, center.y + half),
        1.dp.toPx(),
    )
}
