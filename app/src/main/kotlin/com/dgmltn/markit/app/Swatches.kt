package com.dgmltn.markit.app

import co.touchlab.kermit.Logger
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.Tool
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import com.dgmltn.markit.domain.ports.SwatchColors
import java.io.IOException
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val log = Logger.withTag("Swatches")

/** The tools whose tray shows swatches as soon as they are picked. */
private val SwatchTools = setOf(Tool.Pen, Tool.Arrow, Tool.Text)

/**
 * The colours the trays offer, kept in [stored], and the one-time tip that they can be replaced.
 */
class Swatches(
    private val stored: SwatchColors,
    private val scope: CoroutineScope,
    private val onIntent: (EditorIntent) -> Unit,
) {
    val colors: StateFlow<ImmutableList<ArgbColor>> =
        stored.colors
            .map { it.toImmutableList() }
            .stateIn(
                scope,
                SharingStarted.WhileSubscribed(),
                DEFAULT_SWATCHES.toImmutableList(),
            )

    private var checkedHint = false

    /** The stored colours, for a photo being opened. */
    suspend fun load(): List<ArgbColor> = stored.colors.first()

    /** Offers [color] in place of the one at [index] from now on. */
    fun replace(index: Int, color: ArgbColor) {
        val old = colors.value[index]
        scope.launch {
            orLogged {
                stored.replace(index, color)
                onIntent(EditorIntent.SwatchReplaced(old, color))
            }
        }
    }

    fun toolSelected(tool: Tool) {
        if (checkedHint || tool !in SwatchTools) return
        checkedHint = true
        scope.launch {
            if (stored.hintSeen.first()) return@launch
            onIntent(EditorIntent.ShowSwatchHint)
            orLogged { stored.markHintSeen() }
        }
    }
}

/** Runs [write], logging rather than failing when the swatches cannot be stored. */
private suspend fun orLogged(write: suspend () -> Unit) {
    try {
        write()
    } catch (e: IOException) {
        log.w(e) { "Could not store the swatches" }
    }
}
