package com.dgmltn.markit.app.editor

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.geometry.Affine
import kotlin.test.BeforeTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertTrue
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CanvasGesturesTest {
    @get:Rule val rule = createComposeRule()

    private val intents = mutableListOf<EditorIntent>()
    private val canvas
        get() = rule.onNodeWithTag(CANVAS)

    @BeforeTest
    fun setUp() {
        rule.setContent {
            Box(
                Modifier.size(320.dp)
                    .testTag(CANVAS)
                    .canvasGestures(
                        viewToImage = { Affine.Identity },
                        onIntent = { intents += it },
                    ),
            )
        }
    }

    @Test
    fun aOneFingerDragStartsMovesAndEnds() {
        canvas.performTouchInput {
            down(center)
            moveBy(Offset(120f, 0f))
            moveBy(Offset(80f, 60f))
            up()
        }

        rule.runOnIdle {
            assertIs<EditorIntent.DragStart>(intents.first())
            assertTrue(intents.drop(1).dropLast(1).all { it is EditorIntent.DragMove }, "$intents")
            assertTrue(intents.size > 2, "$intents")
            assertEquals(EditorIntent.DragEnd, intents.last())
        }
    }

    @Test
    fun aTapIsReportedAsATap() {
        canvas.performTouchInput { click(center) }

        rule.runOnIdle {
            assertEquals(EditorIntent.DragCancel, intents[intents.lastIndex - 1])
            assertIs<EditorIntent.Tap>(intents.last())
        }
    }

    @Test
    fun aSecondFingerCancelsTheDragAndPinches() {
        canvas.performTouchInput {
            down(0, center - Offset(100f, 0f))
            moveBy(0, Offset(-60f, 0f))
            down(1, center + Offset(100f, 0f))
            moveBy(1, Offset(40f, 30f))
            moveBy(1, Offset(40f, 30f))
            up(1)
            up(0)
        }

        rule.runOnIdle {
            val cancel = intents.indexOf(EditorIntent.DragCancel)
            val firstPinch = intents.indexOfFirst { it is EditorIntent.Pinch }
            assertTrue(cancel in 1 until firstPinch, "$intents")
            assertEquals(EditorIntent.PinchEnd, intents.last())
            val pinches = intents.filterIsInstance<EditorIntent.Pinch>()
            val zoom = pinches.fold(1f) { total, pinch -> total * pinch.zoom }
            val turn = pinches.sumOf { it.rotationDegrees.toDouble() }
            assertTrue(zoom > 1f, "fingers moving apart zoom in: $zoom")
            assertTrue(turn > 0.0, "a clockwise twist turns positive: $turn")
        }
    }

    private companion object {
        const val CANVAS = "canvas"
    }
}
