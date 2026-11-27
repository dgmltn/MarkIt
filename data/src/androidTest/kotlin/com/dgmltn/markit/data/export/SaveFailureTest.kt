package com.dgmltn.markit.data.export

import android.content.ContentResolver
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.assertCarriesNoPathOrUri
import com.dgmltn.markit.domain.ports.ExportedImage
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.Assume.assumeTrue
import org.junit.runner.RunWith

/** Saves forced down the pre-API-29 file path into a test album, and MediaStore saves that fail. */
@RunWith(AndroidJUnit4::class)
class SaveFailureTest {
    private val fixtures = ExportFixtures(ApplicationProvider.getApplicationContext())
    private val resolver = fixtures.context.contentResolver
    private val album =
        File(fixtures.context.getExternalFilesDir(Environment.DIRECTORY_PICTURES), "MarkIt-test")
    private val export =
        fixtures.write("MarkIt_savetest_${System.nanoTime()}.jpg", ByteArray(BYTES) { it.toByte() })
    private val image = ExportedImage(export.path, "image/jpeg", 10, 10)
    private val saved = mutableListOf<Uri>()

    @AfterTest
    fun tearDown() {
        saved.forEach { resolver.delete(it, null, null) }
        rowsNamedLikeTheExport().forEach { resolver.delete(it, null, null) }
        album.deleteRecursively()
        fixtures.clear()
    }

    @Test
    fun aFileSaveThatFailsPartWayLeavesNothingInTheAlbum() = runTest {
        val saver = AndroidImageSaver(fixtures.context, album) { failingPartWay(IOException(PATH)) }

        assertFailsWith<IOException> { saver.saveToGallery(image) }

        assertEquals(emptyList(), album.listFiles().orEmpty().map { it.name })
    }

    @Test
    fun aFileSaveThatFailsWithAnyErrorLeavesNothingInTheAlbum() = runTest {
        val saver =
            AndroidImageSaver(fixtures.context, album) { failingPartWay(IllegalStateException()) }

        assertFailsWith<IllegalStateException> { saver.saveToGallery(image) }

        assertEquals(emptyList(), album.listFiles().orEmpty().map { it.name })
    }

    /** From API 29 MediaStore refuses a row for a file the app wrote itself. */
    @Test
    fun aFileSaveThatMediaStoreRefusesLeavesNothingInTheAlbum() = runTest {
        assumeTrue(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val saver = AndroidImageSaver(fixtures.context, album, File::inputStream)

        assertFailsWith<IllegalArgumentException> { saver.saveToGallery(image) }

        assertEquals(emptyList(), album.listFiles().orEmpty().map { it.name })
    }

    /** Only an API 26-28 device lets the app index a file it wrote; elsewhere this is skipped. */
    @Test
    fun aFileSaveReturnsAMediaStoreUriLikeAMediaStoreSave() = runTest {
        assumeTrue(Build.VERSION.SDK_INT < Build.VERSION_CODES.Q)
        val saver = AndroidImageSaver(fixtures.context, album, File::inputStream)

        val uri = Uri.parse(saver.saveToGallery(image).value).also { saved += it }

        assertEquals(ContentResolver.SCHEME_CONTENT, uri.scheme)
        assertEquals(MediaStore.AUTHORITY, uri.authority)
        val bytes = resolver.openInputStream(uri).use { it!!.readBytes() }
        assertTrue(bytes.contentEquals(export.readBytes()))
    }

    @Test
    fun aMediaStoreSaveRefusedPartWayLeavesNoPendingRow() = runTest {
        val saver =
            AndroidImageSaver(fixtures.context, null) { failingPartWay(SecurityException(PATH)) }

        assertFailsWith<SecurityException> { saver.saveToGallery(image) }

        assertEquals(emptyList(), rowsNamedLikeTheExport())
    }

    @Test
    fun aMediaStoreSaveThatFailsWithAnyErrorLeavesNoPendingRow() = runTest {
        val saver =
            AndroidImageSaver(fixtures.context, null) { failingPartWay(IllegalStateException()) }

        assertFailsWith<IllegalStateException> { saver.saveToGallery(image) }

        assertEquals(emptyList(), rowsNamedLikeTheExport())
    }

    /** From API 29 only the MediaStore path can get as far as committing the photo. */
    @Test
    fun aSaveCancelledWhileCopyingLeavesNoPhoto() {
        val albums =
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) listOf(null) else listOf(album)
        for (album in albums) {
            runBlocking {
                val save =
                    launch(Dispatchers.Default, start = CoroutineStart.LAZY) {
                        AndroidImageSaver(fixtures.context, album) {
                                cancelling(it, coroutineContext.job)
                            }
                            .saveToGallery(image)
                    }
                save.start()
                save.join()
                assertTrue(save.isCancelled)
            }

            assertEquals(emptyList(), this.album.listFiles().orEmpty().map { it.name })
            assertEquals(emptyList(), rowsNamedLikeTheExport())
        }
    }

    @Test
    fun aRefusedSaveCarriesNoPathOrUri() = runTest {
        for (album in listOf(album, null)) {
            val saver =
                AndroidImageSaver(fixtures.context, album) {
                    failingPartWay(SecurityException(PATH))
                }

            val failure = assertFailsWith<SecurityException> { saver.saveToGallery(image) }

            assertCarriesNoPathOrUri(failure)
        }
    }

    @Test
    fun aFailedSaveCarriesNoPathOrUri() = runTest {
        for (album in listOf(album, null)) {
            val saver =
                AndroidImageSaver(fixtures.context, album) { failingPartWay(IOException(PATH)) }

            val failure = assertFailsWith<IOException> { saver.saveToGallery(image) }

            assertCarriesNoPathOrUri(failure)
        }
    }

    /** Rows for [export]'s name, pending or not, on the primary volume. */
    private fun rowsNamedLikeTheExport(): List<Uri> {
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val query =
            Bundle().apply {
                putString(
                    ContentResolver.QUERY_ARG_SQL_SELECTION,
                    "${MediaStore.MediaColumns.DISPLAY_NAME} = ?",
                )
                putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(export.name))
                putInt(MediaStore.QUERY_ARG_MATCH_PENDING, MediaStore.MATCH_INCLUDE)
            }
        return resolver.query(collection, arrayOf(MediaStore.MediaColumns._ID), query, null).use {
            cursor ->
            buildList {
                while (cursor != null && cursor.moveToNext()) {
                    add(Uri.withAppendedPath(collection, cursor.getLong(0).toString()))
                }
            }
        }
    }

    private companion object {
        const val BYTES = 64 * 1024
        const val PATH = "/storage/emulated/0/Pictures/MarkIt/secret.jpg: open failed"
    }
}

/** [file]'s bytes, cancelling [job] as they are read, so the copy itself still completes. */
private fun cancelling(file: File, job: Job): InputStream =
    object : InputStream() {
        private val input = file.inputStream()

        override fun read(): Int = input.read().also { job.cancel() }

        override fun read(buffer: ByteArray, offset: Int, length: Int): Int =
            input.read(buffer, offset, length).also { job.cancel() }

        override fun close() {
            input.close()
        }
    }

/** Hands over some bytes, then fails with [failure]. */
private fun failingPartWay(failure: Throwable): InputStream =
    object : InputStream() {
        private var left = 4096

        override fun read(): Int = if (left-- > 0) 0 else throw failure
    }
