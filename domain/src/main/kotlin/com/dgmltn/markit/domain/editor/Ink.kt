package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.marks.encloses
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.Cover
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.cover
import com.dgmltn.markit.domain.model.opacity
import com.dgmltn.markit.domain.model.withCover
import com.dgmltn.markit.domain.model.withOpacity

private const val HIGHLIGHT_OPACITY = 0.4f

/** How a mark covers the photo. [opacity] is that of the colour it paints. */
enum class Ink(val opacity: Float) {
    Solid(1f),
    Highlight(HIGHLIGHT_OPACITY),

    /** Hides the photo and paints no colour. */
    Blur(1f),
}

val Mark.ink: Ink
    get() =
        when (this) {
            is StrokeMark -> if (blur) Ink.Blur else color.ink
            is ArrowMark -> color.ink
            is TextMark,
            is StickerMark -> Ink.Solid
        }

private val ArgbColor.ink: Ink
    get() = if (opacity < 1f) Ink.Highlight else Ink.Solid

/** The tools whose marks have an ink to choose. */
private val inkTools = setOf(Tool.Pen, Tool.Arrow)

/** Text and stickers have no ink to choose, and an arrow cannot blur. */
internal fun EditorState.setInk(ink: Ink): EditorState {
    val selected = selectedMark
    val inkTool = selected?.tool ?: tool
    val style = styles[inkTool]?.takeIf { inkTool in inkTools && ink in it.inks } ?: return this
    val inked = copy(styles = styles + (inkTool to style.copy(ink = ink)))
    return if (selected == null) inked else inked.commitMark(selected.inkedWith(ink, style))
}

/** Paint keeps its colour from one ink to another; blur has none, so takes the ink's own. */
private fun Mark.inkedWith(ink: Ink, style: ToolStyle): Mark =
    when (this) {
        is StrokeMark -> {
            val paint = if (blur) style.styleOf(ink).color else color
            val inked = copy(color = paint.withOpacity(ink.opacity), blur = ink == Ink.Blur)
            if (blur) inked else inked.withBlurLoopFilled()
        }
        is ArrowMark -> copy(color = color.withOpacity(ink.opacity))
        is TextMark,
        is StickerMark -> this
    }

/** Fills a closed blur stroke, as a ring of blur would leave what it circles showing. */
internal fun StrokeMark.withBlurLoopFilled(): StrokeMark =
    if (blur && cover == Cover.Line && encloses(points)) withCover(Cover.Inside) else this
