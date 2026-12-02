package com.dgmltn.markit.data.persistence

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.assertCarriesNoPathOrUri
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import com.dgmltn.markit.domain.ports.withSwatch
import java.io.File
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DataStoreSwatchColorsTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dir = File(context.cacheDir, "swatches-test").apply { mkdirs() }
    private val file = File(dir, "swatches.preferences_pb")
    private val teal = ArgbColor(0xFF008080.toInt())

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    private suspend fun withStore(block: suspend (DataStore<Preferences>) -> Unit) {
        val job = Job()
        try {
            block(resettableDataStore(CoroutineScope(Dispatchers.IO + job)) { file })
        } finally {
            job.cancelAndJoin()
        }
    }

    @Test
    fun nothingStoredIsTheDefaultsWithTheHintUnseen() = runTest {
        withStore {
            val swatches = DataStoreSwatchColors(it)
            assertEquals(DEFAULT_SWATCHES, swatches.colors.first())
            assertFalse(swatches.hintSeen.first())
        }
    }

    @Test
    fun replacedColoursAndTheSeenHintOutliveTheStore() = runTest {
        withStore {
            val swatches = DataStoreSwatchColors(it)
            swatches.replace(3, teal)
            swatches.replace(0, Palette.Black)
            swatches.markHintSeen()
        }

        withStore {
            val swatches = DataStoreSwatchColors(it)
            assertEquals(
                DEFAULT_SWATCHES.withSwatch(3, teal).withSwatch(0, Palette.Black),
                swatches.colors.first(),
            )
            assertTrue(swatches.hintSeen.first())
        }
    }

    @Test
    fun aDamagedOrWrongSizedValueReadsAsTheDefaults() = runTest {
        for (bad in listOf("", "1,2", "a,b,c,d,e,f,g")) {
            withStore { store ->
                store.edit { it[stringPreferencesKey("swatches")] = bad }
                assertEquals(DEFAULT_SWATCHES, DataStoreSwatchColors(store).colors.first(), bad)
            }
        }
    }

    @Test
    fun aCorruptFileIsReplacedSoSwatchesWorkAgain() = runTest {
        file.writeBytes(byteArrayOf(0x7F, 0x00, 0x13, 0x37, 0x42))

        withStore {
            val swatches = DataStoreSwatchColors(it)
            swatches.replace(6, teal)
            assertEquals(teal, swatches.colors.first()[6])
        }
    }

    @Test
    fun anUnreadableStoreReadsAsTheDefaultsAndAFailedWriteCarriesNoPath() = runTest {
        val swatches = DataStoreSwatchColors(UnusableStore())

        assertEquals(DEFAULT_SWATCHES, swatches.colors.first())
        assertCarriesNoPathOrUri(assertFailsWith<IOException> { swatches.replace(0, teal) })
        assertCarriesNoPathOrUri(assertFailsWith<IOException> { swatches.markHintSeen() })
    }

    private class UnusableStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw IOException(PATH) }

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences {
            transform(emptyPreferences())
            throw IOException(PATH)
        }

        private companion object {
            const val PATH = "/data/user/0/app/files/datastore/swatches.preferences_pb: failed"
        }
    }
}
