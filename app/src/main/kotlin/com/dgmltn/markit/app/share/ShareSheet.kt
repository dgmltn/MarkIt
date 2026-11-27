package com.dgmltn.markit.app.share

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.theme.LocalAccent
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.SheetGrabber
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.ActionStatus
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.ShareState
import kotlinx.coroutines.launch

/** The share sheet over a scrim. Close slides it away before it leaves the editor's state. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShareSheet(
    share: ShareState,
    onIntent: (EditorIntent) -> Unit,
    onPickAnother: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val scope = rememberCoroutineScope()
    ModalBottomSheet(
        onDismissRequest = { onIntent(EditorIntent.DismissSheet) },
        modifier = modifier,
        sheetState = sheetState,
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = Tokens.Panel,
        contentColor = Tokens.Text,
        tonalElevation = 0.dp,
        scrimColor = Tokens.Scrim,
        dragHandle = { SheetGrabber() },
    ) {
        ShareSheetContent(
            share = share,
            onShare = { onIntent(EditorIntent.ShareNow) },
            onSave = { onIntent(EditorIntent.SaveToPhotos) },
            onCopy = { onIntent(EditorIntent.CopyImage) },
            onRetryExport = { onIntent(EditorIntent.RetryExport) },
            onPickAnother = onPickAnother,
            onClose = {
                scope
                    .launch { sheetState.hide() }
                    .invokeOnCompletion { onIntent(EditorIntent.DismissSheet) }
            },
        )
    }
}

/**
 * The title, the metadata chip, Share, Save to Photos and Copy, and the caption. Every button waits
 * for the export. A failed export, save or copy shows an error line whose Retry repeats it, except
 * an export whose original photo can no longer be read, which offers another photo instead.
 */
@Composable
fun ShareSheetContent(
    share: ShareState,
    modifier: Modifier = Modifier,
    onShare: () -> Unit = {},
    onSave: () -> Unit = {},
    onCopy: () -> Unit = {},
    onRetryExport: () -> Unit = {},
    onPickAnother: () -> Unit = {},
    onClose: () -> Unit = {},
) {
    val exporting = share.export == ActionStatus.Working
    val exported = share.export == ActionStatus.Done
    Column(modifier = modifier.fillMaxWidth().padding(horizontal = 20.dp)) {
        TitleRow(failed = share.export == ActionStatus.Failed, onClose = onClose)
        MetadataChip(modifier = Modifier.padding(top = 6.dp))
        val accent = LocalAccent.current
        SheetButton(
            icon = MarkItIcons.Share,
            label = R.string.share,
            onClick = onShare,
            busy = exporting,
            enabled = exported,
            background = accent.accent,
            content = accent.onAccent,
            height = 56.dp,
            fontSize = 17.sp,
            fontWeight = FontWeight.Bold,
            modifier = Modifier.padding(top = 14.dp).fillMaxWidth(),
        )
        Row(
            modifier = Modifier.padding(top = 12.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val saved = share.save == ActionStatus.Done
            SheetButton(
                icon = if (saved) MarkItIcons.Check else MarkItIcons.Download,
                label = if (saved) R.string.saved else R.string.save_to_photos,
                onClick = onSave,
                busy = exporting || share.save == ActionStatus.Working,
                enabled = exported,
                modifier = Modifier.weight(1f),
            )
            val copied = share.copy == ActionStatus.Done
            SheetButton(
                icon = if (copied) MarkItIcons.Check else MarkItIcons.Copy,
                label = if (copied) R.string.copied else R.string.copy,
                onClick = onCopy,
                busy = exporting || share.copy == ActionStatus.Working,
                enabled = exported,
                modifier = Modifier.weight(1f),
            )
        }
        when {
            share.export == ActionStatus.Failed && share.sourceUnreadable ->
                ErrorLine(R.string.source_unreadable, onPickAnother, R.string.pick_another_photo)
            share.export == ActionStatus.Failed -> ErrorLine(R.string.export_failed, onRetryExport)
            share.save == ActionStatus.Failed -> ErrorLine(R.string.save_failed, onSave)
            share.copy == ActionStatus.Failed -> ErrorLine(R.string.copy_failed, onCopy)
        }
        Text(
            text = stringResource(R.string.original_untouched),
            modifier = Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 16.dp),
            color = Tokens.Muted,
            fontSize = 12.sp,
            textAlign = TextAlign.Center,
        )
    }
}

/** Titled plainly Share while the export has [failed], since nothing is ready then. */
@Composable
private fun TitleRow(
    failed: Boolean,
    onClose: () -> Unit,
) {
    Row(modifier = Modifier.height(44.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = stringResource(if (failed) R.string.share else R.string.ready_to_share),
            modifier = Modifier.weight(1f),
            fontSize = 19.sp,
            fontWeight = FontWeight.Bold,
        )
        Box(
            modifier =
                Modifier.offset(x = 10.dp)
                    .size(44.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClose),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = MarkItIcons.Close,
                contentDescription = stringResource(R.string.back_to_editing),
                modifier = Modifier.size(24.dp),
                tint = Tokens.Text,
            )
        }
    }
}

@Composable
private fun MetadataChip(
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .height(36.dp)
                .background(Tokens.SuccessBg, RoundedCornerShape(18.dp))
                .padding(start = 10.dp, end = 14.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MarkItIcons.ShieldCheck,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = Tokens.SuccessText,
        )
        Text(
            text = stringResource(R.string.metadata_removed),
            color = Tokens.SuccessText,
            fontSize = 13.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@Preview
@Composable
private fun Preview_ShareSheetContent_Exporting() {
    MarkItPreview(padding = 0.dp) { ShareSheetContent(ShareState(export = ActionStatus.Working)) }
}

@Preview
@Composable
private fun Preview_ShareSheetContent_Ready() {
    MarkItPreview(padding = 0.dp) { ShareSheetContent(ShareState(export = ActionStatus.Done)) }
}

@Preview
@Composable
private fun Preview_ShareSheetContent_SavedAndCopied() {
    MarkItPreview(padding = 0.dp) {
        ShareSheetContent(
            ShareState(
                export = ActionStatus.Done,
                save = ActionStatus.Done,
                copy = ActionStatus.Done,
            ),
        )
    }
}

@Preview
@Composable
private fun Preview_ShareSheetContent_ExportFailed() {
    MarkItPreview(padding = 0.dp) { ShareSheetContent(ShareState(export = ActionStatus.Failed)) }
}

@Preview
@Composable
private fun Preview_ShareSheetContent_SourceUnreadable() {
    MarkItPreview(padding = 0.dp) {
        ShareSheetContent(ShareState(export = ActionStatus.Failed, sourceUnreadable = true))
    }
}

@Preview
@Composable
private fun Preview_ShareSheetContent_SaveFailed() {
    MarkItPreview(padding = 0.dp) {
        ShareSheetContent(ShareState(export = ActionStatus.Done, save = ActionStatus.Failed))
    }
}
