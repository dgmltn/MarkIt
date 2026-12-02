package com.dgmltn.markit.app.tray

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StickerTrayTest {
    @get:Rule val rule = createComposeRule()

    private val changes = mutableListOf<ArgbColor>()
    private val replaced = mutableListOf<Pair<Int, ArgbColor>>()
    private val widthChanges = mutableListOf<Float?>()
    private val widthCommits = mutableListOf<Float?>()
    private val swatchNames = listOf("White", "Green", "Purple", "Red", "Yellow", "Black", "Blue")

    private fun show(
        outlineWidthDp: Float? = 5f,
        outlineColor: ArgbColor = Palette.White,
    ) {
        rule.setContent {
            MarkItTheme {
                StickerTray(
                    outlineColor = outlineColor,
                    outlineWidthDp = outlineWidthDp,
                    swatches = DEFAULT_SWATCHES.toImmutableList(),
                    onReplaceSwatch = { index, color -> replaced += index to color },
                    onOutlineColorChange = { changes += it },
                    onWidthChange = { widthChanges += it },
                    onWidthCommit = { widthCommits += it },
                )
            }
        }
    }

    private fun stateDescription(value: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, value)

    @Test
    fun confirmingTheColourDialogReportsTheColour() {
        show()

        rule.onNodeWithContentDescription("White").performTouchInput { longClick() }
        rule.onNodeWithText("Done").performClick()

        rule.runOnIdle {
            assertEquals(listOf(Palette.White), changes)
            assertEquals(listOf(0 to Palette.White), replaced)
        }
    }

    @Test
    fun dismissingTheColourDialogReportsNothing() {
        show()

        rule.onNodeWithContentDescription("White").performTouchInput { longClick() }
        rule.onNodeWithText("Cancel").performClick()

        rule.runOnIdle { assertEquals(emptyList(), changes) }
    }

    @Test
    fun withNoOutlineEverySwatchIsDisabledAndTheSliderSaysSo() {
        show(outlineWidthDp = null)

        for (name in swatchNames) {
            rule.onNodeWithContentDescription(name).assertIsNotEnabled().performClick()
        }

        rule.runOnIdle { assertEquals(emptyList(), changes) }
        rule.onNodeWithText("Done").assertDoesNotExist()
        rule.onNodeWithContentDescription("Outline width").assert(stateDescription("No outline"))
    }

    @Test
    fun withAnOutlineTheWholePaletteIsEnabledAndTheSliderGivesTheWidth() {
        show()

        for (name in swatchNames) rule.onNodeWithContentDescription(name).assertIsEnabled()
        rule.onNodeWithContentDescription("Outline width").assert(stateDescription("5.0"))
    }

    @Test
    fun movingTheSliderToItsLeftEndReportsNoOutline() {
        show()

        rule.onNodeWithContentDescription("Outline width").performSemanticsAction(
            SemanticsActions.SetProgress,
        ) {
            it(0f)
        }

        rule.runOnIdle {
            assertEquals(listOf<Float?>(null), widthChanges)
            assertEquals(listOf<Float?>(null), widthCommits)
        }
    }

    @Test
    fun steppingOffNoOutlineReportsTheThinnestWidth() {
        show(outlineWidthDp = null)

        rule.onNodeWithContentDescription("Outline width").performSemanticsAction(
            SemanticsActions.SetProgress,
        ) {
            it(1f)
        }

        rule.runOnIdle {
            assertEquals(listOf<Float?>(1f), widthChanges)
            assertEquals(listOf<Float?>(1f), widthCommits)
        }
    }
}
