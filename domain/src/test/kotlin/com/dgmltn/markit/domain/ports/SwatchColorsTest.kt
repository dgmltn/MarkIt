package com.dgmltn.markit.domain.ports

import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor
import kotlin.test.Test
import kotlin.test.assertEquals

class SwatchColorsTest {
    @Test
    fun theExtrasStartWithWhiteAndThePensFourFollow() {
        assertEquals(Palette.White, DEFAULT_SWATCHES.first())
        assertEquals(
            listOf(Palette.Red, Palette.Yellow, Palette.Black, Palette.Blue),
            DEFAULT_SWATCHES.drop(EXTRA_SWATCHES),
        )
        assertEquals(3, EXTRA_SWATCHES)
    }

    @Test
    fun replacingChangesOnlyThatSwatch() {
        val teal = ArgbColor(0xFF008080.toInt())

        val replaced = DEFAULT_SWATCHES.withSwatch(4, teal)

        assertEquals(teal, replaced[4])
        assertEquals(DEFAULT_SWATCHES - Palette.Yellow, replaced - teal)
    }

    @Test
    fun aSwatchIsKeptOpaque() {
        val replaced = DEFAULT_SWATCHES.withSwatch(0, ArgbColor(0x80112233.toInt()))

        assertEquals(ArgbColor(0xFF112233.toInt()), replaced[0])
    }

    @Test
    fun anIndexOutsideTheSetChangesNothing() {
        assertEquals(DEFAULT_SWATCHES, DEFAULT_SWATCHES.withSwatch(7, Palette.Red))
    }
}
