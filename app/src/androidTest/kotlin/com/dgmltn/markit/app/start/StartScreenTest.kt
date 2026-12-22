package com.dgmltn.markit.app.start

import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.core.graphics.createBitmap
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.app.ScreenState
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.data.image.BitmapPixels
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.domain.editor.initialEditorState
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.DecodedImage
import com.dgmltn.markit.domain.ports.ExportKind
import com.dgmltn.markit.domain.ports.ExportStamp
import com.dgmltn.markit.domain.ports.ImageFormat
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import org.junit.Rule
import org.junit.runner.RunWith

private typealias Photos = @Composable (onFail: () -> Unit, modifier: Modifier) -> Unit

@RunWith(AndroidJUnit4::class)
class StartScreenTest {
    @get:Rule val rule = createComposeRule()

    private var kept = 0
    private var pickersOpened = 0
    private var fail: () -> Unit = {}

    private val fakePhotos: Photos = { onFail, modifier ->
        fail = onFail
        Box(modifier) { Text("The photos") }
    }

    private fun show(
        photos: Photos?,
        stamp: ExportStamp? = ExportStamp(ExportKind.Shared, Clock.System.now()),
    ) {
        rule.setContent {
            MarkItTheme {
                StartScreen(
                    state = lastEdit(stamp),
                    onKeepEditing = { kept++ },
                    onPickPhoto = {},
                    onOpenPicker = { pickersOpened++ },
                    photos = photos,
                    renderer = MarkRenderer(StickerBitmapFactory()),
                )
            }
        }
    }

    private fun lastEdit(stamp: ExportStamp?): ScreenState.LastEdit {
        val ref = ImageRef("content://photo")
        val size = Size(300f, 400f)
        val photo = createBitmap(300, 400, Bitmap.Config.ARGB_8888).apply { eraseColor(Color.RED) }
        val document = EditorDocument(ref, ImageTransform.full(size), emptyList())
        return ScreenState.LastEdit(
            ScreenState.Editing(
                initialEditorState(document, size),
                DecodedImage(ref, size, ImageFormat.Jpeg, BitmapPixels(photo)),
            ),
            stamp,
        )
    }

    @Test
    fun withPhotosTheLastEditIsACardAboveThem() {
        show(fakePhotos)

        rule.onNodeWithText("Last edit").assertExists()
        rule.onNodeWithText("Shared · Today").assertExists()
        rule.onAllNodesWithText("Pick another photo").assertCountEquals(0)
        val card = rule.onNodeWithContentDescription("Your last edit").getUnclippedBoundsInRoot()
        val photos = rule.onNodeWithText("The photos").getUnclippedBoundsInRoot()
        assertTrue(card.bottom <= photos.top, "$card is above $photos")
    }

    @Test
    fun withoutPhotosTheLastEditIsAPrompt() {
        show(photos = null)

        rule.onNodeWithText("Pick up where you left off?").assertExists()
        rule.onNodeWithContentDescription("Your last edit").assertExists()
        rule.onNodeWithText("Shared · Today").assertExists()
    }

    @Test
    fun photosThatFailGiveWayToThePrompt() {
        show(fakePhotos)
        rule.waitForIdle()

        rule.runOnUiThread { fail() }

        rule.onNodeWithText("Pick up where you left off?").assertExists()
        rule.onAllNodesWithText("The photos").assertCountEquals(0)
    }

    @Test
    fun keepEditingReportsOnceFromTheCard() {
        show(fakePhotos)

        rule.onNodeWithText("Keep editing").performClick()

        assertEquals(1, kept)
    }

    @Test
    fun keepEditingReportsOnceFromThePrompt() {
        show(photos = null)

        rule.onNodeWithText("Keep editing").performClick()

        assertEquals(1, kept)
    }

    @Test
    fun pickAnotherPhotoOpensThePicker() {
        show(photos = null)

        rule.onNodeWithText("Pick another photo").performClick()

        assertEquals(1, pickersOpened)
        assertEquals(0, kept)
    }

    @Test
    fun aLastEditSavedYesterdaySaysSo() {
        show(photos = null, stamp = ExportStamp(ExportKind.Saved, Clock.System.now() - 1.days))

        rule.onNodeWithText("Saved · Yesterday").assertExists()
    }

    @Test
    fun aLastEditWithNoStampShowsNoExportLine() {
        show(fakePhotos, stamp = null)

        rule.onNodeWithText("Last edit").assertExists()
        rule.onAllNodesWithText("·", substring = true).assertCountEquals(0)
    }
}
