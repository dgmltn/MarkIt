package com.dgmltn.markit.app.tray

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertWidthIsAtLeast
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.withOpacity
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ColorPickerDialogTest {
    @get:Rule val rule = createComposeRule()

    @Test
    fun doneWithoutChangingAnythingReturnsTheSeedExactly() {
        val seeds =
            listOf(0xFF8E44AD, 0xFF123456, 0xFF7F7F80, 0x808E44AD).map { ArgbColor(it.toInt()) }
        var seed by mutableStateOf(seeds.first())
        val confirmed = mutableListOf<ArgbColor>()
        rule.setContent {
            MarkItTheme {
                key(seed) {
                    ColorPickerDialog(
                        initial = seed,
                        onConfirm = { confirmed += it },
                        onDismiss = {},
                    )
                }
            }
        }

        for (next in seeds) {
            seed = next
            rule.waitForIdle()
            rule.onNodeWithText("Done").performClick()
        }

        rule.runOnIdle {
            assertEquals(
                seeds.map { Integer.toHexString(it.argb) },
                confirmed.map { Integer.toHexString(it.argb) },
            )
        }
    }

    @Test
    fun aTranslucentSeedKeepsItsAlphaOnceThePickerIsTouched() {
        val confirmed = mutableListOf<ArgbColor>()
        rule.setContent {
            MarkItTheme {
                ColorPickerDialog(
                    initial = ArgbColor(0x808E44AD.toInt()),
                    onConfirm = { confirmed += it },
                    onDismiss = {},
                )
            }
        }

        rule.onNodeWithContentDescription("Saturation and brightness").performTouchInput {
            down(center)
            up()
        }
        rule.onNodeWithText("Done").performClick()

        rule.runOnIdle { assertEquals(listOf(0x80), confirmed.map { it.argb ushr 24 }) }
    }

    private val confirmed = mutableListOf<ArgbColor>()
    private val presets =
        mapOf(
            "Red" to Palette.Red,
            "Yellow" to Palette.Yellow,
            "White" to Palette.White,
            "Black" to Palette.Black,
            "Blue" to Palette.Blue,
            "Green" to Palette.Green,
            "Purple" to Palette.Purple,
        )

    private fun show(initial: Int) {
        rule.setContent {
            MarkItTheme {
                ColorPickerDialog(
                    initial = ArgbColor(initial),
                    onConfirm = { confirmed += it },
                    onDismiss = {},
                )
            }
        }
    }

    @Test
    fun eachPresetIsSelectedWhenTappedAndReturnedExactlyOnDone() {
        show(0xFF8E44AD.toInt())

        for (name in presets.keys) {
            val swatch = rule.onNodeWithContentDescription(name)
            swatch.assertIsNotSelected().performClick().assertIsSelected()
            rule.runOnIdle { assertEquals(presets.keys.indexOf(name), confirmed.size) }
            rule.onNodeWithText("Done").performClick()
        }

        rule.runOnIdle { assertEquals(presets.values.toList(), confirmed) }
    }

    @Test
    fun aPresetKeepsATranslucentSeedsAlpha() {
        show(0x808E44AD.toInt())

        rule.onNodeWithContentDescription("Red").performClick().assertIsSelected()
        rule.onNodeWithText("Done").performClick()

        rule.runOnIdle { assertEquals(listOf(Palette.Red.withOpacity(0x80 / 255f)), confirmed) }
    }

    @Test
    fun theSevenPresetsFit() {
        show(0xFF8E44AD.toInt())

        for (name in presets.keys) {
            rule.onNodeWithContentDescription(name).assertWidthIsAtLeast(39.9.dp)
        }
    }
}
