@file:Suppress("TooManyFunctions")

package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StickerOutline
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.TextStyleKind

private const val TEXT_SIZE_DP = 30f

object StickerDefaults {
    const val SIZE_DP = 96f
    const val OUTLINE_WIDTH_DP = 5f
    const val MIN_OUTLINE_WIDTH_DP = 1f
    const val MAX_OUTLINE_WIDTH_DP = 12f
}

/**
 * Typing into the text mark [id]. Its [live] document holds the edit until it finishes as one
 * history step.
 */
data class TextEditGesture(val id: MarkId, override val live: EditorDocument) : Gesture

internal fun EditorState.startNewText(point: Point, newId: () -> MarkId): EditorState {
    val mark =
        TextMark(
            id = newId(),
            text = "",
            style = textStyle,
            color = styles.getValue(Tool.Text).color,
            fontSize = TEXT_SIZE_DP * imagePxPerDp,
            transform = uprightAt(point),
        )
    return copy(
        selection = mark.id,
        editingText = mark.id,
        gesture = TextEditGesture(mark.id, history.present.plus(mark)),
    )
}

internal fun EditorState.startTextEdit(id: MarkId): EditorState =
    copy(
        selection = id,
        tool = Tool.Text,
        editingText = id,
        gesture = TextEditGesture(id, history.present),
    )

internal fun EditorState.changeText(text: String): EditorState = editLiveText {
    it.copy(text = text)
}

/** Commits the edit as one step, or removes the mark when its text is blank. */
internal fun EditorState.finishTextEdit(): EditorState {
    val gesture = gesture as? TextEditGesture ?: return copy(editingText = null)
    val text = gesture.live.marks.firstOrNull { it.id == gesture.id } as? TextMark
    val blank = text == null || text.text.isBlank()
    val document = if (blank) gesture.live.without(gesture.id) else gesture.live
    return copy(
        history = history.commit(document),
        gesture = null,
        editingText = null,
        selection = if (blank) null else selection,
    )
}

internal fun EditorState.settleTextEdit(): EditorState =
    if (gesture is TextEditGesture) finishTextEdit() else this

/** Abandons a text edit in progress; a text mark that was never committed is deselected. */
internal fun EditorState.dropTextEdit(): EditorState {
    val gesture = gesture as? TextEditGesture ?: return this
    val committed = history.present.marks.any { it.id == gesture.id }
    return copy(
        gesture = null,
        editingText = null,
        selection = if (committed) selection else null,
    )
}

internal fun EditorState.recolourEditedText(color: ArgbColor): EditorState {
    val style = styles.getValue(Tool.Text).edited { it.copy(color = color) }
    return copy(styles = styles + (Tool.Text to style)).editLiveText { it.copy(color = color) }
}

internal fun EditorState.setTextStyle(kind: TextStyleKind): EditorState {
    val state = copy(textStyle = kind)
    val selected = selectedMark as? TextMark
    return when {
        gesture is TextEditGesture -> state.editLiveText { it.copy(style = kind) }
        selected != null -> state.commitMark(selected.copy(style = kind))
        else -> state
    }
}

internal fun EditorState.placeSticker(
    content: StickerContent,
    center: Point,
    newId: () -> MarkId,
): EditorState {
    val mark =
        StickerMark(
            id = newId(),
            content = content,
            outline = StickerOutline(width = StickerDefaults.OUTLINE_WIDTH_DP * imagePxPerDp),
            size = StickerDefaults.SIZE_DP * imagePxPerDp,
            transform = uprightAt(center),
            flipped = false,
        )
    return copy(
        history = history.commit(history.present.plus(mark)),
        selection = mark.id,
        sheet = null,
    )
}

internal fun EditorState.flipSticker(): EditorState = editSticker { it.copy(flipped = !it.flipped) }

internal fun EditorState.setOutlineColor(color: ArgbColor): EditorState = editSticker {
    it.copy(outline = it.outline.copy(color = color))
}

internal fun EditorState.setOutlineWidth(widthDp: Float?): EditorState {
    if (widthDp == null) return editSticker { it.copy(outline = it.outline.copy(enabled = false)) }
    val clamped =
        widthDp.coerceIn(StickerDefaults.MIN_OUTLINE_WIDTH_DP, StickerDefaults.MAX_OUTLINE_WIDTH_DP)
    return editSticker {
        it.copy(outline = it.outline.copy(enabled = true, width = clamped * imagePxPerDp))
    }
}

private fun EditorState.editLiveText(edit: (TextMark) -> TextMark): EditorState {
    val gesture = gesture as? TextEditGesture
    val text = gesture?.live?.marks?.firstOrNull { it.id == gesture.id } as? TextMark
    if (gesture == null || text == null) return this
    return copy(gesture = gesture.copy(live = gesture.live.replacing(edit(text))))
}

private fun EditorState.editSticker(edit: (StickerMark) -> StickerMark): EditorState {
    val sticker = selectedMark as? StickerMark ?: return this
    return commitMark(edit(sticker))
}

/**
 * Places a mark at [center] so it reads upright on screen: its rotation cancels the picture's, and
 * it is mirrored back when the picture is flipped.
 */
private fun EditorState.uprightAt(center: Point): Transform2D {
    val picture = history.present.transform
    return Transform2D(
        translation = center,
        scaleX = if (picture.flipH) -1f else 1f,
        rotationDegrees = picture.rotationDegrees,
    )
}
