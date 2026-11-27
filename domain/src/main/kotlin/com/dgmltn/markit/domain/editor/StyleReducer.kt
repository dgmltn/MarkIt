package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark

internal fun EditorState.setColor(color: ArgbColor): EditorState =
    if (gesture is TextEditGesture) {
        recolourEditedText(color)
    } else {
        editStyleAndSelection(
            style = { it.copy(color = color) },
            mark = {
                when (it) {
                    is StrokeMark -> it.copy(color = color)
                    is ArrowMark -> it.copy(color = color)
                    is TextMark -> it.copy(color = color)
                    is StickerMark -> it
                }
            },
        )
    }

internal fun EditorState.setWidth(widthDp: Float): EditorState {
    val clamped = widthDp.coerceIn(ToolStyle.MIN_WIDTH_DP, ToolStyle.MAX_WIDTH_DP)
    val width = clamped * imagePxPerDp
    return editStyleAndSelection(
        style = { it.copy(widthDp = clamped) },
        mark = {
            when (it) {
                is StrokeMark -> it.copy(width = width)
                is ArrowMark -> it.copy(width = width)
                is TextMark,
                is StickerMark -> it
            }
        },
    )
}

/**
 * Applies [style] to the style of the selected mark's tool, or of the current tool when nothing is
 * selected, and applies [mark] to the selected mark as one history step.
 */
private fun EditorState.editStyleAndSelection(
    style: (ToolStyle) -> ToolStyle,
    mark: (Mark) -> Mark,
): EditorState {
    val document = history.present
    val selected = selection?.let { id -> document.marks.firstOrNull { it.id == id } }
    val styleTool = selected?.tool ?: tool
    val nextStyles = styles[styleTool]?.let { styles + (styleTool to style(it)) } ?: styles
    if (selected == null) return copy(styles = nextStyles)
    val edited = document.copy(marks = document.marks.map { if (it == selected) mark(it) else it })
    return copy(styles = nextStyles, history = history.commit(edited))
}

internal val Mark.tool: Tool
    get() =
        when (this) {
            is StrokeMark -> Tool.Pen
            is ArrowMark -> Tool.Arrow
            is TextMark -> Tool.Text
            is StickerMark -> Tool.Sticker
        }
