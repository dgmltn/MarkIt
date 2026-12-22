package com.dgmltn.markit.data

import android.content.ContextWrapper
import android.graphics.Bitmap
import android.net.Uri
import android.os.ParcelFileDescriptor
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.export.AndroidImageExporter
import com.dgmltn.markit.data.export.ExportFixtures
import com.dgmltn.markit.data.export.solid
import com.dgmltn.markit.data.image.AndroidImageSource
import com.dgmltn.markit.data.image.AndroidPhotoAccess
import com.dgmltn.markit.data.image.PhotoCopies
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertTrue
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PhotoCopiesTest {
    private val fixtures = ExportFixtures(ApplicationProvider.getApplicationContext())
    private val files = File(fixtures.dir, "files")

    /** The app's context with [files] as its private storage. */
    private val context =
        object : ContextWrapper(fixtures.context) {
            override fun getApplicationContext() = this

            override fun getNoBackupFilesDir() = files
        }

    private val copies = PhotoCopies(context)
    private val source = AndroidImageSource(context, copies)

    @AfterTest
    fun tearDown() {
        fixtures.clear()
    }

    private fun original(name: String, width: Int = 60, height: Int = 40): File =
        fixtures.write(name, fixtures.encode(solid(width, height), Bitmap.CompressFormat.JPEG))

    private fun ref(file: File) = ImageRef(Uri.fromFile(file).toString())

    private fun stored(): List<File> = files.walk().filter { it.isFile }.toList()

    @Test
    fun aCopiedPhotoOpensOnceItsOriginalIsGone() = runTest {
        val original = original("a.jpg")
        copies.make(ref(original))
        original.delete()

        val image = source.load(ref(original))

        assertEquals(Size(60f, 40f), image.fullSize)
        assertEquals(ref(original), image.ref)
    }

    @Test
    fun anExportOfACopiedPhotoWorksOnceItsOriginalIsGone() = runTest {
        val original = original("a.jpg")
        copies.make(ref(original))
        original.delete()
        val renderer = MarkRenderer(StickerBitmapFactory())
        val exporter = AndroidImageExporter(context, renderer, fixtures.shareCache, copies)

        val exported =
            exporter.render(
                EditorDocument(ref(original), ImageTransform.full(Size(60f, 40f)), emptyList()),
            )

        assertEquals(60, exported.width)
    }

    @Test
    fun copyingAgainTakesTheChangedOriginal() = runTest {
        copies.make(ref(original("a.jpg")))
        val changed = original("a.jpg", width = 30, height = 20)

        copies.make(ref(changed))

        assertEquals(Size(30f, 20f), source.load(ref(changed)).fullSize)
    }

    @Test
    fun aCopyThatFailsLeavesNoFileAndTheOriginalStillOpens() = runTest {
        fixtures.write("files", ByteArray(0))
        val original = original("a.jpg")

        copies.make(ref(original))

        assertEquals(Size(60f, 40f), source.load(ref(original)).fullSize)
        assertTrue(files.isFile, "nothing was written")
    }

    @Test
    fun aFailedCopyLeavesTheOlderCopy() = runTest {
        val original = original("a.jpg")
        copies.make(ref(original))
        original.delete()

        copies.make(ref(original))

        assertEquals(Size(60f, 40f), source.load(ref(original)).fullSize)
        assertEquals(1, stored().size)
    }

    @Test
    fun keepingOnlyOnePhotoDeletesTheCopiesAndLeftoversOfOthers() = runTest {
        val kept = original("kept.jpg")
        val stranded = original("stranded.jpg")
        copies.make(ref(kept))
        copies.make(ref(stranded), besides = ref(kept))
        File(stored().first().parentFile, "copy1.pending").writeText("cut short")

        copies.keepOnly(ref(kept))
        kept.delete()

        assertEquals(1, stored().size)
        assertEquals(Size(60f, 40f), source.load(ref(kept)).fullSize)

        copies.keepOnly(null)

        assertEquals(emptyList(), stored())
    }

    @Test
    fun aCancelledCopyLeavesNoFile() {
        runBlocking {
            val (reading, writing) = ParcelFileDescriptor.createPipe()
            TestPhotoProvider.slowPhoto = reading
            val slow = ImageRef(TestPhotoProvider.uri(TestPhotoProvider.SLOW).toString())
            val copying = launch(Dispatchers.Default) { copies.make(slow) }

            ParcelFileDescriptor.AutoCloseOutputStream(writing).use {
                it.write(ByteArray(MORE_THAN_A_PIPE_HOLDS))
                copying.cancel()
            }
            copying.cancelAndJoin()

            assertEquals(emptyList(), stored())
        }
    }

    @Test
    fun releasingAPhotoDeletesItsCopy() = runTest {
        val original = original("a.jpg")
        val access = AndroidPhotoAccess(context, copies)
        access.keep(ref(original), besides = null)
        assertEquals(1, stored().size)

        access.release(ref(original))

        assertEquals(emptyList(), stored())
    }

    @Test
    fun copyingAPhotoSweepsAllOthersButTheOneBesideIt() = runTest {
        val stranded = original("stranded.jpg")
        val beside = original("beside.jpg", width = 30)
        val opened = original("opened.jpg")
        copies.make(ref(beside))
        copies.make(ref(stranded), besides = ref(beside))

        copies.make(ref(opened), besides = ref(beside))
        listOf(stranded, beside, opened).forEach { it.delete() }

        assertEquals(2, stored().size)
        assertEquals(30f, source.load(ref(beside)).fullSize.width)
        assertFailsWith<Exception> { source.load(ref(stranded)) }
    }

    private companion object {
        const val MORE_THAN_A_PIPE_HOLDS = 1 shl 20
    }
}
