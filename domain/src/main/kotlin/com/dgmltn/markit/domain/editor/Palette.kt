package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.model.ArgbColor

object Palette {
    val Red = ArgbColor(0xFFFF3B30.toInt())
    val Yellow = ArgbColor(0xFFFFD60A.toInt())
    val White = ArgbColor(0xFFFFFFFF.toInt())
    val Black = ArgbColor(0xFF000000.toInt())
    val Blue = ArgbColor(0xFF0A84FF.toInt())
    val Green = ArgbColor(0xFF30D158.toInt())

    val Purple = ArgbColor(0xFFBF5AF2.toInt())

    val swatches: List<ArgbColor> = listOf(Red, Yellow, White, Black, Blue, Green, Purple)
}
