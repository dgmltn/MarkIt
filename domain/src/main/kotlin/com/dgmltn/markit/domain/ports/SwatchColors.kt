package com.dgmltn.markit.domain.ports

import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.withOpacity
import kotlinx.coroutines.flow.Flow

/** The colours the trays offer, which the person can replace. They stay on the device. */
interface SwatchColors {
    /** As many as [DEFAULT_SWATCHES], all opaque. */
    val colors: Flow<List<ArgbColor>>

    /** Whether the tip that a colour can be replaced has been shown. */
    val hintSeen: Flow<Boolean>

    suspend fun replace(index: Int, color: ArgbColor)

    suspend fun markHintSeen()
}

/** How many of the swatches come before those of the Pen and Arrow, which have less room. */
const val EXTRA_SWATCHES = 3

val DEFAULT_SWATCHES: List<ArgbColor> =
    listOf(Palette.White, Palette.Green, Palette.Purple) +
        listOf(Palette.Red, Palette.Yellow, Palette.Black, Palette.Blue)

/** These swatches with the one at [index] replaced by [color], made opaque. */
fun List<ArgbColor>.withSwatch(index: Int, color: ArgbColor): List<ArgbColor> =
    mapIndexed { i, old ->
        if (i == index) color.withOpacity(1f) else old
    }
