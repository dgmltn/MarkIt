package com.dgmltn.markit.app.editor

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.Tool

private const val TRAY_FADE_MILLIS = 150

/** The rounded bottom panel: the [tray] for the [activeTool], cross-faded, above the toolbar. */
@Composable
fun Panel(
    activeTool: Tool,
    onSelectTool: (Tool) -> Unit,
    modifier: Modifier = Modifier,
    tray: @Composable (Tool) -> Unit,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Tokens.Panel, RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp)),
    ) {
        Crossfade(
            targetState = activeTool,
            modifier =
                Modifier.fillMaxWidth()
                    .height(112.dp)
                    .padding(start = 20.dp, top = 10.dp, end = 20.dp),
            animationSpec = tween(TRAY_FADE_MILLIS),
            label = "tray",
        ) { tool ->
            Box(Modifier.fillMaxSize()) { tray(tool) }
        }
        Toolbar(activeTool = activeTool, onSelectTool = onSelectTool)
    }
}

@Preview
@Composable
private fun Preview_Panel() {
    MarkItPreview(padding = 0.dp) {
        Panel(activeTool = Tool.Pen, onSelectTool = {}) {
            Text("Tray for $it", color = Tokens.Text)
        }
    }
}

@Preview
@Composable
private fun Preview_Panel_EmptyTray() {
    MarkItPreview(padding = 0.dp) { Panel(activeTool = Tool.Crop, onSelectTool = {}) {} }
}
