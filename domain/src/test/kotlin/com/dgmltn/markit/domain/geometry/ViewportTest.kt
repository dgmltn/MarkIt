package com.dgmltn.markit.domain.geometry

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class ViewportTest {
    private val image = Size(1000f, 800f)
    private val view = Size(390f, 540f)
    private val partial = CropBox(Point(400f, 250f), 600f, 400f)

    private fun viewports(): List<Pair<String, Viewport>> =
        listOf(0f, 90f, 180f, 270f, 30f).flatMap { rotation ->
            listOf(false, true).flatMap { flipH ->
                listOf(ImageTransform.full(image).crop, partial).map { crop ->
                    "rotation=$rotation flip=$flipH" to
                        Viewport(image, ImageTransform(crop, rotation, flipH), view)
                }
            }
        }

    private fun Viewport.corners(): List<Point> = transform.crop.corners(transform.rotationDegrees)

    @Test
    fun roundTripsThroughTheView() {
        for ((name, viewport) in viewports()) {
            for (p in viewport.corners() + viewport.transform.crop.center) {
                val back = viewport.viewToImage.map(viewport.imageToView.map(p))
                assertPointEquals(p, back, message = name)
            }
        }
    }

    @Test
    fun cropCornersLandOnTheContentRectCorners() {
        for ((name, viewport) in viewports()) {
            val rect = viewport.contentRect
            val expected =
                listOf(
                    Point(rect.left, rect.top),
                    Point(rect.right, rect.top),
                    Point(rect.right, rect.bottom),
                    Point(rect.left, rect.bottom),
                )
            val mapped = viewport.corners().map { viewport.imageToView.map(it) }
            for (e in expected) {
                assertTrue(mapped.any { it.distanceTo(e) < 1e-2f }, "$name: $e not in $mapped")
            }
        }
    }

    @Test
    fun cornersMapToContentCornersInDocumentedOrder() {
        val viewport = Viewport(image, ImageTransform(partial, 30f), view)
        val rect = viewport.contentRect
        val mapped = partial.corners(30f).map { viewport.imageToView.map(it) }

        assertPointEquals(Point(rect.left, rect.top), mapped[0])
        assertPointEquals(Point(rect.right, rect.top), mapped[1])
        assertPointEquals(Point(rect.right, rect.bottom), mapped[2])
        assertPointEquals(Point(rect.left, rect.bottom), mapped[3])
    }

    @Test
    fun outputSizeFollowsTheCropAndSwapsOnQuarterTurns() {
        assertEquals(
            Size(800f, 1000f),
            Viewport(image, ImageTransform.full(image, quarterTurns = 1), view).outputSize,
        )
        for (rotation in listOf(0f, 90f, 30f)) {
            val viewport = Viewport(image, ImageTransform(partial, rotation), view)
            assertEquals(Size(600f, 400f), viewport.outputSize)
        }
    }

    @Test
    fun isInsideAcceptsFullAndRejectsTurnedFullBox() {
        assertTrue(ImageTransform.full(image).isInside(image))
        val turned = ImageTransform(ImageTransform.full(image).crop, rotationDegrees = 30f)

        assertFalse(turned.isInside(image))
    }

    @Test
    fun fitsAnUncroppedImageIntoTheView() {
        val viewport = Viewport(image, ImageTransform.full(image), view)

        assertEquals(Rect(0f, 114f, 390f, 426f), viewport.contentRect)
        assertEquals(1f / 0.39f, viewport.imagePxPerViewPx, 1e-3f)
    }

    @Test
    fun quarterTurnMapsImageTopRightToContentTopLeft() {
        val viewport = Viewport(image, ImageTransform.full(image, quarterTurns = 1), view)
        val rect = viewport.contentRect

        assertPointEquals(
            Point(rect.left, rect.top),
            viewport.imageToView.map(Point(image.width, 0f)),
        )
    }

    @Test
    fun flipAloneMapsTopLeftToTopRight() {
        val transform = ImageTransform.full(image).copy(flipH = true)
        val viewport = Viewport(image, transform, view)
        val rect = viewport.contentRect

        assertPointEquals(Point(rect.right, rect.top), viewport.imageToView.map(Point(0f, 0f)))
    }

    @Test
    fun aFlippedFrameMapsItsCornersToTheMirroredContentCorners() {
        val viewport = Viewport(image, ImageTransform(partial, 30f, flipH = true), view)
        val rect = viewport.contentRect
        val mapped = partial.corners(30f).map { viewport.imageToView.map(it) }

        assertPointEquals(Point(rect.right, rect.top), mapped[0])
        assertPointEquals(Point(rect.left, rect.top), mapped[1])
        assertPointEquals(Point(rect.left, rect.bottom), mapped[2])
        assertPointEquals(Point(rect.right, rect.bottom), mapped[3])
    }
}
