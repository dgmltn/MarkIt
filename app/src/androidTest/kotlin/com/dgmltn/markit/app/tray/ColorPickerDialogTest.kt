package com.dgmltn.markit.app.tray

import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.domain.model.ArgbColor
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
}
