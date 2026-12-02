package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.model.Cover
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.cover
import com.dgmltn.markit.domain.model.withCover

/** Whether a stroke covers all of the photo outside it, so the photo is inverted. */
internal val EditorDocument.inverted: Boolean
    get() = marks.any { it is StrokeMark && it.cover == Cover.Outside }

/** Keyholes share one cover: this stroke in the ink and colour of [cover]. */
private fun StrokeMark.inInkOf(cover: StrokeMark): StrokeMark =
    copy(color = cover.color, blur = cover.blur)

/**
 * While the photo is inverted, every filled stroke is one of its keyholes, and they all share the
 * ink of [changed], the stroke just edited, or else of the first of them.
 */
internal fun EditorDocument.withKeyholesAgreeing(changed: MarkId?): EditorDocument {
    if (!inverted) return this
    val joined = marks.map {
        if (it is StrokeMark && it.cover == Cover.Inside) it.withCover(Cover.Outside) else it
    }
    val keyholes = joined.filterIsInstance<StrokeMark>().filter { it.cover == Cover.Outside }
    val ink = keyholes.firstOrNull { it.id == changed } ?: keyholes.first()
    return copy(marks = joined.map { if (it in keyholes) (it as StrokeMark).inInkOf(ink) else it })
}

/** Puts every keyhole back to a filled stroke, and [tapped] to its line only. */
internal fun EditorDocument.withoutCover(tapped: StrokeMark): EditorDocument =
    copy(
        marks =
            marks.map { mark: Mark ->
                when {
                    mark.id == tapped.id -> tapped.withCover(Cover.Line)
                    mark is StrokeMark && mark.cover == Cover.Outside ->
                        mark.withCover(Cover.Inside)
                    else -> mark
                }
            },
    )
