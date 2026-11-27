package com.dgmltn.markit.app.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Rect
import com.dgmltn.markit.domain.geometry.Size
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class FloatingBarPlacementTest {
    private val canvas = Rect(0f, 0f, 1000f, 1400f)
    private val bar = Size(400f, 130f)
    private val gap = 30f
    private val farAway = Rect(-500f, -500f, -400f, -400f)

    @Test
    fun aBarThatFitsSitsAboveTheSelectionCentred() {
        val selection = Rect(400f, 600f, 600f, 800f)

        val offset = floatingBarOffset(selection, bar, canvas, farAway, gap)

        assertEquals(Point(300f, 600f - gap - 130f), offset)
    }

    @Test
    fun aSelectionAtTheTopPutsTheBarBelow() {
        val selection = Rect(400f, 20f, 600f, 300f)

        val offset = floatingBarOffset(selection, bar, canvas, farAway, gap)

        assertEquals(300f + gap, offset.y)
    }

    @Test
    fun aSelectionNearTheLeftEdgeKeepsTheBarInside() {
        val selection = Rect(0f, 600f, 100f, 700f)

        val offset = floatingBarOffset(selection, bar, canvas, farAway, gap)

        assertEquals(0f, offset.x)
    }

    @Test
    fun aSelectionFillingTheCanvasKeepsTheBarInside() {
        val offset = floatingBarOffset(canvas, bar, canvas, farAway, gap)

        assertTrue(offset.x >= 0f && offset.x + bar.width <= canvas.right)
        assertTrue(offset.y >= 0f && offset.y + bar.height <= canvas.bottom)
    }

    @Test
    fun theBarNeverCoversTheAvoidedRect() {
        val avoid = Rect(700f, 0f, 1000f, 200f)
        val selections =
            listOf(
                Rect(800f, 300f, 900f, 400f),
                Rect(700f, 150f, 1000f, 1400f),
                Rect(0f, 0f, 1000f, 1400f),
                Rect(600f, 200f, 1000f, 300f),
            )

        for (selection in selections) {
            val offset = floatingBarOffset(selection, bar, canvas, avoid, gap)
            val placed = Rect(offset.x, offset.y, offset.x + bar.width, offset.y + bar.height)

            assertFalse(placed.overlaps(avoid), "$selection put the bar at $placed")
            assertTrue(placed.left >= 0f && placed.right <= 1000f, "$placed")
            assertTrue(placed.top >= 0f && placed.bottom <= 1400f, "$placed")
        }
    }

    private fun Rect.overlaps(other: Rect): Boolean =
        left < other.right && other.left < right && top < other.bottom && other.top < bottom
}
