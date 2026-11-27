package com.dgmltn.markit.domain.marks

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StickerOutline
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.ports.TextMeasurer

internal val FixedMeasurer = TextMeasurer { text, _, fontSize ->
    Size(text.length * fontSize * 0.6f, fontSize)
}

internal fun stroke(
    id: String,
    points: List<Point>,
    transform: Transform2D = Transform2D(Point(0f, 0f)),
    fill: Boolean = false,
    width: Float = 10f,
) = StrokeMark(MarkId(id), points, ArgbColor.White, width, fill, transform)

internal fun sticker(
    id: String = "s",
    size: Float = 100f,
    transform: Transform2D = Transform2D(Point(0f, 0f)),
) =
    StickerMark(
        id = MarkId(id),
        content = StickerContent.Emoji("✅"),
        outline = StickerOutline(width = 4f),
        size = size,
        transform = transform,
        flipped = false,
    )
