package com.dgmltn.markit.app.theme

import androidx.compose.ui.graphics.Color
import kotlin.test.Test
import kotlin.test.assertEquals

class AccentTest {
    @Test
    fun aLightAccentGetsTheDarkOnColourAndATintedContainer() {
        val accent = accentFrom(Color(0xFFFFD60A))

        assertEquals(Color(0xFF0D0E10), accent.onAccent)
        assertEquals(Color(85, 79, 43), accent.container)
    }

    @Test
    fun aDarkAccentGetsWhiteAsTheOnColour() {
        assertEquals(Color.White, accentFrom(Color(0xFF1A3A8A)).onAccent)
    }
}
