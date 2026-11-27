package com.dgmltn.markit.data.persistence

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.emptyPreferences
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import co.touchlab.kermit.StaticConfig
import com.dgmltn.markit.data.assertCarriesNoPathOrUri
import java.io.File
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.time.Duration.Companion.minutes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class DataStoreRecentEmojiTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val dir = File(context.cacheDir, "recent-emoji-test").apply { mkdirs() }
    private val file = File(dir, "recent.preferences_pb")

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun nothingRecordedIsNoRecents() = runTest {
        withRecents { assertEquals(emptyList(), it.glyphs.first()) }
    }

    @Test
    fun recordedEmojiComeBackNewestFirstWithoutRepeats() = runTest {
        withRecents {
            it.record("🔥")
            it.record("👀")
            it.record("🔥")

            assertEquals(listOf("🔥", "👀"), it.glyphs.first())
        }
    }

    @Test
    fun recentsOutliveTheStoreThatRecordedThem() = runTest {
        val sequences = listOf("🧑🏽‍🚀", "🇨🇦", "1️⃣", "❤️")
        withRecents { recents -> sequences.forEach { recents.record(it) } }

        withRecents { assertEquals(sequences.reversed(), it.glyphs.first()) }
    }

    @Test
    fun onlyTheSevenNewestAreKept() = runTest {
        withRecents { recents ->
            (1..9).forEach { recents.record("$it") }

            assertEquals((9 downTo 3).map { "$it" }, recents.glyphs.first())
        }
    }

    @Test
    fun aCorruptFileIsReplacedSoRecentsWorkAgain() = runTest {
        file.writeBytes(byteArrayOf(0x7F, 0x00, 0x13, 0x37, 0x42))

        withRecents {
            assertEquals(emptyList(), it.glyphs.first())

            it.record("🔥")

            assertEquals(listOf("🔥"), it.glyphs.first())
        }
    }

    @Test
    fun recentsKeepUpdatingAfterAFailedRead() = runTest {
        val store = FlakyStore()
        val recents = DataStoreRecentEmoji(store)
        val seen = mutableListOf<List<String>>()
        backgroundScope.launch { recents.glyphs.collect { seen += it } }
        runCurrent()
        assertEquals(listOf(emptyList()), seen)

        recents.record("🔥")
        advanceTimeBy(1.minutes)
        runCurrent()

        assertEquals(listOf("🔥"), seen.last())
    }

    @Test
    fun aRunOfFailedReadsIsLoggedOnceUntilAReadSucceeds() = runTest {
        val store = BrokenStore(failures = 3)
        val warnings = mutableListOf<String>()
        val log =
            Logger(
                StaticConfig(
                    logWriterList =
                        listOf(
                            object : LogWriter() {
                                override fun log(
                                    severity: Severity,
                                    message: String,
                                    tag: String,
                                    throwable: Throwable?,
                                ) {
                                    warnings += message
                                }
                            },
                        ),
                ),
            )
        val recents = DataStoreRecentEmoji(store, log)
        backgroundScope.launch { recents.glyphs.collect {} }

        advanceTimeBy(1.minutes)
        runCurrent()
        assertEquals(1, warnings.size, "$warnings")
        assertEquals(1, store.reads)

        store.breakDown(failures = 2)
        advanceTimeBy(1.minutes)
        runCurrent()
        assertEquals(2, warnings.size, "$warnings")
        assertEquals(2, store.reads)
    }

    @Test
    fun aFailedReadIsLoggedWithoutThePath() = runTest {
        val logged = mutableListOf<Throwable>()
        val log =
            Logger(
                StaticConfig(
                    logWriterList =
                        listOf(
                            object : LogWriter() {
                                override fun log(
                                    severity: Severity,
                                    message: String,
                                    tag: String,
                                    throwable: Throwable?,
                                ) {
                                    throwable?.let { logged += it }
                                }
                            },
                        ),
                ),
            )
        val recents = DataStoreRecentEmoji(UnwritableStore(), log)
        backgroundScope.launch { recents.glyphs.collect {} }

        runCurrent()

        assertEquals(1, logged.size)
        assertCarriesNoPathOrUri(logged.single())
    }

    @Test
    fun aFailedRecordCarriesNoPath() = runTest {
        val recents = DataStoreRecentEmoji(UnwritableStore())

        val failure = assertFailsWith<IOException> { recents.record("🔥") }

        assertCarriesNoPathOrUri(failure)
    }

    /** Fails every read and write the way a missing disk does, naming the file. */
    private class UnwritableStore : DataStore<Preferences> {
        override val data: Flow<Preferences> = flow { throw IOException(PATH) }

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences = throw IOException(PATH)

        private companion object {
            const val PATH = "/data/user/0/app/files/datastore/recent.preferences_pb: open failed"
        }
    }

    /**
     * Fails [failures] reads, then reads once and holds until [breakDown], which fails the read in
     * progress and that many more.
     */
    private class BrokenStore(private var failures: Int) : DataStore<Preferences> {
        private val broken = MutableStateFlow(false)
        var reads = 0
            private set

        fun breakDown(failures: Int) {
            this.failures = failures
            broken.value = true
        }

        override val data: Flow<Preferences> = flow {
            if (failures > 0) {
                failures--
                throw IOException("Disk busy")
            }
            reads++
            emit(emptyPreferences())
            broken.first { it }
            broken.value = false
            throw IOException("Disk gone")
        }

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences = transform(emptyPreferences())
    }

    /** Fails its first read, as a store does when the disk briefly cannot be read. */
    private class FlakyStore : DataStore<Preferences> {
        private val current = MutableStateFlow(emptyPreferences())
        private var failNext = true

        override val data: Flow<Preferences> = flow {
            if (failNext) {
                failNext = false
                throw IOException("Disk busy")
            }
            emitAll(current)
        }

        override suspend fun updateData(
            transform: suspend (t: Preferences) -> Preferences,
        ): Preferences = transform(current.value).also { current.value = it }
    }

    /** Runs [block] on a store over [file], made as the app makes it, then closes the store. */
    private suspend fun withRecents(block: suspend (DataStoreRecentEmoji) -> Unit) {
        val job = Job()
        val store = recentEmojiDataStore(CoroutineScope(Dispatchers.IO + job)) { file }
        try {
            block(DataStoreRecentEmoji(store))
        } finally {
            job.cancelAndJoin()
        }
    }
}
