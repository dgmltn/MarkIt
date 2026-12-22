package com.dgmltn.markit.app.start

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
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

private val ButtonsMaxWidth = 480.dp

/**
 * Asks whether to go on with the last edit, whose [preview] is shown whole at its [aspectRatio], or
 * to pick another photo. [stamp] says how it was exported, where that is known.
 */
@Composable
fun LastEditPrompt(
    aspectRatio: Float,
    stamp: ExportStamp?,
    onKeepEditing: () -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
    preview: @Composable () -> Unit,
) {
    val accent = LocalAccent.current
    Column(
        modifier = modifier.fillMaxSize().padding(24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Text(
            text = stringResource(R.string.pick_up_where_you_left_off),
            color = Tokens.Text,
            style = MarkItTheme.typography.heading,
            textAlign = TextAlign.Center,
        )
        Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
            Box(Modifier.aspectRatio(aspectRatio).clip(RoundedCornerShape(24.dp))) { preview() }
        }
        stamp?.let { ExportLabel(it.kind, it.at, style = MarkItTheme.typography.label) }
        Column(
            modifier = Modifier.widthIn(max = ButtonsMaxWidth),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SheetButton(
                icon = MarkItIcons.Pen,
                label = R.string.keep_editing,
                onClick = onKeepEditing,
                busy = false,
                enabled = true,
                modifier = Modifier.fillMaxWidth(),
                background = accent.accent,
                content = accent.onAccent,
                height = 56.dp,
            )
            SheetButton(
                icon = MarkItIcons.Photo,
                label = R.string.pick_another_photo,
                onClick = onOpenPicker,
                busy = false,
                enabled = true,
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun Preview_LastEditPrompt() {
    MarkItPreview(padding = 0.dp) {
        LastEditPrompt(
            aspectRatio = 0.75f,
            stamp = previewLastEdit().stamp,
            onKeepEditing = {},
            onOpenPicker = {},
        ) {
            Box(Modifier.fillMaxSize().background(Tokens.SuccessText))
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun Preview_LastEditPrompt_WidePhotoNoStamp() {
    MarkItPreview(padding = 0.dp) {
        LastEditPrompt(aspectRatio = 2f, stamp = null, onKeepEditing = {}, onOpenPicker = {}) {
            Box(Modifier.fillMaxSize().background(Tokens.SuccessText))
        }
    }
}
