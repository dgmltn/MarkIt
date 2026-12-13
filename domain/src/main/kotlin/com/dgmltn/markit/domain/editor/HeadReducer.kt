package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark

internal fun EditorState.cycleEndHead(): EditorState {
    val arrow = selectedMark as? ArrowMark ?: return this
    return commitMark(arrow.copy(head = arrow.head.next()))
}

internal fun EditorState.cycleStartHead(): EditorState {
    val arrow = selectedMark as? ArrowMark ?: return this
    return commitMark(arrow.copy(startHead = arrow.startHead.next()))
}

private fun ArrowHead.next(): ArrowHead =
    when (this) {
        ArrowHead.Filled -> ArrowHead.Open
        ArrowHead.Open -> ArrowHead.FilledReversed
        ArrowHead.FilledReversed -> ArrowHead.OpenReversed
        ArrowHead.OpenReversed -> ArrowHead.None
        ArrowHead.None -> ArrowHead.Filled
    }
