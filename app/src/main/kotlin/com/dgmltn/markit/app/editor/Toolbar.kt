package com.dgmltn.markit.app.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.theme.LocalAccent
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.Tool

/** The five tools, with the [activeTool] on the accent-tinted container. */
@Composable
fun Toolbar(
    activeTool: Tool,
    onSelectTool: (Tool) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars.only(WindowInsetsSides.Bottom))
                .padding(start = 10.dp, top = 8.dp, end = 10.dp)
                .selectableGroup(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        for (tool in Tool.entries) {
            ToolbarItem(
                icon = tool.icon,
                label = stringResource(tool.label),
                selected = tool == activeTool,
                onClick = { onSelectTool(tool) },
            )
        }
    }
}

@Composable
private fun ToolbarItem(
    icon: ImageVector,
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val accent = LocalAccent.current
    val content = if (selected) accent.accent else Tokens.Muted
    Column(
        modifier =
            Modifier.size(width = 68.dp, height = 64.dp)
                .clip(RoundedCornerShape(18.dp))
                .background(if (selected) accent.container else Color.Transparent)
                .selectable(selected = selected, role = Role.Tab, onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(24.dp),
            tint = content,
        )
        Text(text = label, color = content, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

private val Tool.icon: ImageVector
    get() =
        when (this) {
            Tool.Crop -> MarkItIcons.Crop
            Tool.Pen -> MarkItIcons.Pen
            Tool.Arrow -> MarkItIcons.Arrow
            Tool.Text -> MarkItIcons.Text
            Tool.Sticker -> MarkItIcons.Sticker
        }

private val Tool.label: Int
    get() =
        when (this) {
            Tool.Crop -> R.string.tool_crop
            Tool.Pen -> R.string.tool_pen
            Tool.Arrow -> R.string.tool_arrow
            Tool.Text -> R.string.tool_text
            Tool.Sticker -> R.string.tool_sticker
        }

@Preview
@Composable
private fun Preview_Toolbar_Pen() {
    MarkItPreview(padding = 0.dp) { Toolbar(activeTool = Tool.Pen, onSelectTool = {}) }
}

@Preview
@Composable
private fun Preview_Toolbar_Arrow() {
    MarkItPreview(padding = 0.dp) { Toolbar(activeTool = Tool.Arrow, onSelectTool = {}) }
}
