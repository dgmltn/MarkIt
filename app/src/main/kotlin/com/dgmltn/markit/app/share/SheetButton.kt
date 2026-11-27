package com.dgmltn.markit.app.share

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens

/** A pill button that shows a spinner in place of its icon while [busy]. */
@Suppress("LongParameterList")
@Composable
fun SheetButton(
    icon: ImageVector,
    @StringRes label: Int,
    onClick: () -> Unit,
    busy: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    background: Color = Tokens.NeutralContainer,
    content: Color = Tokens.Text,
    height: Dp = 52.dp,
    fontSize: TextUnit = 15.sp,
    fontWeight: FontWeight = FontWeight.SemiBold,
) {
    val text = stringResource(label)
    val preparing = stringResource(R.string.preparing)
    Row(
        modifier =
            modifier
                .height(height)
                .clip(CircleShape)
                .background(background)
                .clickable(enabled = enabled && !busy, role = Role.Button, onClick = onClick)
                .semantics(mergeDescendants = true) {
                    if (busy) contentDescription = "$text, $preparing"
                },
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (busy) {
            CircularProgressIndicator(
                modifier = Modifier.size(20.dp),
                color = content,
                strokeWidth = 2.dp,
            )
        } else {
            Icon(
                imageVector = icon,
                contentDescription = null,
                modifier = Modifier.size(if (height > 52.dp) 22.dp else 20.dp),
                tint = content,
            )
        }
        Text(text = text, color = content, fontSize = fontSize, fontWeight = fontWeight)
    }
}

@Preview
@Composable
private fun Preview_SheetButton_Ready() {
    MarkItPreview {
        SheetButton(
            icon = MarkItIcons.Download,
            label = R.string.save_to_photos,
            onClick = {},
            busy = false,
            enabled = true,
            modifier = Modifier.width(170.dp),
        )
    }
}

@Preview
@Composable
private fun Preview_SheetButton_Busy() {
    MarkItPreview {
        SheetButton(
            icon = MarkItIcons.Copy,
            label = R.string.copy,
            onClick = {},
            busy = true,
            enabled = true,
            modifier = Modifier.width(170.dp),
        )
    }
}
