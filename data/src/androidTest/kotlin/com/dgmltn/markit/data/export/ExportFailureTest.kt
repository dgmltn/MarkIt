package com.dgmltn.markit.data.export

import android.graphics.Bitmap
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.ports.ExportFailedException
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertFailsWith
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExportFailureTest {
    private val fixtures = ExportFixtures(ApplicationProvider.getApplicationContext())

    @AfterTest
    fun tearDown() {
        fixtures.shareCache.directory.deleteRecursively()
        fixtures.clear()
    }

    @Test
    fun anExportFileThatCannotBeCreatedFailsTheExport() = runTest {
        val source = fixtures.write("source.png", fixtures.encode(solid(40, 30), PNG))
        val blocked = fixtures.shareCache.directory
        blocked.deleteRecursively()
        blocked.writeText("a file where the share directory belongs")

        assertFailsWith<ExportFailedException> {
            fixtures.exporter.render(fixtures.document(source, ImageTransform.full(Size(40f, 30f))))
        }
    }

    private companion object {
        val PNG = Bitmap.CompressFormat.PNG
    }
}
