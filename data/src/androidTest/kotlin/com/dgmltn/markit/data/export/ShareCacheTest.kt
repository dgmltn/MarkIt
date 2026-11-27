package com.dgmltn.markit.data.export

import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShareCacheTest {
    private val cache = newCache()

    @AfterTest
    fun tearDown() {
        cache.clear()
    }

    private fun leftover(): File =
        File(cache.directory.apply { mkdirs() }, "left_over.jpg").apply { writeText("old") }

    /** A finished export, as the exporter hands one over. */
    private fun export(extension: String = "jpg"): File =
        cache.newFile(extension).also(cache::adopt)

    private fun files(): Set<File> = cache.directory.listFiles().orEmpty().toSet()

    @Test
    fun leftoversFromAnEarlierRunAreCleared() {
        val old = leftover()

        cache.clearLeftovers()

        assertFalse(old.exists())
    }

    @Test
    fun aNewFileClearsLeftoversFirst() {
        val old = leftover()

        val made = cache.newFile("jpg")

        assertFalse(old.exists())
        assertTrue(made.exists())
    }

    @Test
    fun anAdoptedExportDeletesTheOneItReplaces() {
        export("jpg")

        val made = export("png")

        assertEquals(setOf(made), files())
    }

    @Test
    fun anAdoptedExportKeepsTheOneOnTheClipboard() {
        val copied = export("jpg")
        cache.putOnClipboard(copied)

        export("jpg")
        val made = export("png")

        assertEquals(setOf(copied, made), files())
    }

    @Test
    fun aFileStillBeingWrittenIsNeverDeleted() {
        val writing = cache.newFile("png")

        val made = export("jpg")

        assertEquals(setOf(writing, made), files())
    }

    @Test
    fun anOlderExportAdoptedLateKeepsTheNewerOne() {
        val older = cache.newFile("png")
        val newer = export("jpg")

        cache.adopt(older)

        assertEquals(setOf(older, newer), files())
    }

    @Test
    fun aDiscardedFileIsDeleted() {
        val failed = cache.newFile("jpg")

        cache.discard(failed)

        assertFalse(failed.exists())
    }

    @Test
    fun atMostTwoFinishedExportsAreEverKept() {
        repeat(6) { n ->
            val made = export(if (n % 2 == 0) "jpg" else "png")
            if (n % 3 == 0) cache.putOnClipboard(made)
            assertTrue(files().size <= 2, "after export $n")
        }
    }

    @Test
    fun theNextRunKeepsTheFileOnTheClipboardAndClearsTheRest() {
        val copied = export("jpg")
        cache.putOnClipboard(copied)
        val notCopied = export("png")
        val old = leftover()

        newCache().clearLeftovers()

        assertTrue(copied.exists())
        assertFalse(notCopied.exists())
        assertFalse(old.exists())
    }

    @Test
    fun clearingLeftoversAfterAFileIsMadeKeepsIt() {
        val made = cache.newFile("jpg")

        cache.clearLeftovers()

        assertTrue(made.exists())
    }

    /** Writes the clipboard choice at once, so a second cache sees it straight away. */
    private fun newCache() =
        ShareCache(
            ApplicationProvider.getApplicationContext(),
            CoroutineScope(Dispatchers.Unconfined),
        )
}
