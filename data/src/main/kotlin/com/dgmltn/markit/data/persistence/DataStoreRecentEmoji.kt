package com.dgmltn.markit.data.persistence

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import co.touchlab.kermit.Logger
import com.dgmltn.markit.data.redacted
import com.dgmltn.markit.domain.ports.RecentEmoji
import com.dgmltn.markit.domain.ports.withRecent
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen

/**
 * Keeps the recents in [store] as one line per emoji. While they cannot be read they read as none,
 * and reading is tried again after [READ_RETRY_DELAY]; only the first failure of a run is logged.
 */
class DataStoreRecentEmoji(
    private val store: DataStore<Preferences>,
    private val log: Logger = Logger.withTag("DataStoreRecentEmoji"),
) : RecentEmoji {
    override val glyphs: Flow<List<String>> = flow {
        var failing = false
        val reads =
            store.data
                .onEach { failing = false }
                .retryWhen { e, _ ->
                    if (e !is IOException) return@retryWhen false
                    if (!failing) log.w(redacted(e)) { "Could not read the recent emoji" }
                    failing = true
                    emit(emptyPreferences())
                    delay(READ_RETRY_DELAY)
                    true
                }
        emitAll(reads.map { it.glyphs() }.distinctUntilChanged())
    }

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
        val READ_RETRY_DELAY = 5.seconds
    }
}

/**
 * The recents' store over [produceFile], run in [scope]. A corrupt file is replaced by no recents.
 */
fun recentEmojiDataStore(
    scope: CoroutineScope,
    produceFile: () -> File,
): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = produceFile,
    )
