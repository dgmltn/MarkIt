package com.dgmltn.markit.app.theme

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

private val Emphasis = FontWeight.Bold

private fun style(
    size: Int,
    lineHeight: Int,
    weight: FontWeight = FontWeight.Normal,
    letterSpacing: TextUnit = TextUnit.Unspecified,
): TextStyle =
    TextStyle(
        fontSize = size.sp,
        lineHeight = lineHeight.sp,
        fontWeight = weight,
        letterSpacing = letterSpacing,
    )

/**
 * Every text style in the app: four sizes of the system font, in Regular and [Emphasis] only. A
 * `Strong` style is its namesake in the emphasis weight.
 */
object MarkItTypography {
    val heading = style(20, 28, Emphasis)
    val body = style(16, 24)
    val bodyStrong = style(16, 24, Emphasis)
    val label = style(14, 24)
    val labelStrong = style(14, 24, Emphasis)
    val caption = style(12, 20)
    val captionStrong = style(12, 20, Emphasis)

    /** Tracked for capitals; rendered through [SectionLabel]. */
    val overline = style(12, 20, Emphasis, letterSpacing = 0.06.em)
}

@Preview
@Composable
private fun Preview_TypeRamp() {
    MarkItPreview {
        val t = MarkItTheme.typography
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            listOf(
                    "heading" to t.heading,
                    "body" to t.body,
                    "bodyStrong" to t.bodyStrong,
                    "label" to t.label,
                    "labelStrong" to t.labelStrong,
                    "caption" to t.caption,
                    "captionStrong" to t.captionStrong,
                    "overline" to t.overline,
                )
                .forEach { (name, style) ->
                    Text(text = "$name · ${style.fontSize.value.toInt()}", style = style)
                }
        }
    }
}
