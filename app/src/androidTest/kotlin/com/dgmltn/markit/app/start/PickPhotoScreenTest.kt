package com.dgmltn.markit.app.start

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.app.theme.MarkItTheme
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class PickPhotoScreenTest {
    @get:Rule val rule = createComposeRule()

    private var pickersOpened = 0
    private var fail: () -> Unit = {}

    private val fakePhotos: @Composable (onFail: () -> Unit, modifier: Modifier) -> Unit =
        { onFail, modifier ->
            fail = onFail
            Box(modifier) { Text("The photos") }
        }

    private fun show() {
        rule.setContent {
            MarkItTheme {
                PickPhotoScreen(
                    onPickPhoto = {},
                    onOpenPicker = { pickersOpened++ },
                    photos = fakePhotos,
                )
            }
        }
        rule.waitForIdle()
    }

    @Test
    fun thePhotosShowWithoutOpeningThePicker() {
        show()

        rule.onNodeWithText("The photos").assertExists()
        assertEquals(0, pickersOpened)
    }

    @Test
    fun photosThatFailGiveWayToThePickerOnce() {
        show()

        rule.runOnUiThread {
            fail()
            fail()
        }

        rule.onAllNodesWithText("The photos").assertCountEquals(0)
        assertEquals(1, pickersOpened)
    }
}
