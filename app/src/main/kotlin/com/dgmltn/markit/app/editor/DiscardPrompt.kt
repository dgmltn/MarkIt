package com.dgmltn.markit.app.editor

import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens

/**
 * Asks before an [incoming] photo, or else [leaving] for Close or another photo, discards unsaved
 * edits.
 */
@Composable
fun DiscardPrompt(
    incoming: Boolean,
    leaving: Boolean,
    onAcceptIncoming: () -> Unit,
    onDismissIncoming: () -> Unit,
    onLeave: () -> Unit,
    onKeepEditing: () -> Unit,
) {
    when {
        incoming -> DiscardDialog(onDiscard = onAcceptIncoming, onKeepEditing = onDismissIncoming)
        leaving -> DiscardDialog(onDiscard = onLeave, onKeepEditing = onKeepEditing)
    }
}

@Composable
private fun DiscardDialog(
    onDiscard: () -> Unit,
    onKeepEditing: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onKeepEditing,
        confirmButton = {
            TextButton(onClick = onDiscard) { Text(stringResource(R.string.discard)) }
        },
        dismissButton = {
            TextButton(onClick = onKeepEditing) { Text(stringResource(R.string.keep_editing)) }
        },
        title = { Text(stringResource(R.string.discard_title)) },
        containerColor = Tokens.Panel,
        titleContentColor = Tokens.Text,
    )
}

@Preview
@Composable
private fun Preview_DiscardDialog() {
    MarkItPreview { DiscardDialog(onDiscard = {}, onKeepEditing = {}) }
}
