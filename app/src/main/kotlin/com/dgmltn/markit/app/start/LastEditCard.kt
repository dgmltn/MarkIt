package com.dgmltn.markit.app.start

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.share.SheetButton
import com.dgmltn.markit.app.theme.LocalAccent
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.ports.ExportStamp

/** The last edit beside its [preview], exported as [stamp] says where that is known. */
@Composable
fun LastEditCard(
    stamp: ExportStamp?,
    onKeepEditing: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    val accent = LocalAccent.current
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Tokens.Panel, RoundedCornerShape(24.dp))
                .padding(12.dp),
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(width = 108.dp, height = 150.dp).clip(RoundedCornerShape(14.dp))) {
            preview()
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            stamp?.let { ExportLabel(it.kind, it.at) }
            Text(
                text = stringResource(R.string.still_editable),
                color = Tokens.Muted,
                style = MarkItTheme.typography.label,
            )
            SheetButton(
                icon = MarkItIcons.Pen,
                label = R.string.keep_editing,
                onClick = onKeepEditing,
                busy = false,
                enabled = true,
                modifier = Modifier.padding(top = 8.dp).widthIn(max = 320.dp).fillMaxWidth(),
                background = accent.accent,
                content = accent.onAccent,
                height = 48.dp,
            )
        }
    }
}

@Preview(widthDp = 390)
@Composable
private fun Preview_LastEditCard() {
    MarkItPreview {
        LastEditCard(stamp = previewLastEdit().stamp, onKeepEditing = {}) {
            Box(Modifier.fillMaxSize().background(Tokens.SuccessText))
        }
    }
}

@Preview(widthDp = 390)
@Composable
private fun Preview_LastEditCard_NoStamp() {
    MarkItPreview {
        LastEditCard(stamp = null, onKeepEditing = {}) {
            Box(Modifier.fillMaxSize().background(Tokens.SuccessText))
        }
    }
}
