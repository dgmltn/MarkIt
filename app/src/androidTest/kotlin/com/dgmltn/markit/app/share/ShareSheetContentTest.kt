package com.dgmltn.markit.app.share

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.domain.editor.ActionStatus
import com.dgmltn.markit.domain.editor.ShareState
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ShareSheetContentTest {
    @get:Rule val rule = createComposeRule()

    private var retries = 0
    private var picks = 0

    private fun show(share: ShareState) {
        rule.setContent {
            MarkItTheme {
                ShareSheetContent(
                    share = share,
                    onRetryExport = { retries++ },
                    onPickAnother = { picks++ },
                )
            }
        }
    }

    @Test
    fun anUnreadablePhotoOffersAnotherPhotoInsteadOfRetry() {
        show(ShareState(export = ActionStatus.Failed, sourceUnreadable = true))

        rule.onNodeWithText("The original photo can no longer be read.").assertExists()
        rule.onAllNodesWithText("Retry").assertCountEquals(0)
        rule.onNodeWithText("Pick another photo").performClick()

        assertEquals(1, picks)
        assertEquals(0, retries)
    }

    @Test
    fun anotherExportFailureOffersRetry() {
        show(ShareState(export = ActionStatus.Failed))

        rule.onAllNodesWithText("Pick another photo").assertCountEquals(0)
        rule.onNodeWithText("Retry").performClick()

        assertEquals(1, retries)
    }

    @Test
    fun aFailedExportIsNotTitledReadyToShare() {
        show(ShareState(export = ActionStatus.Failed))

        rule.onAllNodesWithText("Ready to share").assertCountEquals(0)
        rule.onAllNodesWithText("Share").assertCountEquals(2)
    }

    @Test
    fun aFinishedSaveAndCopyLeaveTheButtonsAsTheyWere() {
        show(
            ShareState(
                export = ActionStatus.Done,
                save = ActionStatus.Done,
                copy = ActionStatus.Done,
            ),
        )

        rule.onNodeWithText("Save to Photos").assertExists()
        rule.onNodeWithText("Copy").assertExists()
    }

    @Test
    fun aFinishedExportIsTitledReadyToShare() {
        show(ShareState(export = ActionStatus.Done))

        rule.onNodeWithText("Ready to share").assertExists()
    }
}
