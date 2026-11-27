package com.dgmltn.markit.app.theme

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The base of every preview: the theme on the panel surface, with [padding] around [content]. */
@Suppress("ModifierMissing")
@Composable
fun MarkItPreview(
    padding: Dp = 16.dp,
    content: @Composable BoxScope.() -> Unit,
) {
    MarkItTheme { Surface { Box(modifier = Modifier.padding(padding), content = content) } }
}
