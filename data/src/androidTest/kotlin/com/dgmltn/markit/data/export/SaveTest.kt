package com.dgmltn.markit.data.export

import android.graphics.Bitmap
import android.net.Uri
import android.provider.MediaStore
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Size
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SaveTest {
    private val fixtures = ExportFixtures(ApplicationProvider.getApplicationContext())
    private val resolver = fixtures.context.contentResolver
    private val saved = mutableListOf<Uri>()

    @AfterTest
    fun tearDown() {
        saved.forEach { resolver.delete(it, null, null) }
        fixtures.clear()
    }

    @Test
    fun aSavedJpegLandsInPicturesMarkIt() = runTest {
        val source =
            fixtures.write("save.jpg", fixtures.encode(solid(60, 40), Bitmap.CompressFormat.JPEG))
        val exported =
            fixtures.exporter.render(fixtures.document(source, ImageTransform.full(Size(60f, 40f))))

        val uri = Uri.parse(AndroidImageSaver(fixtures.context).saveToGallery(exported).value)
        saved += uri

        val projection =
            arrayOf(MediaStore.MediaColumns.RELATIVE_PATH, MediaStore.MediaColumns.MIME_TYPE)
        resolver.query(uri, projection, null, null, null).use { cursor ->
            assertTrue(cursor != null && cursor.moveToFirst(), "no row for $uri")
            val relativePath = cursor.getString(0)
            assertTrue(relativePath.startsWith("Pictures/MarkIt"), relativePath)
            assertEquals("image/jpeg", cursor.getString(1))
        }
        val bytes = resolver.openInputStream(uri).use { it!!.readBytes() }
        assertTrue(bytes.contentEquals(java.io.File(exported.path).readBytes()))
    }
}
