package com.dgmltn.markit.app.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens

private val ChipBackground = Tokens.Background.copy(alpha = 0.84f)

/** A one-line tip shown at the bottom of the canvas. */
@Composable
fun HintChip(
    text: String,
    modifier: Modifier = Modifier,
) {
    Text(
        text = text,
        modifier =
            modifier
                .background(ChipBackground, RoundedCornerShape(16.dp))
                .padding(horizontal = 14.dp, vertical = 8.dp),
        color = Tokens.Text,
        fontSize = 12.sp,
        fontWeight = FontWeight.SemiBold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
}

@Preview
@Composable
private fun Preview_HintChip_Shape() {
    MarkItPreview { HintChip("Drag handles to resize · twist to rotate") }
}

@Preview
@Composable
private fun Preview_HintChip_Arrow() {
    MarkItPreview { HintChip("Drag ends to move · drag the middle to bend") }
}
