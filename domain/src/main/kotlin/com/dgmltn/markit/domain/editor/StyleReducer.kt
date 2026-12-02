package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.opacity
import com.dgmltn.markit.domain.model.withOpacity

/** Blur has no colour to set, so picking one never reveals what a blur stroke hides. */
internal fun EditorState.setColor(color: ArgbColor): EditorState {
    val ink = selectedMark?.ink ?: styles[tool]?.ink
    return when {
        gesture is TextEditGesture -> recolourEditedText(color)
        ink == Ink.Blur -> this
        else ->
            editStyleAndSelection(
                style = { it.copy(color = color.withOpacity(1f)) },
                mark = {
                    when (it) {
                        is StrokeMark -> it.copy(color = color.withOpacity(it.color.opacity))
                        is ArrowMark -> it.copy(color = color.withOpacity(it.color.opacity))
                        is TextMark -> it.copy(color = color)
                        is StickerMark -> it
                    }
                },
            )
    }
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
 * Applies [style] to the selected mark's ink, or to the current tool's ink when nothing is
 * selected, and applies [mark] to the selected mark as one history step.
 */
private fun EditorState.editStyleAndSelection(
    style: (InkStyle) -> InkStyle,
    mark: (Mark) -> Mark,
): EditorState {
    val document = history.present
    val selected = selection?.let { id -> document.marks.firstOrNull { it.id == id } }
    val styleTool = selected?.tool ?: tool
    val nextStyles =
        styles[styleTool]?.let { styles + (styleTool to it.edited(selected?.ink ?: it.ink, style)) }
            ?: styles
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

/** Every ink in [old] goes on in [new]; marks already drawn keep their colour. */
internal fun EditorState.swatchReplaced(old: ArgbColor, new: ArgbColor): EditorState {
    val follow = { style: InkStyle ->
        if (style.color == old) style.copy(color = new.withOpacity(1f)) else style
    }
    return copy(
        styles =
            styles.mapValues { (_, tool) ->
                tool.copy(inks = tool.inks.mapValues { (_, style) -> follow(style) })
            },
    )
}
