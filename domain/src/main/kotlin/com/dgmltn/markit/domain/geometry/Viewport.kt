package com.dgmltn.markit.domain.geometry

import kotlin.math.min

/**
 * Maps image pixels to view pixels for the cropped, rotated, flipped picture fitted in the view.
 * The flip mirrors the rotated picture on screen, so [CropBox.corners] holds with or without it.
 */
class Viewport(val imageSize: Size, val transform: ImageTransform, val viewSize: Size) {
    val outputSize = Size(transform.crop.width, transform.crop.height)

    private val fitScale: Float =
        min(viewSize.width / outputSize.width, viewSize.height / outputSize.height)

    val contentRect: Rect = run {
        val halfW = outputSize.width * fitScale / 2f
        val halfH = outputSize.height * fitScale / 2f
        val cx = viewSize.width / 2f
        val cy = viewSize.height / 2f
        Rect(cx - halfW, cy - halfH, cx + halfW, cy + halfH)
    }

    val imageToView: Affine =
        Affine.translate(viewSize.width / 2f, viewSize.height / 2f) *
            Affine.scale(fitScale, fitScale) *
            Affine.scale(if (transform.flipH) -1f else 1f, 1f) *
            Affine.rotate(-transform.rotationDegrees) *
            Affine.translate(-transform.crop.center.x, -transform.crop.center.y)

    val viewToImage: Affine = imageToView.inverse()

    val imagePxPerViewPx: Float = 1f / fitScale
}
