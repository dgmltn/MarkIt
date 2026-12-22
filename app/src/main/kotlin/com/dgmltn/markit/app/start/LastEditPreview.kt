package com.dgmltn.markit.app.start

import android.graphics.Bitmap
import android.graphics.Matrix
import android.graphics.Paint
import android.graphics.RectF
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.withTranslation
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.editor.CanvasMapping
import com.dgmltn.markit.app.editor.drawPhotoAndMarks
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.data.image.previewBitmap
import com.dgmltn.markit.data.render.BlurredPhoto
import com.dgmltn.markit.data.render.DrawMode
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.data.render.setOn
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Viewport
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.StrokeMark
import kotlin.math.max

/**
 * The edit as it would be exported, filling the space it is given and cropped there where the
 * shapes differ. [photo] may be smaller than the [imageSize] that [document] is laid out on.
 */
@Composable
fun LastEditPreview(
    photo: Bitmap,
    imageSize: Size,
    document: EditorDocument,
    renderer: MarkRenderer,
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.your_last_edit)
    val stickersReady = renderer.stickersReady.collectAsState()
    val bitmapPaint = remember { Paint(Paint.FILTER_BITMAP_FLAG) }
    val imageToView = remember { Matrix() }
    val hasBlur = document.marks.any { it is StrokeMark && it.blur }
    val blurred =
        remember(photo, imageSize, hasBlur) {
            if (hasBlur) BlurredPhoto.ofOrNull(photo, imageSize) else null
        }
    Canvas(
        modifier =
            modifier.clipToBounds().semantics {
                contentDescription = description
                role = Role.Image
            },
    ) {
        stickersReady.value
        val crop = document.transform.crop
        val scale = max(size.width / crop.width, size.height / crop.height)
        val filled = Size(crop.width * scale, crop.height * scale)
        val viewport = Viewport(imageSize, document.transform, filled)
        viewport.imageToView.setOn(imageToView)
        drawIntoCanvas {
            it.nativeCanvas.withTranslation(
                (size.width - filled.width) / 2f,
                (size.height - filled.height) / 2f,
            ) {
                drawPhotoAndMarks(
                    this,
                    CanvasMapping(
                        viewport.imageToView,
                        viewport.imagePxPerViewPx,
                        viewport.contentRect,
                        null,
                    ),
                    imageToView,
                    photo,
                    RectF(0f, 0f, imageSize.width, imageSize.height),
                    document,
                    renderer,
                    bitmapPaint,
                    DrawMode.Screen,
                    blurred,
                )
            }
        }
    }
}

@Preview
@Composable
private fun Preview_LastEditPreview_Cropped() {
    val edit = previewLastEdit().edit
    MarkItPreview {
        LastEditPreview(
            photo = edit.image.previewBitmap,
            imageSize = edit.editor.imageSize,
            document = edit.editor.document,
            renderer = MarkRenderer(StickerBitmapFactory()),
            modifier = Modifier.size(120.dp),
        )
    }
}
