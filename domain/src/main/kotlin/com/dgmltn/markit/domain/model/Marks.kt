package com.dgmltn.markit.domain.model

import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Transform2D
import kotlinx.serialization.Serializable

@Serializable
sealed interface StickerContent {
    @Serializable data class Emoji(val glyph: String) : StickerContent
}

/** [width] is in image pixels. */
@Serializable
data class StickerOutline(
    val enabled: Boolean = true,
    val color: ArgbColor = ArgbColor.White,
    val width: Float,
)

@Serializable
sealed interface Mark {
    val id: MarkId
}

/**
 * [points] are local: relative to the centre of their bounding box. [transform] translation is that
 * centre in image space. A [blur] stroke hides the photo under it instead of painting [color].
 */
@Serializable
data class StrokeMark(
    override val id: MarkId,
    val points: List<Point>,
    val color: ArgbColor,
    val width: Float,
    val fill: Boolean,
    val transform: Transform2D,
    val blur: Boolean = false,
    val invert: Boolean = false,
) : Mark

/** What a stroke covers besides its own line. */
enum class Cover {
    Line,
    Inside,

    /** All of the photo but what the line encloses. */
    Outside,
}

val StrokeMark.cover: Cover
    get() =
        when {
            invert -> Cover.Outside
            fill -> Cover.Inside
            else -> Cover.Line
        }

fun StrokeMark.withCover(cover: Cover): StrokeMark =
    copy(fill = cover == Cover.Inside, invert = cover == Cover.Outside)

/** [head] is the head at [end]; [startHead] the one at [start]. */
@Serializable
data class ArrowMark(
    override val id: MarkId,
    val start: Point,
    val end: Point,
    val bend: Point?,
    val head: ArrowHead,
    val color: ArgbColor,
    val width: Float,
    val startHead: ArrowHead = ArrowHead.None,
) : Mark

/** [fontSize] is in image pixels at scale 1; the text is laid out centred on the local origin. */
@Serializable
data class TextMark(
    override val id: MarkId,
    val text: String,
    val style: TextStyleKind,
    val color: ArgbColor,
    val fontSize: Float,
    val transform: Transform2D,
) : Mark

/** [size] is the edge length in image pixels at scale 1, centred on the local origin. */
@Serializable
data class StickerMark(
    override val id: MarkId,
    val content: StickerContent,
    val outline: StickerOutline,
    val size: Float,
    val transform: Transform2D,
    val flipped: Boolean,
) : Mark

@Serializable
data class EditorDocument(
    val source: ImageRef,
    val transform: ImageTransform,
    val marks: List<Mark>,
)
