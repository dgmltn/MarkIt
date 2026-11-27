package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.model.ArrowMark

/** Curve straightens a bent arrow, and shows or hides the bend handle of a straight one. */
internal fun EditorState.toggleCurve(): EditorState {
    val arrow = selectedMark as? ArrowMark ?: return this
    return if (arrow.bend != null) straighten(arrow) else copy(showBend = !showBend)
}

/** Straightens [arrow] as one history step and hides its bend handle. */
internal fun EditorState.straighten(arrow: ArrowMark): EditorState =
    commitMark(arrow.copy(bend = null)).copy(showBend = false)
