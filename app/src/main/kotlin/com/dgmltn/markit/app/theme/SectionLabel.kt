package com.dgmltn.markit.app.theme

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.tooling.preview.Preview

/** The small capitalised label above a section. Pass the text in sentence case. */
@Composable
fun SectionLabel(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Tokens.Muted,
) {
    Text(
        text = text.uppercase(),
        modifier = modifier,
        color = color,
        style = MarkItTheme.typography.overline,
    )
}

@Preview
@Composable
private fun Preview_SectionLabel() {
    MarkItPreview { SectionLabel("Recently used") }
}
