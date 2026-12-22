package com.dgmltn.markit.data.export

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Matrix
import android.graphics.Paint
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Size
import java.io.File
import java.util.concurrent.CountDownLatch
import java.util.concurrent.atomic.AtomicInteger
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.runBlocking
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CancelledExportTest {
    private val fixtures = ExportFixtures(ApplicationProvider.getApplicationContext())
    private val drawing = CountDownLatch(1)
    private val release = CountDownLatch(1)
    private val renders = AtomicInteger()

    /** Its first render waits in the photo draw until [release]. */
    private val exporter =
        AndroidImageExporter(
            fixtures.context,
            MarkRenderer(StickerBitmapFactory()),
            fixtures.shareCache,
            fixtures.copies,
        ) { output ->
            if (renders.getAndIncrement() == 0) WaitingCanvas(output) else Canvas(output)
        }

    @AfterTest
    fun tearDown() {
        release.countDown()
        fixtures.clear()
    }

    /** The two renders write a PNG and a JPEG, so their files can never share a name. */
    @Test
    fun aCancelledExportThatFinishesLateLeavesTheNewerOneAndNothingElse() {
        runBlocking {
            val png = fixtures.write("photo.png", fixtures.encode(solid(40, 30), PNG))
            val jpeg = fixtures.write("photo.jpg", fixtures.encode(solid(40, 30), JPEG))
            val full = ImageTransform.full(Size(40f, 30f))
            val cancelled =
                async(Dispatchers.Default) { exporter.render(fixtures.document(png, full)) }
            drawing.await()
            cancelled.cancel()

            val newer = exporter.render(fixtures.document(jpeg, full))
            release.countDown()
            cancelled.join()

            assertEquals(
                listOf(File(newer.path)),
                fixtures.shareCache.directory.listFiles().orEmpty().toList(),
            )
        }
    }

    private inner class WaitingCanvas(bitmap: Bitmap) : Canvas(bitmap) {
        override fun drawBitmap(bitmap: Bitmap, matrix: Matrix, paint: Paint?) {
            drawing.countDown()
            release.await()
            super.drawBitmap(bitmap, matrix, paint)
        }
    }

    private companion object {
        val PNG = Bitmap.CompressFormat.PNG
        val JPEG = Bitmap.CompressFormat.JPEG
    }
}
