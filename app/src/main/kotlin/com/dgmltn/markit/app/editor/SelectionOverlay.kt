package com.dgmltn.markit.app.editor

import android.graphics.Paint
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.theme.LocalAccent
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.marks.HandleKind
import kotlin.math.atan2
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private val OutlineWidth = 1.5.dp
private val RotateHandleSize = 30.dp
private val RotateIconSize = 18.dp
private val ShadowBlur = 8.dp
private val ShadowDrop = 2.dp
private val ShadowColor = Color.Black.copy(alpha = 0.4f)

/** How each kind of mark draws its chrome, per its design screen. */
enum class SelectionStyle(val handleSize: Dp, val ringWidth: Dp, val outlineRadius: Dp?) {
    Shape(16.dp, 2.dp, 0.dp),
    Text(14.dp, 1.5.dp, 16.dp),
    Sticker(14.dp, 1.5.dp, 12.dp),
    Arrow(24.dp, 2.dp, null),
}

/** A selection handle at a view-pixel [position]. */
@Immutable data class PlacedHandle(val kind: HandleKind, val position: Offset)

/**
 * The selected mark's outline, handles and rotate handle. The outline runs through the four corner
 * handles; the bend handle is filled with the accent.
 */
@Composable
fun SelectionOverlay(
    style: SelectionStyle,
    handles: ImmutableList<PlacedHandle>,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current.accent
    val rotateIcon = rememberVectorPainter(MarkItIcons.RotateHandle)
    val shadow = remember { Paint(Paint.ANTI_ALIAS_FLAG) }
    Canvas(modifier.fillMaxSize()) {
        val at = handles.associate { it.kind to it.position }
        val topLeft = at[HandleKind.TopLeft]
        val topRight = at[HandleKind.TopRight]
        val bottomRight = at[HandleKind.BottomRight]
        style.outlineRadius?.let { radius ->
            if (topLeft != null && topRight != null && bottomRight != null) {
                drawOutline(topLeft, topRight, bottomRight, radius)
            }
        }
        val rotate = at[HandleKind.Rotate]
        if (rotate != null && topLeft != null && topRight != null) {
            drawRotateHandle((topLeft + topRight) / 2f, rotate, rotateIcon, shadow)
        }
        for (handle in handles) {
            when (handle.kind) {
                HandleKind.Rotate -> Unit
                HandleKind.ArrowBend ->
                    drawHandle(
                        handle.position,
                        style.handleSize - 2.dp,
                        style.ringWidth,
                        accent,
                        shadow,
                    )
                else ->
                    drawHandle(
                        handle.position,
                        style.handleSize,
                        style.ringWidth,
                        Color.White,
                        shadow,
                    )
            }
        }
    }
}

/** A rectangle, rotated with the mark, through three of its corners. */
private fun DrawScope.drawOutline(
    topLeft: Offset,
    topRight: Offset,
    bottomRight: Offset,
    radius: Dp,
) {
    val across = topRight - topLeft
    val down = bottomRight - topRight
    val centre = (topLeft + bottomRight) / 2f
    val size = Size(across.getDistance(), down.getDistance())
    val degrees = Math.toDegrees(atan2(across.y, across.x).toDouble()).toFloat()
    rotate(degrees, centre) {
        drawRoundRect(
            color = Color.White,
            topLeft = centre - Offset(size.width / 2f, size.height / 2f),
            size = size,
            cornerRadius = CornerRadius(radius.toPx()),
            style = Stroke(OutlineWidth.toPx()),
        )
    }
}

private fun DrawScope.drawRotateHandle(
    anchor: Offset,
    centre: Offset,
    icon: Painter,
    shadow: Paint,
) {
    drawLine(Color.White, anchor, centre, strokeWidth = OutlineWidth.toPx())
    drawShadowedCircle(centre, RotateHandleSize.toPx() / 2f, Color.White, shadow)
    val iconSize = RotateIconSize.toPx()
    // The icon turns with the mark, as it does inside the design's rotated outline.
    val turn = Math.toDegrees(atan2((centre - anchor).x, -(centre - anchor).y).toDouble()).toFloat()
    rotate(turn, centre) {
        translate(centre.x - iconSize / 2f, centre.y - iconSize / 2f) {
            with(icon) {
                draw(Size(iconSize, iconSize), colorFilter = ColorFilter.tint(Tokens.Background))
            }
        }
    }
}

private fun DrawScope.drawHandle(centre: Offset, size: Dp, ring: Dp, fill: Color, shadow: Paint) {
    val radius = size.toPx() / 2f
    drawShadowedCircle(centre, radius + ring.toPx(), Tokens.Background, shadow)
    drawCircle(fill, radius, centre)
}

/** A circle with the design's soft drop shadow beneath it. */
private fun DrawScope.drawShadowedCircle(
    centre: Offset,
    radius: Float,
    color: Color,
    paint: Paint,
) {
    paint.color = color.toArgb()
    paint.setShadowLayer(ShadowBlur.toPx() / 2f, 0f, ShadowDrop.toPx(), ShadowColor.toArgb())
    drawIntoCanvas { it.nativeCanvas.drawCircle(centre.x, centre.y, radius, paint) }
}

@Preview(widthDp = 320, heightDp = 320)
@Composable
private fun Preview_SelectionOverlay_Shape() {
    MarkItPreview(padding = 0.dp) {
        SelectionOverlay(
            style = SelectionStyle.Shape,
            handles =
                persistentListOf(
                    PlacedHandle(HandleKind.TopLeft, Offset(150f, 250f)),
                    PlacedHandle(HandleKind.Top, Offset(400f, 250f)),
                    PlacedHandle(HandleKind.TopRight, Offset(650f, 250f)),
                    PlacedHandle(HandleKind.Right, Offset(650f, 450f)),
                    PlacedHandle(HandleKind.BottomRight, Offset(650f, 650f)),
                    PlacedHandle(HandleKind.Bottom, Offset(400f, 650f)),
                    PlacedHandle(HandleKind.BottomLeft, Offset(150f, 650f)),
                    PlacedHandle(HandleKind.Left, Offset(150f, 450f)),
                    PlacedHandle(HandleKind.Rotate, Offset(400f, 90f)),
                ),
        )
    }
}

@Preview(widthDp = 320, heightDp = 320)
@Composable
private fun Preview_SelectionOverlay_ArrowWithBend() {
    MarkItPreview(padding = 0.dp) {
        SelectionOverlay(
            style = SelectionStyle.Arrow,
            handles =
                persistentListOf(
                    PlacedHandle(HandleKind.ArrowStart, Offset(150f, 150f)),
                    PlacedHandle(HandleKind.ArrowEnd, Offset(650f, 650f)),
                    PlacedHandle(HandleKind.ArrowBend, Offset(300f, 500f)),
                ),
        )
    }
}
