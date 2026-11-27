package com.dgmltn.markit.data.render

import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.os.Build
import android.text.TextPaint
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.TextStyleKind
import com.dgmltn.markit.domain.model.isLight
import com.dgmltn.markit.domain.ports.TextMeasurer

private const val HEAVY_WEIGHT = 800
private const val LETTER_SPACING_EM = -0.5f / 30f
private const val BOX_PADDING_X_EM = 18f / 30f
private const val BOX_PADDING_Y_EM = 8f / 30f
private const val BOX_RADIUS_EM = 12f / 30f
private const val OUTLINE_STROKE_EM = 0.16f
private const val SHADOW_RADIUS_EM = 0.15f
private const val SHADOW_OFFSET_EM = 0.05f
private const val SHADOW_COLOR = 0x80000000.toInt()
private const val CARET_GAP_EM = 0.04f

internal val heavyTypeface: Typeface by lazy {
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
        Typeface.create(Typeface.DEFAULT, HEAVY_WEIGHT, false)
    } else {
        Typeface.DEFAULT_BOLD
    }
}

internal fun heavyTextPaint(fontSize: Float): TextPaint =
    TextPaint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG or Paint.LINEAR_TEXT_FLAG).apply {
        typeface = heavyTypeface
        textSize = fontSize
        letterSpacing = LETTER_SPACING_EM
        textAlign = Paint.Align.CENTER
    }

/** Black or white, whichever reads better on [background]. */
internal fun contrastingColor(background: ArgbColor): Int =
    if (background.isLight) Color.BLACK else Color.WHITE

/**
 * Where a text mark's lines sit, centred on the local origin. [size] includes the box padding or
 * outline stroke, so measuring and drawing agree.
 */
internal class TextLayout(
    val lines: List<String>,
    val lineHeight: Float,
    val ascent: Float,
    val textHeight: Float,
    val size: Size,
    val paint: TextPaint,
) {
    fun baseline(line: Int): Float = -textHeight / 2f + line * lineHeight - ascent
}

internal fun layoutText(text: String, style: TextStyleKind, fontSize: Float): TextLayout {
    val paint = heavyTextPaint(fontSize)
    val metrics = paint.fontMetrics
    val lines = text.split('\n')
    val lineHeight = metrics.descent - metrics.ascent
    val textWidth = lines.maxOf { paint.measureText(it) }
    val textHeight = lineHeight * lines.size
    val size =
        when (style) {
            TextStyleKind.Plain -> Size(textWidth, textHeight)
            TextStyleKind.Box ->
                Size(
                    textWidth + 2 * BOX_PADDING_X_EM * fontSize,
                    textHeight + 2 * BOX_PADDING_Y_EM * fontSize,
                )
            TextStyleKind.Outline -> {
                val stroke = OUTLINE_STROKE_EM * fontSize
                Size(textWidth + stroke, textHeight + stroke)
            }
        }
    return TextLayout(lines, lineHeight, metrics.ascent, textHeight, size, paint)
}

/** The top and bottom of a caret after the last character, in the mark's local space. */
internal fun textCaret(mark: TextMark): Pair<Point, Point> {
    val layout = layoutText(mark.text, mark.style, mark.fontSize)
    val last = layout.lines.lastIndex
    val lineWidth = layout.paint.measureText(layout.lines[last])
    val x = lineWidth / 2f + CARET_GAP_EM * mark.fontSize
    val baseline = layout.baseline(last)
    val metrics = layout.paint.fontMetrics
    return Point(x, baseline + metrics.ascent) to Point(x, baseline + metrics.descent)
}

/** The colour a text mark's letters are drawn in. */
internal fun textInk(mark: TextMark): Int =
    when (mark.style) {
        TextStyleKind.Plain,
        TextStyleKind.Outline -> mark.color.argb
        TextStyleKind.Box -> contrastingColor(mark.color)
    }

class AndroidTextMeasurer : TextMeasurer {
    override fun measure(text: String, style: TextStyleKind, fontSize: Float): Size =
        layoutText(text, style, fontSize).size
}

/**
 * The paints for a text mark's box and outline, reused from mark to mark: a canvas copies them when
 * it records a draw. The screen and an export draw on different threads, so each has its own.
 */
private class TextScratch {
    val box = Paint(Paint.ANTI_ALIAS_FLAG)
    val outline = TextPaint()
}

private val textScratch = ThreadLocal.withInitial { TextScratch() }

/** Draws a text mark in its local space: the canvas already maps local to the target. */
internal object TextMarkPainter {
    fun draw(canvas: Canvas, mark: TextMark) {
        if (mark.text.isEmpty()) return
        val layout = layoutText(mark.text, mark.style, mark.fontSize)
        val fill = layout.paint
        when (mark.style) {
            TextStyleKind.Plain -> {
                fill.color = mark.color.argb
                fill.setShadowLayer(
                    SHADOW_RADIUS_EM * mark.fontSize,
                    0f,
                    SHADOW_OFFSET_EM * mark.fontSize,
                    SHADOW_COLOR,
                )
            }
            TextStyleKind.Box -> {
                drawBox(canvas, layout, mark)
                fill.color = contrastingColor(mark.color)
            }
            TextStyleKind.Outline -> {
                val stroke =
                    textScratch.get().outline.apply {
                        set(fill)
                        style = Paint.Style.STROKE
                        strokeJoin = Paint.Join.ROUND
                        strokeWidth = OUTLINE_STROKE_EM * mark.fontSize
                        color = contrastingColor(mark.color)
                    }
                drawLines(canvas, layout, stroke)
                fill.color = mark.color.argb
            }
        }
        drawLines(canvas, layout, fill)
    }

    private fun drawBox(canvas: Canvas, layout: TextLayout, mark: TextMark) {
        val halfW = layout.size.width / 2f
        val halfH = layout.size.height / 2f
        val radius = BOX_RADIUS_EM * mark.fontSize
        val paint = textScratch.get().box.apply { color = mark.color.argb }
        canvas.drawRoundRect(-halfW, -halfH, halfW, halfH, radius, radius, paint)
    }

    private fun drawLines(canvas: Canvas, layout: TextLayout, paint: Paint) {
        layout.lines.forEachIndexed { index, line ->
            canvas.drawText(line, 0f, layout.baseline(index), paint)
        }
    }
}
