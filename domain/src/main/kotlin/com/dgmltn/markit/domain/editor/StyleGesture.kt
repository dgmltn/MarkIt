package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.model.EditorDocument

/** A slider being dragged over the selected mark. Its [live] document commits on release. */
data class StyleGesture(override val live: EditorDocument) : Gesture

/**
 * Applies [edit] to the styles at once, but holds any change it makes to the document as a
 * [StyleGesture] instead of a history step. With a mark selected the gesture lasts until the slider
 * commits, even while the preview sits on the committed value. Ignored while another gesture is in
 * progress.
 */
internal fun EditorState.previewStyle(edit: EditorState.() -> EditorState): EditorState {
    if (gesture != null && gesture !is StyleGesture) return this
    val edited = copy(gesture = null).edit()
    val live = edited.history.present
    return edited.copy(
        history = history,
        gesture = if (selectedMark == null) null else StyleGesture(live),
    )
}

internal fun EditorState.withoutStylePreview(): EditorState =
    if (gesture is StyleGesture) copy(gesture = null) else this
