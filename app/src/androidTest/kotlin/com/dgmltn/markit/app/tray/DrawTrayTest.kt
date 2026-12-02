package com.dgmltn.markit.app.tray

import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsEnabled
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
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.domain.editor.Ink
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.runner.RunWith

/** In the 320dp a 360dp-wide phone leaves between the panel's margins. */
@RunWith(AndroidJUnit4::class)
class DrawTrayTest {
    @get:Rule val rule = createComposeRule()

    private val inks = mutableListOf<Ink>()
    private val colors = mutableListOf<ArgbColor>()
    private val replaced = mutableListOf<Pair<Int, ArgbColor>>()
    private val swatches = listOf("Red", "Yellow", "Black", "Blue")

    private fun node(name: String) = rule.onNodeWithContentDescription(name)

    private fun show(
        ink: Ink = Ink.Solid,
        color: ArgbColor = Palette.Red,
        canBlur: Boolean = true,
        width: Dp = 320.dp,
    ) {
        rule.setContent {
            MarkItTheme {
                DrawTray(
                    ink = ink,
                    color = color,
                    solidColor = Palette.Red,
                    highlightColor = Palette.Yellow,
                    canBlur = canBlur,
                    widthDp = 8f,
                    swatches = DEFAULT_SWATCHES.toImmutableList(),
                    onReplaceSwatch = { index, color -> replaced += index to color },
                    thicknessDescription = "Pen thickness",
                    onInkChange = { inks += it },
                    onColorChange = { colors += it },
                    onWidthChange = {},
                    onWidthCommit = {},
                    modifier = Modifier.width(width),
                )
            }
        }
    }

    @Test
    fun eachInkReportsItself() {
        show()

        for (name in listOf("Solid", "Highlight", "Blur")) node(name).performClick()

        rule.runOnIdle { assertEquals(listOf(Ink.Solid, Ink.Highlight, Ink.Blur), inks) }
    }

    @Test
    fun onlyTheInkInUseIsSelected() {
        show(ink = Ink.Highlight, color = Palette.Yellow)

        node("Highlight").assertIsSelected()
        node("Solid").assertIsNotSelected()
        node("Blur").assertIsNotSelected()
        node("Yellow").assertIsSelected()
    }

    @Test
    fun withBlurEveryColourIsOffAndUnselected() {
        show(ink = Ink.Blur)

        node("Blur").assertIsSelected()
        for (name in swatches) node(name).assertIsNotEnabled().assertIsNotSelected().performClick()
        rule.runOnIdle { assertEquals(emptyList(), colors) }
        node("Pen thickness").assertIsEnabled()
    }

    @Test
    fun onlyTheLastFourSwatchesShowAndHoldingOneReplacesItInTheWholeSet() {
        show()

        node("White").assertDoesNotExist()
        node("Red").performTouchInput { longClick() }
        rule.onNodeWithText("Done").performClick()

        rule.runOnIdle {
            assertEquals(listOf(3 to Palette.Red), replaced)
            assertEquals(listOf(Palette.Red), colors)
        }
    }

    @Test
    fun withBlurHoldingAColourDoesNothing() {
        show(ink = Ink.Blur)

        for (name in swatches) node(name).performTouchInput { longClick() }

        rule.onNodeWithText("Done").assertDoesNotExist()
    }

    @Test
    fun withoutBlurTheColoursStayWhereTheyWere() {
        show(canBlur = false)

        node("Blur").assertDoesNotExist()
        assertEquals(138f, node("Red").getUnclippedBoundsInRoot().left.value, 1f)
    }

    @Test
    fun withBlurTheColoursStartInTheSamePlace() {
        show()

        assertEquals(138f, node("Red").getUnclippedBoundsInRoot().left.value, 1f)
    }

    @Test
    fun onAWiderPhoneInksAndColoursAreEquallyFarApart() {
        show(width = 356.dp)

        val dots = listOf("Solid", "Highlight", "Blur") + swatches
        val lefts = dots.map { node(it).getUnclippedBoundsInRoot().left.value }
        for ((a, b) in lefts.zipWithNext()) assertEquals(356f / 7, b - a, 1f, "$lefts")
    }

    @Test
    fun everyDotIsFullWidthAndTheTrayFitsItsPanel() {
        show()

        for (name in listOf("Solid", "Highlight", "Blur") + swatches) {
            node(name).assertWidthIsAtLeast(43.9.dp)
        }
        assertTrue(node("Blue").getUnclippedBoundsInRoot().right <= 320.5.dp)
        assertTrue(node("Pen thickness").getUnclippedBoundsInRoot().bottom <= 102.dp)
    }
}
