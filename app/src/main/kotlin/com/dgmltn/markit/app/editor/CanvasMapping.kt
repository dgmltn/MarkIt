package com.dgmltn.markit.app.editor

import com.dgmltn.markit.domain.editor.CropGesture
import com.dgmltn.markit.domain.editor.CropSession
import com.dgmltn.markit.domain.editor.EditorState
import com.dgmltn.markit.domain.geometry.Affine
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Rect
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Viewport

/**
 * How the canvas maps image pixels to view pixels. [clip] is the picture's rect, outside which
 * nothing is drawn, or null to show the whole picture around a crop [frame].
 */
class CanvasMapping(
    val imageToView: Affine,
    val imagePxPerViewPx: Float,
    val clip: Rect?,
    val frame: Rect?,
) {
    val viewToImage: Affine = imageToView.inverse()
}

/**
 * The cropped picture fitted in [viewSize], or while cropping, the crop frame fitted inside
 * [cropMargin] with the whole picture around it. During a drag of the frame the fit stays where the
 * drag began, so the frame follows the finger; it refits when the drag ends. Null until there is
 * room to fit anything into.
 */
fun canvasMapping(editor: EditorState, viewSize: Size, cropMargin: Float): CanvasMapping? {
    val session = editor.crop
    return when {
        !viewSize.hasArea -> null
        session == null -> {
            val viewport = Viewport(editor.imageSize, editor.document.transform, viewSize)
            CanvasMapping(
                viewport.imageToView,
                viewport.imagePxPerViewPx,
                viewport.contentRect,
                null,
            )
        }
        else -> croppingMapping(editor, session, viewSize, cropMargin)
    }
}

private fun croppingMapping(
    editor: EditorState,
    session: CropSession,
    viewSize: Size,
    cropMargin: Float,
): CanvasMapping? {
    val inner = Size(viewSize.width - 2 * cropMargin, viewSize.height - 2 * cropMargin)
    if (!inner.hasArea) return null
    val fitted = (editor.gesture as? CropGesture)?.original ?: session.transform.crop
    val viewport = Viewport(editor.imageSize, session.transform.copy(crop = fitted), inner)
    val imageToView = Affine.translate(cropMargin, cropMargin) * viewport.imageToView
    val corners =
        session.transform.crop.corners(session.transform.rotationDegrees).map(imageToView::map)
    return CanvasMapping(imageToView, viewport.imagePxPerViewPx, null, corners.bounds())
}

private val Size.hasArea: Boolean
    get() = width > 0f && height > 0f

private fun List<Point>.bounds(): Rect =
    Rect(minOf { it.x }, minOf { it.y }, maxOf { it.x }, maxOf { it.y })
