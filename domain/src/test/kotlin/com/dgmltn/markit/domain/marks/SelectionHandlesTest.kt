package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.geometry.assertPointEquals
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.TextStyleKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull

class SelectionHandlesTest {
    private val arrow =
        ArrowMark(
            MarkId("a"),
            Point(0f, 0f),
            Point(100f, 0f),
            null,
            ArrowHead.Filled,
            ArgbColor.White,
            8f,
        )

    @Test
    fun handleCountsPerMarkType() {
        val stroke = stroke("s", listOf(Point(-5f, -5f), Point(5f, 5f)))

        assertEquals(9, selectionHandles(stroke, FixedMeasurer, 1f, false).size)
        assertEquals(5, selectionHandles(sticker(), FixedMeasurer, 1f, false).size)
        assertEquals(2, selectionHandles(arrow, FixedMeasurer, 1f, false).size)
        assertEquals(3, selectionHandles(arrow, FixedMeasurer, 1f, true).size)
    }

    @Test
    fun rotateHandleIsAboveAnUnrotatedSticker() {
        val handles = selectionHandles(sticker(), FixedMeasurer, 1f, false)
        val rotate = handles.single { it.kind == HandleKind.Rotate }

        assertPointEquals(Point(0f, -50f - 49f), rotate.position)
    }

    @Test
    fun rotateHandleFollowsTheMarksOwnUpDirection() {
        val mark = sticker(transform = Transform2D(Point(0f, 0f), rotationDegrees = 90f))
        val rotate =
            selectionHandles(mark, FixedMeasurer, 1f, false).single { it.kind == HandleKind.Rotate }

        assertPointEquals(Point(99f, 0f), rotate.position)
    }

    @Test
    fun offsetsIgnoreTheMarksOwnScale() {
        val mark = sticker(transform = Transform2D(Point(0f, 0f), 2f, 2f))
        val corner =
            selectionHandles(mark, FixedMeasurer, 1f, false).single {
                it.kind == HandleKind.TopLeft
            }

        assertPointEquals(Point(-108f, -108f), corner.position)
    }

    @Test
    fun hitHandleReturnsTheNearestWithinRadius() {
        val handles = selectionHandles(arrow, FixedMeasurer, 1f, false)

        assertEquals(HandleKind.ArrowEnd, hitHandle(handles, Point(95f, 3f), 10f)?.kind)
        assertNull(hitHandle(handles, Point(50f, 50f), 10f))
    }

    @Test
    fun handleOffsetsAndReachScaleWithImagePxPerDp() {
        for (ppd in listOf(0.2f, 12f)) {
            val handles = selectionHandles(sticker(), FixedMeasurer, ppd, false)
            val radius = 22f * ppd
            val corner = -(50f + 8f * ppd)
            val topLeft = handles.single { it.kind == HandleKind.TopLeft }
            val rotate = handles.single { it.kind == HandleKind.Rotate }

            assertPointEquals(Point(corner, corner), topLeft.position)
            assertPointEquals(Point(0f, -(50f + 49f * ppd)), rotate.position)

            val near = topLeft.position + Point(-0.9f * radius, 0f)
            assertEquals(HandleKind.TopLeft, hitHandle(handles, near, radius)?.kind)

            val far = topLeft.position + Point(-1.5f * radius, 0f)
            assertNull(hitHandle(handles, far, radius))
        }
    }

    @Test
    fun theBendHandleSitsOnTheCurvesMidpoint() {
        val straight = selectionHandles(arrow, FixedMeasurer, 1f, true)
        val bent = arrow.copy(bend = bendForMidpoint(arrow.start, arrow.end, Point(50f, 30f)))
        val curved = selectionHandles(bent, FixedMeasurer, 1f, false)

        assertPointEquals(
            Point(50f, 0f),
            straight.single { it.kind == HandleKind.ArrowBend }.position,
        )
        assertPointEquals(
            Point(50f, 30f),
            curved.single { it.kind == HandleKind.ArrowBend }.position,
        )
    }

    @Test
    fun aStrokesEdgeHandlesSitMidwayAlongTheOutline() {
        val stroke = stroke("s", listOf(Point(-40f, -20f), Point(40f, 20f)), width = 0f)
        val handles = selectionHandles(stroke, FixedMeasurer, 1f, false).associateBy { it.kind }

        assertPointEquals(Point(0f, -28f), handles.getValue(HandleKind.Top).position)
        assertPointEquals(Point(48f, 0f), handles.getValue(HandleKind.Right).position)
        assertPointEquals(Point(0f, 28f), handles.getValue(HandleKind.Bottom).position)
        assertPointEquals(Point(-48f, 0f), handles.getValue(HandleKind.Left).position)
    }

    @Test
    fun aTextMarkHasCornerAndRotateHandlesOnly() {
        val text =
            TextMark(
                MarkId("t"),
                "Hi",
                TextStyleKind.Box,
                ArgbColor.White,
                fontSize = 50f,
                transform = Transform2D(Point(0f, 0f)),
            )
        val kinds = selectionHandles(text, FixedMeasurer, 1f, false).map { it.kind }

        assertEquals(
            listOf(
                HandleKind.TopLeft,
                HandleKind.TopRight,
                HandleKind.BottomRight,
                HandleKind.BottomLeft,
                HandleKind.Rotate,
            ),
            kinds,
        )
    }
}
