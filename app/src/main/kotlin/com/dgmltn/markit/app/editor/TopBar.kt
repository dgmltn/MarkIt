package com.dgmltn.markit.app.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.theme.LocalAccent
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens

/**
 * Close on the left; Undo, Redo and the Share pill on the right, below the status bar.
 * [onShareBoundsChange] reports the pill's bounds in the window.
 */
@Composable
fun TopBar(
    canUndo: Boolean,
    canRedo: Boolean,
    onClose: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onShare: () -> Unit,
    modifier: Modifier = Modifier,
    onShareBoundsChange: (Rect) -> Unit = {},
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(48.dp)
                .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        BarIconButton(MarkItIcons.Close, stringResource(R.string.close), onClose)
        Spacer(Modifier.weight(1f))
        BarIconButton(MarkItIcons.Undo, stringResource(R.string.undo), onUndo, enabled = canUndo)
        BarIconButton(MarkItIcons.Redo, stringResource(R.string.redo), onRedo, enabled = canRedo)
        SharePill(
            onClick = onShare,
            modifier =
                Modifier.padding(start = 8.dp).onGloballyPositioned {
                    onShareBoundsChange(it.boundsInWindow())
                },
        )
    }
}

@Composable
private fun BarIconButton(
    icon: ImageVector,
    contentDescription: String,
    onClick: () -> Unit,
    enabled: Boolean = true,
) {
    Box(
        modifier =
            Modifier.size(44.dp)
                .clip(CircleShape)
                .clickable(enabled = enabled, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            modifier = Modifier.size(24.dp),
            tint = if (enabled) Tokens.Text else Tokens.Disabled,
        )
    }
}

@Composable
private fun SharePill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    Row(
        modifier =
            modifier
                .height(44.dp)
                .clip(CircleShape)
                .background(accent.accent)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 14.dp, end = 18.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MarkItIcons.Share,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = accent.onAccent,
        )
        Text(
            text = stringResource(R.string.share),
            color = accent.onAccent,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Preview
@Composable
private fun Preview_TopBar_NothingToUndo() {
    MarkItPreview(padding = 0.dp) {
        TopBar(
            canUndo = false,
            canRedo = false,
            onClose = {},
            onUndo = {},
            onRedo = {},
            onShare = {},
        )
    }
}

@Preview
@Composable
private fun Preview_TopBar_CanUndo() {
    MarkItPreview(padding = 0.dp) {
        TopBar(
            canUndo = true,
            canRedo = false,
            onClose = {},
            onUndo = {},
            onRedo = {},
            onShare = {},
        )
    }
}

@Preview
@Composable
private fun Preview_TopBar_CanUndoAndRedo() {
    MarkItPreview(padding = 0.dp) {
        TopBar(
            canUndo = true,
            canRedo = true,
            onClose = {},
            onUndo = {},
            onRedo = {},
            onShare = {},
        )
    }
}
