package com.dgmltn.markit.app.share

import androidx.annotation.StringRes
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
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
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.LocalAccent
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens

/** The share sheet's error [message], with a button for the [action] that may help. */
@Composable
internal fun ErrorLine(
    @StringRes message: Int,
    onAction: () -> Unit,
    @StringRes action: Int = R.string.retry,
) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(top = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = stringResource(message),
            modifier = Modifier.weight(1f),
            color = Tokens.ErrorText,
            fontSize = 14.sp,
        )
        Box(
            modifier =
                Modifier.height(44.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onAction)
                    .padding(horizontal = 14.dp),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = stringResource(action),
                color = LocalAccent.current.accent,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
            )
        }
    }
}

@Preview
@Composable
private fun Preview_ErrorLine_Retry() {
    MarkItPreview { ErrorLine(R.string.export_failed, onAction = {}) }
}

@Preview
@Composable
private fun Preview_ErrorLine_PickAnother() {
    MarkItPreview {
        ErrorLine(R.string.source_unreadable, onAction = {}, action = R.string.pick_another_photo)
    }
}
