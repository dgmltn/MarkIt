package com.dgmltn.markit.app.tray

import androidx.compose.foundation.background
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performKeyInput
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.pressKey
import androidx.compose.ui.test.requestFocus
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.Ink
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ThicknessSliderTest {
    @get:Rule val rule = createComposeRule()

    private val ticks = mutableListOf<HapticFeedbackType>()
    private val commits = mutableListOf<Float?>()
    @Suppress("MutableStateAutoboxing") // a nullable Float has no primitive state
    private var width by mutableStateOf<Float?>(5f)

    private val haptics =
        object : HapticFeedback {
            override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) {
                ticks += hapticFeedbackType
            }
        }

    private fun showOutlineSlider(direction: LayoutDirection = LayoutDirection.Ltr) {
        rule.setContent {
            CompositionLocalProvider(
                LocalHapticFeedback provides haptics,
                LocalLayoutDirection provides direction,
            ) {
                MarkItTheme {
                    ThicknessSlider(
                        widthDp = width,
                        onWidthChange = {},
                        onWidthCommit = {
                            commits += it
                            width = it
                        },
                        color = Tokens.Text,
                        contentDescription = "Outline width",
                        valueRange = 1f..12f,
                        noneStopLabel = "No outline",
                    )
                }
            }
        }
    }

    private fun setPosition(position: Int) {
        rule.onNodeWithContentDescription("Outline width").performSemanticsAction(
            SemanticsActions.SetProgress,
        ) {
            it(position.toFloat())
        }
    }

    @Test
    fun enteringAndLeavingTheStopTickOnceEach() {
        showOutlineSlider()

        setPosition(0)
        rule.runOnIdle { assertEquals(listOf(HapticFeedbackType.SegmentTick), ticks) }

        setPosition(3)
        rule.runOnIdle { assertEquals(List(2) { HapticFeedbackType.SegmentTick }, ticks) }

        setPosition(6)
        rule.runOnIdle { assertEquals(2, ticks.size) }
    }

    @Test
    fun aDragThatSettlesOnTheStopTicksOnce() {
        showOutlineSlider()

        rule.onNodeWithContentDescription("Outline width").performTouchInput {
            down(center)
            moveTo(centerLeft + Offset(4f, 0f))
            moveTo(centerLeft)
            moveTo(centerLeft + Offset(2f, 0f))
            up()
        }

        rule.runOnIdle {
            assertEquals(listOf(HapticFeedbackType.SegmentTick), ticks)
            assertEquals(listOf<Float?>(null), commits)
        }
    }

    @Test
    fun aDragOntoTheStopAndOffAgainTicksTwiceAndCommitsAWidth() {
        showOutlineSlider()

        rule.onNodeWithContentDescription("Outline width").performTouchInput {
            down(center)
            moveTo(centerLeft)
            moveTo(center)
            up()
        }

        rule.runOnIdle {
            assertEquals(List(2) { HapticFeedbackType.SegmentTick }, ticks)
            assertEquals(1, commits.size)
            assertTrue(commits.single() != null)
        }
    }

    @Test
    fun changesFromOutsideDoNotTick() {
        showOutlineSlider()

        width = null
        rule.waitForIdle()
        width = 7f
        rule.waitForIdle()

        rule.runOnIdle { assertEquals(emptyList(), ticks) }
    }

    /** The pixels of a red slider that are the pale track, which is the only other light colour. */
    private fun palePixelsAt(widthDp: Float): Int {
        rule.setContent {
            MarkItTheme {
                ThicknessSlider(
                    widthDp = widthDp,
                    onWidthChange = {},
                    onWidthCommit = {},
                    color = Color.Red,
                    contentDescription = "Width",
                    modifier = Modifier.background(Tokens.Panel),
                )
            }
        }
        val pixels = rule.onNodeWithContentDescription("Width").captureToImage().toPixelMap()
        return (0 until pixels.width).sumOf { x ->
            (0 until pixels.height).count { y ->
                pixels[x, y].let { it.red > 0.8f && it.green > 0.6f && it.blue > 0.6f }
            }
        }
    }

    @Test
    fun theFillReachesTheThumbAtTheThickestWidth() {
        assertEquals(0, palePixelsAt(24f))
    }

    @Test
    fun theTrackIsStillPaleAheadOfTheThumb() {
        assertTrue(palePixelsAt(12f) > 0)
    }

    @Test
    fun thePenSliderStillReportsWidthsOverItsRange() {
        rule.setContent {
            CompositionLocalProvider(LocalHapticFeedback provides haptics) {
                MarkItTheme {
                    DrawTray(
                        ink = Ink.Solid,
                        color = Palette.Red,
                        solidColor = Palette.Red,
                        highlightColor = Palette.Yellow,
                        canBlur = true,
                        widthDp = 8f,
                        swatches = DEFAULT_SWATCHES.toImmutableList(),
                        onReplaceSwatch = { _, _ -> },
                        thicknessDescription = "Pen thickness",
                        onInkChange = {},
                        onColorChange = {},
                        onWidthChange = {},
                        onWidthCommit = { commits += it },
                    )
                }
            }
        }
        val slider = rule.onNodeWithContentDescription("Pen thickness")

        slider.assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "8.0"))
        val range = slider.fetchSemanticsNode().config[SemanticsProperties.ProgressBarRangeInfo]
        assertEquals(8f, range.current, absoluteTolerance = 1e-3f)
        assertEquals(1f..24f, range.range)
        assertEquals(22, range.steps)
        slider.performSemanticsAction(SemanticsActions.SetProgress) { it(10f) }

        rule.runOnIdle {
            assertEquals(listOf<Float?>(10f), commits)
            assertEquals(emptyList(), ticks)
        }
    }

    private val outline
        get() = rule.onNodeWithContentDescription("Outline width")

    private fun tapAt(x: Float) {
        outline.performTouchInput {
            down(Offset(x, centerY))
            up()
        }
        rule.waitForIdle()
    }

    /**
     * The furthest x from the left, found by tapping from a 5dp width, at which a tap picks no
     * outline.
     */
    private fun noOutlineEdge(): Float {
        var inside = 0f
        var outside = outline.fetchSemanticsNode().size.width / 4f
        repeat(14) {
            val mid = (inside + outside) / 2f
            width = 5f
            rule.waitForIdle()
            tapAt(mid)
            if (width == null) inside = mid else outside = mid
        }
        return inside
    }

    @OptIn(ExperimentalTestApi::class)
    private fun press(key: Key) {
        outline.performKeyInput { pressKey(key) }
        rule.waitForIdle()
    }

    @Test
    fun aTapOnTheThumbThatDoesNotMoveItChangesNothing() {
        val changes = mutableListOf<Float?>()
        rule.setContent {
            MarkItTheme {
                ThicknessSlider(
                    widthDp = 8.4f,
                    onWidthChange = { changes += it },
                    onWidthCommit = { commits += it },
                    color = Tokens.Text,
                    contentDescription = "Pen thickness",
                )
            }
        }

        rule.onNodeWithContentDescription("Pen thickness").performTouchInput {
            val inset = 8.dp.toPx()
            down(Offset(inset + 7f / 23f * (width - 2 * inset), centerY))
            up()
        }

        rule.runOnIdle {
            assertEquals(emptyList(), changes)
            assertEquals(emptyList(), commits)
        }
    }

    @Test
    fun theStopIsLeftOnlyAQuarterStepPastItsZoneAndEnteredAtItsEdge() {
        showOutlineSlider()
        val edge = noOutlineEdge()
        val step = outline.fetchSemanticsNode().size.width / 13f
        width = null
        rule.waitForIdle()
        commits.clear()
        ticks.clear()

        tapAt(edge + 0.1f * step)
        rule.runOnIdle {
            assertEquals(emptyList(), commits)
            assertEquals(emptyList(), ticks)
        }

        tapAt(edge + 0.45f * step)
        rule.runOnIdle { assertEquals(listOf<Float?>(1f), commits) }

        tapAt(edge + 0.1f * step)
        rule.runOnIdle { assertEquals(listOf<Float?>(1f), commits) }

        tapAt(edge - 0.1f * step)
        rule.runOnIdle {
            assertEquals(listOf(1f, null), commits)
            assertEquals(List(2) { HapticFeedbackType.SegmentTick }, ticks)
        }
    }

    @Test
    fun pageKeysMoveThreePositionsAndHomeAndEndGoToTheEnds() {
        showOutlineSlider()
        outline.requestFocus()

        press(Key.PageUp)
        press(Key.MoveEnd)
        press(Key.PageUp)
        press(Key.PageDown)
        press(Key.MoveHome)
        press(Key.PageDown)

        rule.runOnIdle { assertEquals(listOf(8f, 12f, 9f, null), commits) }
    }

    @Test
    fun arrowKeysFollowTheLayoutDirection() {
        showOutlineSlider(LayoutDirection.Rtl)
        outline.requestFocus()

        press(Key.DirectionRight)
        press(Key.DirectionRight)
        press(Key.DirectionLeft)
        press(Key.DirectionUp)
        press(Key.DirectionDown)

        rule.runOnIdle { assertEquals(listOf<Float?>(4f, 3f, 4f, 5f, 4f), commits) }
    }

    @Test
    fun twoStepsToTheStopWithinOneFrameTickAndCommitOnce() {
        showOutlineSlider()
        val setProgress = outline.fetchSemanticsNode().config[SemanticsActions.SetProgress].action!!

        rule.runOnUiThread {
            setProgress(0f)
            setProgress(0f)
        }

        rule.runOnIdle {
            assertEquals(listOf<Float?>(null), commits)
            assertEquals(listOf(HapticFeedbackType.SegmentTick), ticks)
        }
    }
}
