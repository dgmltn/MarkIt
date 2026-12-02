package com.dgmltn.markit.data.persistence

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import co.touchlab.kermit.Logger
import com.dgmltn.markit.data.redacted
import com.dgmltn.markit.domain.ports.RecentEmoji
import com.dgmltn.markit.domain.ports.withRecent
import java.io.IOException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/**
 * Keeps the recents in [store] as one line per emoji. While they cannot be read they read as none,
 * and reading is tried again after [READ_RETRY_DELAY]; only the first failure of a run is logged.
 */
class DataStoreRecentEmoji(
    private val store: DataStore<Preferences>,
    private val log: Logger = Logger.withTag("DataStoreRecentEmoji"),
) : RecentEmoji {
    override val glyphs: Flow<List<String>> =
        store
            .readsRetrying(log, "Could not read the recent emoji")
            .map { it.glyphs() }
            .distinctUntilChanged()

    /** @throws IOException, carrying no path, when the recents cannot be written. */
    override suspend fun record(glyph: String) {
        try {
            store.edit { it[KEY] = it.glyphs().withRecent(glyph).joinToString(SEPARATOR) }
        } catch (e: IOException) {
            throw IOException("Could not write the recent emoji", redacted(e))
        }
    }

    private fun Preferences.glyphs(): List<String> =
        this[KEY]?.split(SEPARATOR)?.filter { it.isNotEmpty() }.orEmpty()

    private companion object {
        val KEY = stringPreferencesKey("recent_emoji")
        const val SEPARATOR = "\n"
    }
}
