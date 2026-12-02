package com.dgmltn.markit.domain.model

import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

@JvmInline @Serializable value class MarkId(val value: String)

@JvmInline
@Serializable
value class ArgbColor(val argb: Int) {
    companion object {
        val White = ArgbColor(0xFFFFFFFF.toInt())
    }
}

private const val OPAQUE_ALPHA = 0xFF
private const val ALPHA_SHIFT = 24
private const val RGB_MASK = 0x00FFFFFF

/** The colour's alpha as 0..1. */
val ArgbColor.opacity: Float
    get() = (argb ushr ALPHA_SHIFT) / OPAQUE_ALPHA.toFloat()

/** The same colour at [opacity], 0..1. */
fun ArgbColor.withOpacity(opacity: Float): ArgbColor {
    val alpha = (opacity.coerceIn(0f, 1f) * OPAQUE_ALPHA).roundToInt()
    return ArgbColor((alpha shl ALPHA_SHIFT) or (argb and RGB_MASK))
}

@JvmInline @Serializable value class ImageRef(val uri: String)

enum class ArrowHead {
    Filled,
    Open,
    None,
}

enum class TextStyleKind {
    Plain,
    Box,
    Outline,
}
