package com.dgmltn.markit.domain.model

private const val RED_WEIGHT = 0.299f
private const val GREEN_WEIGHT = 0.587f
private const val BLUE_WEIGHT = 0.114f
private const val MAX_CHANNEL = 255f
private const val BYTE = 0xFF
private const val RED_SHIFT = 16
private const val GREEN_SHIFT = 8
private const val DARK_ON_COLOUR_LUMINANCE = 0.55f

/** Whether dark content reads better than white on this colour, judged by its luminance. */
val ArgbColor.isLight: Boolean
    get() {
        val red = (argb shr RED_SHIFT) and BYTE
        val green = (argb shr GREEN_SHIFT) and BYTE
        val blue = argb and BYTE
        val luminance = (RED_WEIGHT * red + GREEN_WEIGHT * green + BLUE_WEIGHT * blue) / MAX_CHANNEL
        return luminance > DARK_ON_COLOUR_LUMINANCE
    }
