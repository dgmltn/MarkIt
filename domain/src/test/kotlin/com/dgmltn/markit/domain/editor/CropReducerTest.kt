package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Affine
import com.dgmltn.markit.domain.geometry.CropBox
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Viewport
import com.dgmltn.markit.domain.geometry.assertPointEquals
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class CropReducerTest : EditorTestBase() {
    private val tolerance = 1e-2f
    private val full = ImageTransform.full(imageSize)
    private val noPan = Point(0f, 0f)

    private val EditorState.transform: ImageTransform
        get() = checkNotNull(crop).transform

    private val EditorState.box: CropBox
        get() = transform.crop

    private fun assertBoxEquals(expected: CropBox, actual: CropBox) {
        assertPointEquals(expected.center, actual.center, tolerance)
        assertEquals(expected.width, actual.width, tolerance, "width of $actual")
        assertEquals(expected.height, actual.height, tolerance, "height of $actual")
    }

    private fun assertAllClose(expected: List<Float>, actual: List<Float>, within: Float) {
        assertEquals(expected.size, actual.size)
        assertTrue(expected.zip(actual).all { (e, a) -> abs(e - a) <= within }, "$actual")
    }

    /** The state after each move of a drag already started in [grabbed], in order. */
    private fun List<Point>.moves(grabbed: EditorState): List<EditorState> =
        runningFold(grabbed) { state, point -> reduce(state, EditorIntent.DragMove(point)) }.drop(1)

    private fun EditorState.pinch(
        zoom: Float = 1f,
        rotationDegrees: Float = 0f,
        pan: Point = noPan,
    ): EditorState = apply(EditorIntent.Pinch(zoom, rotationDegrees, pan), EditorIntent.PinchEnd)

    @Test
    fun aPhotoOpensOnCropWithTheFrameOnItsTransform() {
        val state = initialEditorState(document(), imageSize)

        assertEquals(Tool.Crop, state.tool)
        assertEquals(CropSession(state.document.transform), state.crop)
    }

    @Test
    fun aRestoredCroppedEditOpensOnItsSavedCropAndIsNotDirty() {
        val cropped = ImageTransform(CropBox(Point(400f, 300f), 200f, 100f), 10f, flipH = true)
        val restored = document(transform = cropped)

        val state = initialEditorState(restored, imageSize, cleanDocument = restored)

        assertEquals(CropSession(cropped), state.crop)
        assertFalse(state.isDirty)
        assertEquals(state, reduce(state, EditorIntent.SelectTool(Tool.Crop)))
    }

    @Test
    fun enteringCropOnACroppedDocumentStartsWithItsTransform() {
        val cropped = ImageTransform(CropBox(Point(400f, 300f), 200f, 100f), 10f, flipH = true)

        val state = initial(Tool.Crop, document(transform = cropped))

        assertEquals(cropped, state.transform)
        assertEquals(CropAspect.Free, checkNotNull(state.crop).aspect)
    }

    @Test
    fun squareSnapsToTheLargestSquareInsideTheFrame() {
        val state = initial(Tool.Crop).apply(EditorIntent.CropSetAspect(CropAspect.Square))

        assertEquals(CropBox(Point(500f, 400f), 800f, 800f), state.box)
        assertEquals(CropAspect.Square, checkNotNull(state.crop).aspect)
    }

    @Test
    fun aspectIsTheRatioOfTheFrameAsSeenOnScreen() {
        val state =
            initial(Tool.Crop)
                .apply(EditorIntent.CropRotate, EditorIntent.CropSetAspect(CropAspect.SixteenNine))

        assertBoxEquals(CropBox(Point(500f, 400f), 800f, 450f), state.box)
    }

    @Test
    fun anAspectOnAMinimumFrameKeepsTheShorterSideAtTheMinimum() {
        val minimum = 44f * pxPerDp
        val small = ImageTransform(CropBox(Point(500f, 400f), minimum, minimum))

        val wide =
            initial(Tool.Crop, document(transform = small))
                .apply(EditorIntent.CropSetAspect(CropAspect.SixteenNine))
        val tall =
            initial(Tool.Crop, document(transform = small))
                .apply(EditorIntent.CropSetAspect(CropAspect.ThreeFour))

        assertBoxEquals(CropBox(Point(500f, 400f), minimum * 16f / 9f, minimum), wide.box)
        assertBoxEquals(CropBox(Point(500f, 400f), minimum, minimum * 4f / 3f), tall.box)
    }

    @Test
    fun anAspectOnAMinimumFrameAtAnEdgeGrowsInsideThePicture() {
        val minimum = 44f * pxPerDp
        val atEdge = ImageTransform(CropBox(Point(minimum / 2f, 400f), minimum, minimum))

        val state =
            initial(Tool.Crop, document(transform = atEdge))
                .apply(EditorIntent.CropSetAspect(CropAspect.SixteenNine))

        val width = minimum * 16f / 9f
        assertBoxEquals(CropBox(Point(width / 2f, 400f), width, minimum), state.box)
        assertTrue(state.transform.isInside(imageSize))
    }

    @Test
    fun anAspectThatCannotFitAtTheMinimumLeavesTheFrameButSelectsTheChip() {
        val minimum = 44f * pxPerDp
        val narrowImage = Size(minimum + 20f, 800f)
        val frame = ImageTransform(CropBox(Point(narrowImage.width / 2f, 400f), minimum, minimum))
        val start =
            initialEditorState(document(transform = frame), narrowImage)
                .apply(EditorIntent.ViewportChanged(pxPerDp), EditorIntent.SelectTool(Tool.Crop))

        val state = reduce(start, EditorIntent.CropSetAspect(CropAspect.SixteenNine))

        assertEquals(frame.crop, state.box)
        assertEquals(CropAspect.SixteenNine, checkNotNull(state.crop).aspect)
        assertEquals(start.history, state.history)
    }

    @Test
    fun pinchingOutHalvesTheFrameAboutItsCentre() {
        val state = initial(Tool.Crop).pinch(zoom = 2f)

        assertBoxEquals(CropBox(Point(500f, 400f), 500f, 400f), state.box)
    }

    @Test
    fun twistingShrinksTheFrameToFitAndKeepsItsAspect() {
        val state = initial(Tool.Crop).pinch(rotationDegrees = 15f)

        assertEquals(345f, state.transform.rotationDegrees, tolerance)
        assertEquals(1000f / 800f, state.box.width / state.box.height, 1e-4f)
        assertTrue(state.box.width < 1000f)
        assertTrue(state.transform.isInside(imageSize))
    }

    @Test
    fun twistingClockwiseTurnsThePictureClockwiseOnScreen() {
        for (flipH in listOf(false, true)) {
            val start =
                initial(Tool.Crop).let { if (flipH) it.apply(EditorIntent.CropFlip) else it }
            val twisted = start.pinch(rotationDegrees = 15f)

            val turn = screenAngle(twisted.transform) - screenAngle(start.transform)

            assertEquals(15f, normalized(turn), tolerance, "flipH=$flipH")
        }
    }

    @Test
    fun panningFarPastTheEdgeStopsTheFrameInsideWithoutShrinkingIt() {
        val zoomed = initial(Tool.Crop).pinch(zoom = 2f)

        val panned = zoomed.pinch(pan = Point(-5000f, 3000f))

        assertTrue(panned.transform.isInside(imageSize))
        assertEquals(zoomed.box.width, panned.box.width, tolerance)
        assertEquals(zoomed.box.height, panned.box.height, tolerance)
        assertPointEquals(Point(750f, 200f), panned.box.center, tolerance)
    }

    @Test
    fun pinchingInCannotZoomOutPastThePicture() {
        val state = initial(Tool.Crop).pinch(zoom = 0.5f)

        assertBoxEquals(full.crop, state.box)
        assertEquals(0f, state.transform.rotationDegrees)
    }

    @Test
    fun draggingTopLeftFarOutwardStopsInsideTheImage() {
        val shrunk = initial(Tool.Crop).drag(Point(0f, 0f), Point(300f, 300f))
        assertBoxEquals(CropBox(Point(650f, 550f), 700f, 500f), shrunk.box)

        val grown = shrunk.drag(Point(300f, 300f), Point(-500f, -200f))

        assertTrue(grown.transform.isInside(imageSize))
        assertTrue(grown.box.width > 700f && grown.box.height > 500f)
        assertNull(grown.gesture)
    }

    @Test
    fun draggingTheBodyMovesTheFrameWithoutResizingIt() {
        val shrunk = initial(Tool.Crop).drag(Point(0f, 0f), Point(300f, 300f))

        val moved = shrunk.drag(Point(650f, 550f), Point(600f, 500f))
        val stopped = shrunk.drag(Point(650f, 550f), Point(-2000f, 550f))

        assertBoxEquals(CropBox(Point(600f, 500f), 700f, 500f), moved.box)
        assertEquals(700f, stopped.box.width, tolerance)
        assertTrue(stopped.transform.isInside(imageSize))
        assertEquals(0f, stopped.box.corners(0f)[0].x, 1f)
    }

    @Test
    fun aCornerDraggedStraightUpWithSidewaysWobbleFollowsTheFinger() {
        val grabbed = reduce(initial(Tool.Crop), EditorIntent.DragStart(Point(1000f, 800f)))
        val fingers =
            listOf(
                Point(1000f, 700f),
                Point(1002f, 600f),
                Point(998f, 500f),
                Point(1003f, 400f),
                Point(1000f, 300f),
            )

        val boxes = fingers.moves(grabbed).map { it.box }

        assertAllClose(listOf(700f, 600f, 500f, 400f, 300f), boxes.map { it.height }, 1f)
        assertTrue(boxes.all { it.width >= 998f - tolerance }, "$boxes")
        assertTrue(fingers.moves(grabbed).all { it.transform.isInside(imageSize) })
    }

    @Test
    fun theBodyDraggedAlongAnEdgeSlidesAlongIt() {
        val onLeftEdge = initial(Tool.Crop).drag(Point(1000f, 800f), Point(700f, 500f))
        assertBoxEquals(CropBox(Point(350f, 250f), 700f, 500f), onLeftEdge.box)
        val grabbed = reduce(onLeftEdge, EditorIntent.DragStart(Point(350f, 250f)))

        val centres =
            listOf(Point(340f, 300f), Point(345f, 350f), Point(290f, 400f)).moves(grabbed).map {
                it.box.center
            }

        assertAllClose(listOf(300f, 350f, 400f), centres.map { it.y }, tolerance)
        assertTrue(centres.all { abs(it.x - 350f) <= tolerance }, "$centres")
    }

    /** Pulls the top-right corner of a frame turned by [degrees] outward by [step] each move. */
    private fun turnedCornerPull(degrees: Float, step: Point, moves: Int): List<CropBox> {
        val turned = initial(Tool.Crop).pinch(zoom = 2f, rotationDegrees = degrees)
        val rotation = turned.transform.rotationDegrees
        val corner = turned.box.corners(rotation)[1]
        val grabbed = reduce(turned, EditorIntent.DragStart(corner))
        assertEquals(CropHandle.TopRight, (grabbed.gesture as CropGesture).handle)
        val out = Affine.rotate(rotation).map(step)
        val moved = (1..moves).map { corner + out * it.toFloat() }.moves(grabbed)
        assertTrue(moved.all { it.transform.isInside(imageSize) }, "${moved.map { it.box }}")
        return listOf(turned.box) + moved.map { it.box }
    }

    private fun assertNeitherSideShrinksOrLeaps(boxes: List<CropBox>, reach: Float) {
        boxes.zipWithNext().forEachIndexed { i, (a, b) ->
            assertTrue(
                b.width >= a.width - tolerance && b.height >= a.height - tolerance,
                "$i: $a -> $b",
            )
            assertTrue(
                b.width - a.width <= reach + tolerance && b.height - a.height <= reach + tolerance,
                "$i: $a -> $b",
            )
        }
    }

    @Test
    fun aTurnedCornerPulledSteadilyOutwardNeverShrinksEitherSide() {
        val boxes = turnedCornerPull(22.9f, Point(6f, -8f), moves = 80)

        assertNeitherSideShrinksOrLeaps(boxes, reach = 10f)
        assertTrue(boxes.last().width > boxes.first().width + 50f, "${boxes.last()}")
        assertTrue(boxes.last().height > boxes.first().height + 50f, "${boxes.last()}")
    }

    @Test
    fun aSlightlyTurnedCornerPulledOutwardGrowsBothSidesWithoutTradingOneForTheOther() {
        for (step in listOf(Point(8f, -6f), Point(6f, -8f), Point(9f, -2f))) {
            val boxes = turnedCornerPull(1.85f, step, moves = 80)

            assertNeitherSideShrinksOrLeaps(boxes, reach = hypot(step.x, step.y))
            assertTrue(boxes.last().width > boxes.first().width + 50f, "$step ${boxes.last()}")
            assertTrue(boxes.last().height > boxes.first().height + 50f, "$step ${boxes.last()}")
        }
    }

    @Test
    fun aFrameAtTheMinimumSizeCanStillBeMoved() {
        val minimum = 44f * pxPerDp
        val smallest = initial(Tool.Crop).drag(Point(1000f, 800f), Point(-300f, -300f))
        val centre = smallest.box.center

        val grabbed = reduce(smallest, EditorIntent.DragStart(centre))
        val moved = grabbed.apply(EditorIntent.DragMove(Point(200f, 200f)), EditorIntent.DragEnd)

        assertEquals(CropHandle.Body, (grabbed.gesture as CropGesture).handle)
        assertBoxEquals(CropBox(Point(200f, 200f), minimum, minimum), moved.box)
    }

    @Test
    fun aPinchDuringAFrameDragEndsTheDragAndPinchesTheFrameItStartedFrom() {
        val dragging =
            initial(Tool.Crop)
                .apply(
                    EditorIntent.DragStart(Point(0f, 0f)),
                    EditorIntent.DragMove(Point(300f, 300f)),
                )

        val pinched = reduce(dragging, EditorIntent.Pinch(2f, 0f, noPan))
        val movedOn = pinched.apply(EditorIntent.DragMove(Point(400f, 400f)), EditorIntent.PinchEnd)

        assertNull(pinched.gesture)
        assertBoxEquals(CropBox(Point(500f, 400f), 500f, 400f), pinched.box)
        assertBoxEquals(pinched.box, movedOn.box)
    }

    @Test
    fun twistingALongThinFrameNeverShrinksItBelowTheMinimum() {
        val minimum = 44f * pxPerDp
        val thin = ImageTransform(CropBox(Point(500f, 400f), 1000f, minimum))
        val start = initial(Tool.Crop, document(transform = thin))

        val twisted = start.apply(List(6) { EditorIntent.Pinch(1f, 5f, noPan) })

        assertTrue(
            minOf(twisted.box.width, twisted.box.height) >= minimum - tolerance,
            "${twisted.box}",
        )
        assertTrue(twisted.transform.isInside(imageSize))
    }

    @Test
    fun fourQuarterTurnsLeaveTheDocumentAsItWas() {
        val start = initial(Tool.Crop)

        val four = start.apply(List(4) { EditorIntent.CropRotate })

        assertEquals(start.history.present, four.history.present)
        assertFalse(four.isDirty)
        assertEquals(4, four.history.past.size)
        assertEquals(270f, reduce(four, EditorIntent.Undo).transform.rotationDegrees)
    }

    @Test
    fun twistingKeepsTheAngleWithinOneTurn() {
        val twisted = initial(Tool.Crop).pinch(rotationDegrees = 10f).pinch(rotationDegrees = 10f)
        val back = twisted.pinch(rotationDegrees = -25f)

        assertEquals(340f, twisted.transform.rotationDegrees, tolerance)
        assertEquals(5f, back.transform.rotationDegrees, tolerance)
    }

    @Test
    fun aTurnedCornerPulledInWithOutwardWobbleFollowsTheFinger() {
        val turned = initial(Tool.Crop).pinch(zoom = 2f, rotationDegrees = 15f)
        val rotation = turned.transform.rotationDegrees
        val alongX = Affine.rotate(rotation).map(Point(1f, 0f))
        val alongY = Affine.rotate(rotation).map(Point(0f, 1f))
        val corner = turned.box.corners(rotation)[2]
        val atEdge = turned.drag(corner, corner + alongX * 2000f)
        val topRight = atEdge.box.corners(rotation)[1]
        val grabbed = reduce(atEdge, EditorIntent.DragStart(topRight))
        val fingers = (1..4).map { k -> topRight + alongY * (50f * k) + alongX * (2f * k % 3) }

        val moved = fingers.moves(grabbed)

        assertTrue(atEdge.transform.isInside(imageSize))
        assertTrue(moved.all { it.transform.isInside(imageSize) }, "${moved.map { it.box }}")
        moved.forEachIndexed { i, state ->
            assertEquals(atEdge.box.height - 50f * (i + 1), state.box.height, 1f, "move $i")
            assertEquals(atEdge.box.width, state.box.width, 1f, "move $i")
        }
    }

    @Test
    fun aTurnedFrameDraggedPastAnEdgeSlidesAlongItAndStaysInside() {
        val turned = initial(Tool.Crop).pinch(zoom = 2f, rotationDegrees = 15f)
        val centre = turned.box.center
        val grabbed = reduce(turned, EditorIntent.DragStart(centre))

        val moved =
            listOf(
                    centre + Point(-3000f, 0f),
                    centre + Point(-3000f, 40f),
                    centre + Point(-2990f, 80f),
                )
                .moves(grabbed)

        assertTrue(moved.all { it.transform.isInside(imageSize) }, "${moved.map { it.box }}")
        val leftmost = moved.map { state ->
            state.box.corners(state.transform.rotationDegrees).minOf { it.x }
        }
        assertTrue(leftmost.all { abs(it) <= 1f }, "$leftmost")
        assertAllClose(
            listOf(0f, 40f, 80f),
            moved.map { it.box.center.y - centre.y },
            tolerance,
        )
        assertTrue(
            moved.all { it.box.width == turned.box.width && it.box.height == turned.box.height },
        )
    }

    @Test
    fun aLockedCornerDraggedFarOutwardWithWobbleStaysInsideAndKeepsItsAspect() {
        val square =
            initial(Tool.Crop)
                .apply(EditorIntent.CropSetAspect(CropAspect.Square))
                .drag(Point(900f, 800f), Point(600f, 500f))
        val corner = square.box.corners(0f)[2]
        val grabbed = reduce(square, EditorIntent.DragStart(corner))
        val fingers = (1..5).map { k -> corner + Point(100f * k + (k % 2) * 3f, 120f * k) }

        val moved = fingers.moves(grabbed)

        assertTrue(moved.all { it.transform.isInside(imageSize) }, "${moved.map { it.box }}")
        assertTrue(moved.all { abs(it.box.width / it.box.height - 1f) <= 1e-4f })
        val sides = moved.map { it.box.width }
        assertTrue(sides.zipWithNext().all { (a, b) -> b >= a - tolerance }, "$sides")
        assertTrue(sides.last() > square.box.width)
    }

    @Test
    fun theFrameCannotShrinkBelowTheMinimum() {
        val minimum = 44f * pxPerDp
        val free = initial(Tool.Crop).drag(Point(1000f, 800f), Point(-300f, -300f))
        val square =
            initial(Tool.Crop)
                .apply(EditorIntent.CropSetAspect(CropAspect.Square))
                .drag(Point(900f, 800f), Point(-300f, -300f))

        assertEquals(CropBox(Point(minimum / 2f, minimum / 2f), minimum, minimum), free.box)
        assertBoxEquals(
            CropBox(Point(100f + minimum / 2f, minimum / 2f), minimum, minimum),
            square.box,
        )
    }

    @Test
    fun pinchingOutNeverShrinksTheFrameBelowTheMinimum() {
        val minimum = 44f * pxPerDp

        val zoomed = initial(Tool.Crop).apply(List(6) { EditorIntent.Pinch(4f, 0f, noPan) })

        assertTrue(zoomed.box.width.isFinite() && zoomed.box.height.isFinite(), "${zoomed.box}")
        assertTrue(zoomed.box.center.x.isFinite() && zoomed.box.center.y.isFinite())
        assertTrue(minOf(zoomed.box.width, zoomed.box.height) >= minimum - tolerance)
        assertEquals(1000f / 800f, zoomed.box.width / zoomed.box.height, 1e-4f)
        assertTrue(zoomed.transform.isInside(imageSize))
    }

    @Test
    fun draggingACornerOfATurnedFlippedFrameKeepsTheOppositeCorner() {
        val turned = ImageTransform(CropBox(Point(500f, 400f), 400f, 300f), 30f, flipH = true)
        assertTrue(turned.isInside(imageSize))
        val start = initial(Tool.Crop, document(transform = turned))
        val before = turned.crop.corners(30f)
        val target = before[2] + (turned.crop.center - before[2]) * 0.25f

        val grabbed = reduce(start, EditorIntent.DragStart(before[2]))
        val dragged = grabbed.apply(EditorIntent.DragMove(target), EditorIntent.DragEnd)
        val after = dragged.box.corners(30f)

        assertEquals(CropHandle.BottomLeft, (grabbed.gesture as CropGesture).handle)
        assertTrue(dragged.transform.isInside(imageSize))
        assertPointEquals(before[0], after[0], tolerance)
        assertPointEquals(target, after[2], tolerance)
    }

    @Test
    fun draggingAnEdgeKeepsALockedAspect() {
        val square = initial(Tool.Crop).apply(EditorIntent.CropSetAspect(CropAspect.Square))

        val start = reduce(square, EditorIntent.DragStart(Point(900f, 400f)))
        val resized = start.apply(EditorIntent.DragMove(Point(800f, 400f)), EditorIntent.DragEnd)

        assertEquals(CropHandle.Right, (start.gesture as CropGesture).handle)
        assertBoxEquals(CropBox(Point(450f, 400f), 700f, 700f), resized.box)
    }

    @Test
    fun resizingKeepsALockedAspect() {
        val square = initial(Tool.Crop).apply(EditorIntent.CropSetAspect(CropAspect.Square))

        val resized = square.drag(Point(900f, 800f), Point(600f, 700f))

        assertEquals(1f, resized.box.width / resized.box.height, 1e-4f)
        assertTrue(resized.box.width < 800f)
        assertTrue(resized.transform.isInside(imageSize))
    }

    @Test
    fun draggingWhileCroppingNeverDraws() {
        val start = initial(Tool.Crop)

        val dragged = start.drag(Point(500f, 400f), Point(520f, 420f))
        val outside = start.drag(Point(-200f, -200f), Point(-100f, -100f))

        assertEquals(start.document.marks, dragged.document.marks)
        assertEquals(start.history, outside.history)
        assertBoxEquals(start.box, outside.box)
    }

    @Test
    fun draggingWhileCroppingNeverMovesASelectedMark() {
        val start = initial(Tool.Crop).copy(selection = square.id)

        val dragged = start.drag(squareEdge, squareEdge + Point(-50f, 0f))

        assertEquals(start.document.marks, dragged.document.marks)
        assertEquals(square, dragged.mark(square))
    }

    @Test
    fun handlesAreNamedByWhereTheySitOnScreen() {
        val start = initial(Tool.Crop)
        val flipped = start.apply(EditorIntent.CropFlip)
        val imageTopLeft = EditorIntent.DragStart(Point(0f, 0f))

        assertEquals(
            CropHandle.TopLeft,
            (reduce(start, imageTopLeft).gesture as CropGesture).handle,
        )
        assertEquals(
            CropHandle.TopRight,
            (reduce(flipped, imageTopLeft).gesture as CropGesture).handle,
        )
        assertEquals(
            CropHandle.Body,
            (reduce(start, EditorIntent.DragStart(Point(500f, 400f))).gesture as CropGesture)
                .handle,
        )
    }

    @Test
    fun cancellingADragRestoresTheFrame() {
        val start = initial(Tool.Crop)

        val cancelled =
            start.apply(
                EditorIntent.DragStart(Point(0f, 0f)),
                EditorIntent.DragMove(Point(300f, 300f)),
                EditorIntent.DragCancel,
            )

        assertEquals(start.box, cancelled.box)
        assertNull(cancelled.gesture)
    }

    @Test
    fun flippingTwiceRestoresTheTransform() {
        val start = initial(Tool.Crop).pinch(zoom = 2f, rotationDegrees = 10f)

        val flipped = start.apply(EditorIntent.CropFlip)
        val restored = flipped.apply(EditorIntent.CropFlip)

        assertTrue(flipped.transform.flipH)
        assertEquals(start.transform.crop, flipped.transform.crop)
        assertEquals(start.transform, restored.transform)
    }

    @Test
    fun fourQuarterTurnsRestoreTheFrame() {
        val start = initial(Tool.Crop).apply(EditorIntent.CropSetAspect(CropAspect.FourThree))

        val once = start.apply(EditorIntent.CropRotate)
        val four = once.apply(List(3) { EditorIntent.CropRotate })

        assertEquals(90f, once.transform.rotationDegrees)
        assertEquals(start.box.width, once.box.height)
        assertEquals(start.box, four.box)
        assertEquals(0f, four.transform.rotationDegrees % 360f)
    }

    @Test
    fun resetReturnsToTheFullPicture() {
        val state =
            initial(Tool.Crop)
                .apply(EditorIntent.CropSetAspect(CropAspect.Square), EditorIntent.CropRotate)
                .apply(EditorIntent.CropFlip, EditorIntent.CropReset)

        assertEquals(CropSession(full), state.crop)
    }

    @Test
    fun pinchingWhileCroppingNeverMovesASelectedMark() {
        val start = initial(Tool.Crop).copy(selection = square.id)

        val pinched =
            start.apply(EditorIntent.Pinch(2f, 30f, Point(10f, 10f)), EditorIntent.PinchEnd)

        assertEquals(start.document.marks, pinched.document.marks)
        assertTrue(pinched.box.width < start.box.width)
    }

    /** On-screen angle, clockwise in degrees, of the picture's +x axis. */
    private fun screenAngle(transform: ImageTransform): Float {
        val viewport = Viewport(imageSize, transform, Size(390f, 540f))
        val centre = viewport.imageToView.map(transform.crop.center)
        val right = viewport.imageToView.map(transform.crop.center + Point(100f, 0f))
        return Math.toDegrees(atan2(right.y - centre.y, right.x - centre.x).toDouble()).toFloat()
    }

    private fun normalized(degrees: Float): Float = ((degrees % 360f) + 540f) % 360f - 180f
}
