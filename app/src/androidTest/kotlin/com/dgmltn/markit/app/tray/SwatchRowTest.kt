package com.dgmltn.markit.app.tray

import androidx.compose.foundation.layout.width
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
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

/** In the 320dp a 360dp-wide phone leaves between the panel's margins. */
@RunWith(AndroidJUnit4::class)
class SwatchRowTest {
    @get:Rule val rule = createComposeRule()

    private val names = listOf("White", "Green", "Purple", "Red", "Yellow", "Black", "Blue")
    private val picked = mutableListOf<ArgbColor>()
    private val replaced = mutableListOf<Pair<Int, ArgbColor>>()
    private var selected by mutableStateOf<ArgbColor?>(Palette.Red)

    private fun node(name: String) = rule.onNodeWithContentDescription(name)

    private fun hold(name: String) {
        node(name).performTouchInput { longClick() }
    }

    private fun show(
        enabled: Boolean = true,
        colors: List<ArgbColor> = DEFAULT_SWATCHES,
        width: Dp = 320.dp,
    ) {
        rule.setContent {
            MarkItTheme {
                SwatchRow(
                    swatches = colors.toImmutableList(),
                    selected = selected,
                    onSelect = { picked += it },
                    onReplace = { index, color -> replaced += index to color },
                    modifier = Modifier.width(width),
                    enabled = enabled,
                )
            }
        }
    }

    @Test
    fun aTapPicksTheColourAndReplacesNothing() {
        show()

        for (name in names) node(name).performClick()

        rule.runOnIdle {
            assertEquals(DEFAULT_SWATCHES, picked)
            assertEquals(emptyList(), replaced)
        }
    }

    @Test
    fun holdingAColourReplacesItAndPicksTheNewOneOnDone() {
        show()

        hold("Yellow")
        rule.runOnIdle { assertEquals(emptyList(), picked) }
        node("Saturation and brightness").assertExists()
        rule.onNodeWithText("Done").performClick()

        rule.runOnIdle {
            assertEquals(listOf(4 to Palette.Yellow), replaced)
            assertEquals(listOf(Palette.Yellow), picked)
        }
        rule.onNodeWithText("Done").assertDoesNotExist()
    }

    @Test
    fun cancelChangesNothing() {
        show()

        hold("White")
        rule.onNodeWithText("Cancel").performClick()

        rule.runOnIdle {
            assertEquals(emptyList(), replaced)
            assertEquals(emptyList(), picked)
        }
    }

    @Test
    fun theChangeIsOfferedToAccessibilityServices() {
        show()

        node("Blue").performSemanticsAction(SemanticsActions.OnLongClick)

        rule.onNodeWithText("Done").assertExists()
    }

    @Test
    fun disabledItTakesNeitherATapNorAHold() {
        show(enabled = false)

        for (name in names) {
            node(name).assertIsNotEnabled().performClick()
            hold(name)
        }

        rule.onNodeWithText("Done").assertDoesNotExist()
        rule.runOnIdle { assertEquals(emptyList(), picked) }
    }

    @Test
    fun aColourThatIsNotInTheRowSelectsNothing() {
        selected = ArgbColor(0xFF123456.toInt())
        show()

        for (name in names) node(name).assertIsNotSelected()
    }

    @Test
    fun aRepeatedColourIsSelectedOnce() {
        val twice = DEFAULT_SWATCHES.toMutableList().also { it[0] = Palette.Red }
        show(colors = twice)

        rule.onAllNodesSelectedCount(1)
    }

    @Test
    fun onAWiderPhoneAllSevenDotsAreEquallyFarApart() {
        show(width = 356.dp)

        val lefts = names.map { node(it).getUnclippedBoundsInRoot().left.value }
        for ((a, b) in lefts.zipWithNext()) assertEquals(356f / 7, b - a, 1f, "$lefts")
    }

    @Test
    fun sevenFullSizeDotsFitWithTheLastFourWhereThePenHasThem() {
        show()

        for (name in names) node(name).assertWidthIsAtLeast(43.9.dp)
        assertEquals(138f, node("Red").getUnclippedBoundsInRoot().left.value, 1f)
        node("Red").assertIsSelected()
    }

    private fun androidx.compose.ui.test.junit4.ComposeContentTestRule.onAllNodesSelectedCount(
        count: Int,
    ) {
        onAllNodes(androidx.compose.ui.test.isSelected()).let {
            assertEquals(count, it.fetchSemanticsNodes().size)
        }
    }
}
