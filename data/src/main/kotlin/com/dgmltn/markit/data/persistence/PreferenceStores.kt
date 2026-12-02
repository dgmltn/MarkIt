package com.dgmltn.markit.data.persistence

import androidx.datastore.core.DataStore
import androidx.datastore.core.handlers.ReplaceFileCorruptionHandler
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import co.touchlab.kermit.Logger
import com.dgmltn.markit.data.redacted
import java.io.File
import java.io.IOException
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.retryWhen

private val READ_RETRY_DELAY = 5.seconds

/** A store over [produceFile], run in [scope]. A corrupt file is replaced by an empty one. */
fun resettableDataStore(
    scope: CoroutineScope,
    produceFile: () -> File,
): DataStore<Preferences> =
    PreferenceDataStoreFactory.create(
        corruptionHandler = ReplaceFileCorruptionHandler { emptyPreferences() },
        scope = scope,
        produceFile = produceFile,
    )

/**
 * Reads that read as empty while they fail and are tried again after [READ_RETRY_DELAY]. Only the
 * first failure of a run is logged, as [message].
 */
internal fun DataStore<Preferences>.readsRetrying(log: Logger, message: String): Flow<Preferences> =
    flow {
        var failing = false
        emitAll(
            data
                .onEach { failing = false }
                .retryWhen { e, _ ->
                    if (e !is IOException) return@retryWhen false
                    if (!failing) log.w(redacted(e)) { message }
                    failing = true
                    emit(emptyPreferences())
                    delay(READ_RETRY_DELAY)
                    true
                },
        )
    }
