package com.dgmltn.markit.app

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dgmltn.markit.app.theme.LocalAccent
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens

/** Shown when the photo, or the photo behind a restored edit, cannot be opened. */
@Composable
fun UnreadablePhoto(
    onPickAgain: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    Column(
        modifier = modifier.fillMaxSize().background(Tokens.Background).padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(20.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.photo_unreadable),
            color = Tokens.Text,
            fontSize = 17.sp,
            fontWeight = FontWeight.SemiBold,
        )
        Box(
            modifier =
                Modifier.height(44.dp)
                    .clip(CircleShape)
                    .background(accent.accent)
                    .clickable(role = Role.Button, onClick = onPickAgain)
                    .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(R.string.pick_again),
                color = accent.onAccent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun Preview_UnreadablePhoto() {
    MarkItPreview(padding = 0.dp) { UnreadablePhoto(onPickAgain = {}) }
}
