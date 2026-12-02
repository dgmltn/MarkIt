package com.dgmltn.markit.domain.model

import com.dgmltn.markit.domain.editor.Palette
import kotlin.test.Test
import kotlin.test.assertEquals

internal class ContrastTest {
    @Test
    fun lightColoursTakeDarkContentAndDarkOnesWhite() {
        val light = Palette.swatches.associateWith { it.isLight }

        assertEquals(
            mapOf(
                Palette.Red to false,
                Palette.Yellow to true,
                Palette.White to true,
                Palette.Black to false,
                Palette.Blue to false,
                Palette.Green to true,
                Palette.Purple to false,
            ),
            light,
        )
    }

    @Test
    fun aGreyJustAboveTheThresholdIsLightAndJustBelowIsNot() {
        assertEquals(true, ArgbColor(0xFF8D8D8D.toInt()).isLight)
        assertEquals(false, ArgbColor(0xFF8C8C8C.toInt()).isLight)
    }
}
