package com.dgmltn.markit.app.sticker

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dgmltn.markit.app.theme.MarkItPreview

/** One emoji of the sticker picker's grid, read out as [name]. */
@Composable
fun EmojiCell(
    glyph: String,
    name: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier =
            modifier
                .height(50.dp)
                .clip(RoundedCornerShape(12.dp))
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) {
        Text(text = glyph, fontSize = 30.sp, lineHeight = 30.sp)
    }
}

@Preview
@Composable
private fun Preview_EmojiCell() {
    MarkItPreview {
        EmojiCell(
            glyph = "🧑🏽‍🚀",
            name = "astronaut",
            onClick = {},
            modifier = Modifier.width(50.dp),
        )
    }
}
