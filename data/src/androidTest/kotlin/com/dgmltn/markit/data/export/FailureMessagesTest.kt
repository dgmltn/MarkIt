package com.dgmltn.markit.data.export

import android.graphics.Bitmap
import android.net.Uri
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.assertCarriesNoPathOrUri
import com.dgmltn.markit.data.image.AndroidImageSource
import com.dgmltn.markit.data.image.decodeWithBitmapFactory
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.ExportFailedException
import com.dgmltn.markit.domain.ports.ExportedImage
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import java.io.File
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

/** Failures the app logs must not put a photo's URI or a file path in the log. */
@RunWith(AndroidJUnit4::class)
class FailureMessagesTest {
    private val fixtures = ExportFixtures(ApplicationProvider.getApplicationContext())
    private val source = AndroidImageSource(fixtures.context, fixtures.copies)

    @AfterTest
    fun tearDown() {
        fixtures.shareCache.directory.deleteRecursively()
        fixtures.clear()
    }

    @Test
    fun aMissingPhotoFileFailsWithoutItsPath() = runTest {
        val missing = Uri.fromFile(File(fixtures.dir, "missing.jpg"))

        val failure =
            assertFailsWith<ImageUnreadableException> { source.load(ImageRef(missing.toString())) }

        assertCarriesNoPathOrUri(failure)
    }

    @Test
    fun aPhotoFromAProviderThatIsNotThereFailsWithoutItsUri() = runTest {
        val unknown = "content://com.dgmltn.markit.data.test.nobody/photo.jpg"

        val failure = assertFailsWith<ImageUnreadableException> { source.load(ImageRef(unknown)) }

        assertCarriesNoPathOrUri(failure)
    }

    @Test
    fun anUndecodablePhotoFailsWithoutItsUri() {
        val garbage = fixtures.write("garbage.jpg", ByteArray(100) { 7 })

        val failure =
            assertFailsWith<IOException> {
                decodeWithBitmapFactory(fixtures.context.contentResolver, Uri.fromFile(garbage))
            }

        assertCarriesNoPathOrUri(failure)
    }

    @Test
    fun anExportThatCannotBeWrittenFailsWithoutThePath() = runTest {
        val photo = fixtures.write("photo.png", fixtures.encode(solid(40, 30), PNG))
        fixtures.shareCache.directory.run {
            deleteRecursively()
            writeText("a file where the share directory belongs")
        }

        val failure =
            assertFailsWith<ExportFailedException> {
                fixtures.exporter.render(
                    fixtures.document(photo, ImageTransform.full(Size(40f, 30f))),
                )
            }

        assertCarriesNoPathOrUri(failure)
    }

    /** The file is outside the share directory, so nothing reaches the clipboard. */
    @Test
    fun copyingAFileThatCannotBeSharedFailsWithoutItsPath() {
        val outside = fixtures.write("outside.jpg", ByteArray(10))
        val clipboard = AndroidClipboard(fixtures.context, fixtures.shareCache)

        val failure =
            assertFailsWith<IllegalArgumentException> {
                clipboard.copy(ExportedImage(outside.path, "image/jpeg", 1, 1))
            }

        assertCarriesNoPathOrUri(failure)
    }

    private companion object {
        val PNG = Bitmap.CompressFormat.PNG
    }
}
