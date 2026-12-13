package com.dgmltn.markit.app.theme

import android.os.Build
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext

@Composable
fun MarkItTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val accent =
        remember(context) {
            val seed =
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    dynamicDarkColorScheme(context).primary
                } else {
                    Tokens.FallbackAccent
                }
            accentFrom(seed)
        }
    val colorScheme =
        darkColorScheme(
            primary = accent.accent,
            onPrimary = accent.onAccent,
            primaryContainer = accent.container,
            background = Tokens.Background,
            onBackground = Tokens.Text,
            surface = Tokens.Panel,
            onSurface = Tokens.Text,
            surfaceVariant = Tokens.NeutralContainer,
            onSurfaceVariant = Tokens.Muted,
        )
    CompositionLocalProvider(LocalAccent provides accent) {
        MaterialTheme(colorScheme = colorScheme, content = content)
    }
}

object MarkItTheme {
    val typography = MarkItTypography
}
