package com.dgmltn.markit.data.persistence

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import co.touchlab.kermit.Logger
import com.dgmltn.markit.data.redacted
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import com.dgmltn.markit.domain.ports.SwatchColors
import com.dgmltn.markit.domain.ports.withSwatch
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Keeps the swatches in [store]. Any it cannot read in full read as the defaults. */
class DataStoreSwatchColors(
    private val store: DataStore<Preferences>,
    log: Logger = Logger.withTag("DataStoreSwatchColors"),
) : SwatchColors {
    private val reads = store.readsRetrying(log, "Could not read the swatches")

    override val colors: Flow<List<ArgbColor>> = reads.map { it.colors() }.distinctUntilChanged()

    override val hintSeen: Flow<Boolean> =
        reads.map { it[HINT_SEEN] == true }.distinctUntilChanged()

    /** @throws IOException, carrying no path, when the swatches cannot be written. */
    override suspend fun replace(index: Int, color: ArgbColor) {
        write { prefs ->
            val replaced = prefs.colors().withSwatch(index, color)
            prefs[SWATCHES] = replaced.joinToString(SEPARATOR) { it.argb.toString() }
        }
    }

    /** @throws IOException, carrying no path, when it cannot be written. */
    override suspend fun markHintSeen() {
        write { it[HINT_SEEN] = true }
    }

    private suspend fun write(change: (MutablePreferences) -> Unit) {
        try {
            store.edit { change(it) }
        } catch (e: IOException) {
            throw IOException("Could not write the swatches", redacted(e))
        }
    }

    private fun Preferences.colors(): List<ArgbColor> =
        this[SWATCHES]
            ?.split(SEPARATOR)
            ?.mapNotNull { it.toIntOrNull()?.let(::ArgbColor) }
            ?.takeIf { it.size == DEFAULT_SWATCHES.size } ?: DEFAULT_SWATCHES

    private companion object {
        val SWATCHES = stringPreferencesKey("swatches")
        val HINT_SEEN = booleanPreferencesKey("swatch_hint_seen")
        const val SEPARATOR = ","
    }
}
