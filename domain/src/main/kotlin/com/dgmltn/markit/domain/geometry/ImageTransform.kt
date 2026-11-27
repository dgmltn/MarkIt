package com.dgmltn.markit.domain.geometry

import kotlinx.serialization.Serializable

/**
 * A crop rectangle in image space. [width] and [height] are output pixels along the box's own
 * (rotated) axes.
 */
@Serializable
data class CropBox(val center: Point, val width: Float, val height: Float) {
    /**
     * The four image-space points that [Viewport] maps to the corners of its content rect, in the
     * order top-left, top-right, bottom-right, bottom-left (with [ImageTransform.flipH] the same
     * points land on the mirrored corners).
     */
    fun corners(rotationDegrees: Float): List<Point> {
        val rotation = Affine.rotate(rotationDegrees)
        val halfW = width / 2f
        val halfH = height / 2f
        return listOf(
                Point(-halfW, -halfH),
                Point(halfW, -halfH),
                Point(halfW, halfH),
                Point(-halfW, halfH),
            )
            .map { rotation.map(it) + center }
    }
}

/** [rotationDegrees] is how far the picture is turned counter-clockwise on screen. */
@Serializable
data class ImageTransform(
    val crop: CropBox,
    val rotationDegrees: Float = 0f,
    val flipH: Boolean = false,
) {
    /** True when all four crop corners lie within the image, give or take half a pixel. */
    fun isInside(imageSize: Size): Boolean =
        crop.corners(rotationDegrees).all {
            it.x >= -TOLERANCE &&
                it.y >= -TOLERANCE &&
                it.x <= imageSize.width + TOLERANCE &&
                it.y <= imageSize.height + TOLERANCE
        }

    companion object {
        private const val TOLERANCE = 0.5f

        fun full(imageSize: Size, quarterTurns: Int = 0): ImageTransform {
            val swapped = quarterTurns % 2 != 0
            return ImageTransform(
                crop =
                    CropBox(
                        center = Point(imageSize.width / 2f, imageSize.height / 2f),
                        width = if (swapped) imageSize.height else imageSize.width,
                        height = if (swapped) imageSize.width else imageSize.height,
                    ),
                rotationDegrees = 90f * quarterTurns,
            )
        }
    }
}
