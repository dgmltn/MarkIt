package com.dgmltn.markit.data.export

import android.content.ComponentName
import android.content.ContextWrapper
import android.content.Intent
import android.content.IntentSender
import android.graphics.Bitmap
import android.net.Uri
import androidx.core.content.IntentCompat
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Size
import java.io.File
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.withTimeout
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShareTest {
    private val fixtures = ExportFixtures(ApplicationProvider.getApplicationContext())

    @AfterTest
    fun tearDown() {
        fixtures.clear()
    }

    @Test
    fun theChooserSendsAReadableJpeg() = runTest {
        val source =
            fixtures.write("share.jpg", fixtures.encode(solid(60, 40), Bitmap.CompressFormat.JPEG))
        val exported =
            fixtures.exporter.render(fixtures.document(source, ImageTransform.full(Size(60f, 40f))))

        val chooser =
            AndroidImageSharer(fixtures.context, fixtures.shareCache).chooserIntent(exported)

        assertEquals(Intent.ACTION_CHOOSER, chooser.action)
        assertTrue(chooser.flags and Intent.FLAG_ACTIVITY_NEW_TASK != 0, "new task")
        val send =
            assertNotNull(
                IntentCompat.getParcelableExtra(chooser, Intent.EXTRA_INTENT, Intent::class.java),
            )
        assertEquals(Intent.ACTION_SEND, send.action)
        assertEquals("image/jpeg", send.type)
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0, "read grant")
        val stream =
            assertNotNull(
                IntentCompat.getParcelableExtra(send, Intent.EXTRA_STREAM, Uri::class.java),
            )
        assertEquals("content", stream.scheme)
        assertEquals(stream, send.clipData?.getItemAt(0)?.uri)
        val bytes =
            fixtures.context.contentResolver.openInputStream(stream).use { it!!.readBytes() }
        assertTrue(bytes.contentEquals(File(exported.path).readBytes()))
    }

    /** The test manifest's stand-in for an activity of MarkIt's that takes photos in. */
    @Test
    fun theChooserLeavesMarkItOut() = runTest {
        val source =
            fixtures.write("own.jpg", fixtures.encode(solid(20, 10), Bitmap.CompressFormat.JPEG))
        val exported =
            fixtures.exporter.render(fixtures.document(source, ImageTransform.full(Size(20f, 10f))))

        val chooser =
            AndroidImageSharer(fixtures.context, fixtures.shareCache).chooserIntent(exported)

        val excluded =
            IntentCompat.getParcelableArrayExtra(
                chooser,
                Intent.EXTRA_EXCLUDE_COMPONENTS,
                ComponentName::class.java,
            )
        assertEquals(
            listOf(ComponentName(fixtures.context.packageName, "android.app.Activity")),
            excluded?.toList(),
        )
    }

    @Test
    fun aSharedFileIsStillThereAfterTheNextStart() = runTest {
        val source =
            fixtures.write("kept.jpg", fixtures.encode(solid(20, 10), Bitmap.CompressFormat.JPEG))
        val exported =
            fixtures.exporter.render(fixtures.document(source, ImageTransform.full(Size(20f, 10f))))
        val started = mutableListOf<Intent>()
        val context =
            object : ContextWrapper(fixtures.context) {
                override fun getApplicationContext() = this

                override fun startActivity(intent: Intent) {
                    started += intent
                }
            }

        AndroidImageSharer(context, fixtures.shareCache).share(exported)
        ShareCache(fixtures.context, CoroutineScope(Dispatchers.Unconfined)).clearLeftovers()

        assertEquals(listOf(Intent.ACTION_CHOOSER), started.map { it.action })
        assertTrue(File(exported.path).exists())
    }

    @Test
    fun aTargetPickedInTheChooserIsReported() {
        runBlocking {
            val source =
                fixtures.write(
                    "chosen.jpg",
                    fixtures.encode(solid(20, 10), Bitmap.CompressFormat.JPEG),
                )
            val exported =
                fixtures.exporter.render(
                    fixtures.document(source, ImageTransform.full(Size(20f, 10f))),
                )
            val sharer = AndroidImageSharer(fixtures.context, fixtures.shareCache)

            val chooser = sharer.chooserIntent(exported)
            val callback =
                assertNotNull(
                    listOf(CHOOSER_RESULT_SENDER, Intent.EXTRA_CHOSEN_COMPONENT_INTENT_SENDER)
                        .firstNotNullOfOrNull {
                            IntentCompat.getParcelableExtra(chooser, it, IntentSender::class.java)
                        },
                )
            assertEquals(fixtures.context.packageName, callback.creatorPackage)
            val chosen =
                async(start = CoroutineStart.UNDISPATCHED) {
                    withTimeout(5.seconds) { sharer.targetsChosen.first() }
                }
            callback.sendIntent(fixtures.context, 0, null, null, null)

            chosen.await()
        }
    }

    private companion object {
        /** Where the platform keeps the chooser's callback from API 35, for any pick or action. */
        const val CHOOSER_RESULT_SENDER = "android.intent.extra.CHOOSER_RESULT_INTENT_SENDER"
    }
}
