package com.dgmltn.markit.app.tray

import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.TextStyleKind
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class TextTrayTest {
    @get:Rule val rule = createComposeRule()

    private fun showTray() {
        rule.setContent {
            MarkItTheme {
                TextTray(
                    color = Palette.Yellow,
                    style = TextStyleKind.Box,
                    canDelete = true,
                    swatches = DEFAULT_SWATCHES.toImmutableList(),
                    onReplaceSwatch = { _, _ -> },
                    onColorChange = {},
                    onStyleChange = {},
                    onDelete = {},
                )
            }
        }
    }

    @Test
    fun everyStyleSegmentIsAtLeast44dpTall() {
        showTray()

        for (label in listOf("Plain", "Box", "Outline")) {
            rule
                .onNodeWithText(label)
                .assert(SemanticsMatcher.expectValue(SemanticsProperties.Role, Role.RadioButton))
                .assertHeightIsAtLeast(44.dp)
        }
    }

    @Test
    fun aPressedSegmentRipplesOnlyInsideItsPill() {
        showTray()
        val segment = rule.onNodeWithText("Plain")
        val margin = with(rule.density) { 2.dp.roundToPx() }
        val inset = with(rule.density) { 6.dp.roundToPx() }
        fun topEdge() = segment.captureToImage().toPixelMap().let { it[it.width / 2, margin] }
        fun insidePill() = segment.captureToImage().toPixelMap().let { it[inset, it.height / 2] }
        val before = topEdge()
        val beforeInside = insidePill()

        segment.performTouchInput { down(center) }
        rule.waitForIdle()
        Thread.sleep(RIPPLE_SHOWN_MS)

        assertEquals(before, topEdge())
        assertNotEquals(beforeInside, insidePill())
        segment.performTouchInput { up() }
    }

    private companion object {
        /** The platform ripple animates in real time, not on the test clock. */
        const val RIPPLE_SHOWN_MS = 300L
    }
}
