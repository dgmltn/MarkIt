package com.dgmltn.markit.data.export

import android.graphics.Bitmap
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import java.io.File
import java.security.MessageDigest
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.test.runTest
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ExportStripsMetadataTest {
    private val fixtures = ExportFixtures(ApplicationProvider.getApplicationContext())

    private val dateTimeTags =
        listOf(
            ExifInterface.TAG_DATETIME,
            ExifInterface.TAG_DATETIME_ORIGINAL,
            ExifInterface.TAG_DATETIME_DIGITIZED,
            ExifInterface.TAG_OFFSET_TIME,
            ExifInterface.TAG_OFFSET_TIME_ORIGINAL,
            ExifInterface.TAG_OFFSET_TIME_DIGITIZED,
            ExifInterface.TAG_SUBSEC_TIME,
            ExifInterface.TAG_SUBSEC_TIME_ORIGINAL,
            ExifInterface.TAG_SUBSEC_TIME_DIGITIZED,
            ExifInterface.TAG_GPS_DATESTAMP,
            ExifInterface.TAG_GPS_TIMESTAMP,
        )

    private val identifyingTags =
        listOf(
            ExifInterface.TAG_GPS_LATITUDE,
            ExifInterface.TAG_GPS_LATITUDE_REF,
            ExifInterface.TAG_GPS_LONGITUDE,
            ExifInterface.TAG_GPS_LONGITUDE_REF,
            ExifInterface.TAG_GPS_ALTITUDE,
            ExifInterface.TAG_MAKE,
            ExifInterface.TAG_MODEL,
            ExifInterface.TAG_MAKER_NOTE,
            ExifInterface.TAG_SOFTWARE,
        ) + dateTimeTags

    @AfterTest
    fun tearDown() {
        fixtures.clear()
    }

    @Test
    fun aJpegExportCarriesNoLocationCameraTimeOrThumbnail() = runTest {
        val source = jpegWithEverything()
        val sourceHash = source.sha256()

        val exported =
            fixtures.exporter.render(
                fixtures.document(
                    source,
                    ImageTransform.full(Size(400f, 300f)),
                    redStroke(Point(50f, 50f), Point(350f, 250f)),
                ),
            )

        assertEquals("image/jpeg", exported.mimeType)
        assertEquals(400 to 300, exported.width to exported.height)
        val output = File(exported.path)
        val exif = ExifInterface(output)
        assertNull(exif.latLong)
        for (tag in identifyingTags) assertNull(exif.getAttribute(tag), tag)
        assertFalse(exif.hasThumbnail())
        assertEquals(ExifInterface.ORIENTATION_UNDEFINED, exif.orientation())

        val segments = JpegSegments.scan(output.readBytes())
        assertTrue(segments.none { it.marker == JpegSegments.APP1 }, "APP1 present")
        assertTrue(segments.none { it.marker == JpegSegments.APP13 }, "APP13 present")
        assertTrue(segments.none { it.payloadStartsWith("Exif") })
        assertTrue(segments.none { it.payloadStartsWith("http://ns.adobe.com/xap") })

        assertEquals(sourceHash, source.sha256(), "the source was modified")
    }

    @Test
    fun aPngExportIsPngWithNoMetadataChunks() = runTest {
        val png =
            PngChunks.withText(
                fixtures.encode(solid(40, 30), Bitmap.CompressFormat.PNG),
                "Author",
                "Someone",
            )
        val source = fixtures.write("source.png", png)
        ExifInterface(source).apply {
            setLatLong(37.4219, -122.084)
            setAttribute(ExifInterface.TAG_MAKE, "Pixel")
            saveAttributes()
        }
        val sourceChunks = PngChunks.types(source.readBytes())
        assertTrue("tEXt" in sourceChunks && "eXIf" in sourceChunks, "fixture: $sourceChunks")

        val exported =
            fixtures.exporter.render(fixtures.document(source, ImageTransform.full(Size(40f, 30f))))

        assertEquals("image/png", exported.mimeType)
        assertTrue(exported.path.endsWith(".png"), exported.path)
        val chunks = PngChunks.types(File(exported.path).readBytes())
        for (type in listOf("eXIf", "tEXt", "iTXt", "zTXt")) assertFalse(type in chunks, "$chunks")
    }

    private fun jpegWithEverything(): File {
        val thumbnail = fixtures.encode(solid(16, 12), Bitmap.CompressFormat.JPEG)
        val jpeg = fixtures.encode(solid(400, 300), Bitmap.CompressFormat.JPEG)
        val file = fixtures.write("source.jpg", JpegSegments.withExifThumbnail(jpeg, thumbnail))
        ExifInterface(file).apply {
            setLatLong(37.4219, -122.084)
            setAttribute(ExifInterface.TAG_MAKE, "Google")
            setAttribute(ExifInterface.TAG_MODEL, "Pixel 9")
            setAttribute(ExifInterface.TAG_DATETIME_ORIGINAL, "2026:11:26 10:30:00")
            saveAttributes()
        }
        val exif = ExifInterface(file)
        assertNotNull(exif.latLong, "fixture GPS")
        assertEquals("Google", exif.getAttribute(ExifInterface.TAG_MAKE))
        assertEquals("Pixel 9", exif.getAttribute(ExifInterface.TAG_MODEL))
        assertNotNull(exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL), "fixture date")
        assertTrue(exif.hasThumbnail(), "fixture thumbnail")
        return file
    }

    private fun ExifInterface.orientation(): Int =
        getAttributeInt(ExifInterface.TAG_ORIENTATION, -1)

    private fun File.sha256(): String =
        MessageDigest.getInstance("SHA-256").digest(readBytes()).joinToString("") {
            "%02x".format(it)
        }
}
