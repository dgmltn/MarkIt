package com.dgmltn.markit.app.icons

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp

private const val VIEWPORT = 24f
private const val DEFAULT_STROKE = 1.8f
private const val SHARE_STROKE = 2.2f
private const val HEAVY_STROKE = 2.4f
private const val SHEET_STROKE = 2f

private fun icon(name: String, vararg paths: String, filled: String? = null) =
    icon(name, DEFAULT_STROKE, *paths, filled = filled)

private fun icon(
    name: String,
    strokeWidth: Float,
    vararg paths: String,
    filled: String? = null,
) =
    ImageVector.Builder(
            name = name,
            defaultWidth = VIEWPORT.dp,
            defaultHeight = VIEWPORT.dp,
            viewportWidth = VIEWPORT,
            viewportHeight = VIEWPORT,
        )
        .apply {
            if (filled != null) {
                addPath(
                    pathData = PathParser().parsePathString(filled).toNodes(),
                    fill = SolidColor(Color.Black),
                    pathFillType = PathFillType.EvenOdd,
                )
            }
            for (data in paths) {
                addPath(
                    pathData = PathParser().parsePathString(data).toNodes(),
                    stroke = SolidColor(Color.Black),
                    strokeLineWidth = strokeWidth,
                    strokeLineCap = StrokeCap.Round,
                    strokeLineJoin = StrokeJoin.Round,
                )
            }
        }
        .build()

private const val CIRCLE_R9 = "M3 12a9 9 0 1 0 18 0a9 9 0 1 0-18 0"
private const val CIRCLE_R8 = "M4 12a8 8 0 1 0 16 0a8 8 0 1 0-16 0"
private const val SQUARE_AROUND_CIRCLE =
    "M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3z" +
        "M6.5 12a5.5 5.5 0 1 0 11 0a5.5 5.5 0 1 0-11 0"
private const val FILLED_LEFT = "M5 12l7-5v10z"
private const val FILLED_RIGHT = "M19 12l-7-5v10z"
private const val FILLED_LEFT_REVERSED = "M5 7l7 5-7 5z"
private const val FILLED_RIGHT_REVERSED = "M19 7l-7 5 7 5z"
private const val CIRCLE_R7_AT_11 = "M4 11a7 7 0 1 0 14 0a7 7 0 1 0-14 0"
private const val COPY_FRONT =
    "M11 9h9a2 2 0 0 1 2 2v9a2 2 0 0 1-2 2h-9a2 2 0 0 1-2-2v-9a2 2 0 0 1 2-2z"
private const val COPY_BACK = "M5 15H4a2 2 0 0 1-2-2V4a2 2 0 0 1 2-2h9a2 2 0 0 1 2 2v1"
private const val MIRROR_AXIS = "M12 3v18"
private const val MIRROR_LEFT = "M8 7L3 17h5z"
private const val MIRROR_RIGHT = "M16 7l5 10h-5z"

object MarkItIcons {
    val Close = icon("Close", "M18 6L6 18M6 6l12 12")
    val Undo = icon("Undo", "M9 14L4 9l5-5", "M4 9h10.5a5.5 5.5 0 0 1 0 11H11")
    val Redo = icon("Redo", "M15 14l5-5-5-5", "M20 9H9.5a5.5 5.5 0 0 0 0 11H13")
    val Share =
        icon(
            "Share",
            SHARE_STROKE,
            "M4 12v7a2 2 0 0 0 2 2h12a2 2 0 0 0 2-2v-7",
            "M16 6l-4-4-4 4",
            "M12 2v13",
        )
    val Crop = icon("Crop", "M6 2v14a2 2 0 0 0 2 2h14", "M2 6h14a2 2 0 0 1 2 2v14")
    val Pen = icon("Pen", "M12 20h9", "M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z")
    val Photo =
        icon(
            "Photo",
            "M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3z",
            "M7.4 9a1.6 1.6 0 1 0 3.2 0a1.6 1.6 0 1 0-3.2 0",
            "M21 15l-5-5L5 21",
        )
    val Arrow = icon("Arrow", "M5 19L19 5", "M9 5h10v10")
    val Text = icon("Text", "M4 7V5h16v2", "M12 5v14", "M9 19h6")
    val Sticker = icon("Sticker", CIRCLE_R9, "M8 14s1.5 2 4 2 4-2 4-2", "M9 9h.01M15 9h.01")
    val Rotate = icon("Rotate", "M3 12a9 9 0 1 0 3-6.7", "M3 3v6h6")
    val Flip = icon("Flip", MIRROR_AXIS, MIRROR_LEFT, MIRROR_RIGHT)
    val Trash = icon("Trash", "M3 6h18", "M8 6V4h8v2", "M19 6l-1 14H6L5 6")
    val RotateHandle = icon("RotateHandle", HEAVY_STROKE, "M21 12a9 9 0 1 1-3-6.7", "M21 3v6h-6")

    val CoverLine = icon("CoverLine", CIRCLE_R8)
    val CoverInside = icon("CoverInside", CIRCLE_R8, filled = CIRCLE_R8)
    val CoverOutside = icon("CoverOutside", filled = SQUARE_AROUND_CIRCLE)
    val Duplicate = icon("Duplicate", COPY_FRONT, COPY_BACK)
    val BringToFront =
        icon("BringToFront", "M12 2l10 5-10 5L2 7z", "M2 17l10 5 10-5", "M2 12l10 5 10-5")
    val Curve = icon("Curve", "M4 20C4 8 12 4 20 4")
    val StartHeadFilled = icon("StartHeadFilled", "M12 12h7", FILLED_LEFT, filled = FILLED_LEFT)
    val StartHeadOpen = icon("StartHeadOpen", "M5 12h14", "M11 6l-6 6 6 6")
    val StartHeadNone = icon("StartHeadNone", "M5 12h14", "M5 8v8")
    val StartHeadFilledReversed =
        icon(
            "StartHeadFilledReversed",
            "M12 12h7",
            FILLED_LEFT_REVERSED,
            filled = FILLED_LEFT_REVERSED,
        )
    val StartHeadOpenReversed = icon("StartHeadOpenReversed", "M11 12h8", "M5 6l6 6-6 6")
    val EndHeadFilled = icon("EndHeadFilled", "M5 12h7", FILLED_RIGHT, filled = FILLED_RIGHT)
    val EndHeadOpen = icon("EndHeadOpen", "M5 12h14", "M13 6l6 6-6 6")
    val EndHeadNone = icon("EndHeadNone", "M5 12h14", "M19 8v8")
    val EndHeadFilledReversed =
        icon(
            "EndHeadFilledReversed",
            "M5 12h7",
            FILLED_RIGHT_REVERSED,
            filled = FILLED_RIGHT_REVERSED,
        )
    val EndHeadOpenReversed = icon("EndHeadOpenReversed", "M5 12h8", "M19 6l-6 6 6 6")
    val FlipSticker = icon("FlipSticker", MIRROR_AXIS, MIRROR_LEFT, MIRROR_RIGHT)

    val ShieldCheck =
        icon(
            "ShieldCheck",
            SHEET_STROKE,
            "M12 22s8-4 8-10V5l-8-3-8 3v7c0 6 8 10 8 10z",
            "M9 12l2 2 4-4",
        )
    val Download =
        icon(
            "Download",
            2f,
            "M21 15v4a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2v-4",
            "M7 10l5 5 5-5",
            "M12 15V3",
        )
    val Copy = icon("Copy", SHEET_STROKE, COPY_FRONT, COPY_BACK)
    val Search = icon("Search", CIRCLE_R7_AT_11, "M21 21l-4.3-4.3")
    val NoOutline = icon("NoOutline", CIRCLE_R9, "M5.64 5.64l12.72 12.72")
}
