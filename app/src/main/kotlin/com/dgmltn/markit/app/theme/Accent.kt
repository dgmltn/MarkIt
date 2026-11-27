package com.dgmltn.markit.app.theme

import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.isLight
import kotlin.math.roundToInt

data class Accent(val accent: Color, val onAccent: Color, val container: Color)

private const val CONTAINER_ACCENT_SHARE = 0.2f
private const val MAX_CHANNEL = 255f

fun accentFrom(accent: Color): Accent {
    val onAccent = if (ArgbColor(accent.toArgb()).isLight) Tokens.Background else Color.White
    return Accent(accent, onAccent, accent.tintedOver(Tokens.NeutralContainer))
}

private fun Color.tintedOver(base: Color): Color =
    Color(
        red = blend(red, base.red),
        green = blend(green, base.green),
        blue = blend(blue, base.blue),
    )

private fun blend(accent: Float, base: Float): Int =
    (CONTAINER_ACCENT_SHARE * accent * MAX_CHANNEL +
            (1 - CONTAINER_ACCENT_SHARE) * base * MAX_CHANNEL)
        .roundToInt()

val LocalAccent = staticCompositionLocalOf { accentFrom(Tokens.FallbackAccent) }
