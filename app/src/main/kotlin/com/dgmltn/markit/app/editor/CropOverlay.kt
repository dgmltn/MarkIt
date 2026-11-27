package com.dgmltn.markit.app.editor

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens

private val BorderWidth = 1.5.dp
private val GridWidth = 1.dp
private val CornerArm = 28.dp
private val HandleThickness = 5.dp
private val HandleOutset = 4.dp
private val EdgeHandleLength = 36.dp
private val HandleRadius = 3.dp
private val Border = Color.White.copy(alpha = 0.9f)
private val Grid = Color.White.copy(alpha = 0.35f)
private val Dim = Tokens.Background.copy(alpha = 0.66f)
private const val THIRDS = 3

/** The crop frame at [frame] (view px): dimmed surroundings, thirds, corner and edge handles. */
@Composable
fun CropOverlay(
    frame: Rect,
    modifier: Modifier = Modifier,
) {
    Canvas(modifier.fillMaxSize()) {
        val outside =
            Path().apply {
                fillType = PathFillType.EvenOdd
                addRect(Rect(Offset.Zero, size))
                addRect(frame)
            }
        drawPath(outside, Dim)
        for (i in 1 until THIRDS) {
            val x = frame.left + frame.width * i / THIRDS
            val y = frame.top + frame.height * i / THIRDS
            drawLine(Grid, Offset(x, frame.top), Offset(x, frame.bottom), GridWidth.toPx())
            drawLine(Grid, Offset(frame.left, y), Offset(frame.right, y), GridWidth.toPx())
        }
        drawRect(Border, frame.topLeft, frame.size, style = Stroke(BorderWidth.toPx()))
        drawHandles(frame)
    }
}

/** L-shaped corners and short edge bars, each sitting [HandleOutset] outside the frame. */
private fun DrawScope.drawHandles(frame: Rect) {
    val out = HandleOutset.toPx()
    val thick = HandleThickness.toPx()
    val arm = CornerArm.toPx()
    val edge = EdgeHandleLength.toPx()
    val outer = frame.inflate(out)
    fun bar(left: Float, top: Float, width: Float, height: Float) {
        drawRoundRect(
            Color.White,
            Offset(left, top),
            Size(width, height),
            CornerRadius(HandleRadius.toPx()),
        )
    }
    for (x in listOf(outer.left, outer.right - arm)) {
        bar(x, outer.top, arm, thick)
        bar(x, outer.bottom - thick, arm, thick)
    }
    for (y in listOf(outer.top, outer.bottom - arm)) {
        bar(outer.left, y, thick, arm)
        bar(outer.right - thick, y, thick, arm)
    }
    val centre = frame.center
    bar(centre.x - edge / 2f, outer.top, edge, thick)
    bar(centre.x - edge / 2f, outer.bottom - thick, edge, thick)
    bar(outer.left, centre.y - edge / 2f, thick, edge)
    bar(outer.right - thick, centre.y - edge / 2f, thick, edge)
}

@Preview(widthDp = 390, heightDp = 540)
@Composable
private fun Preview_CropOverlay() {
    MarkItPreview(padding = 0.dp) { CropOverlay(frame = Rect(160f, 650f, 940f, 1250f)) }
}
