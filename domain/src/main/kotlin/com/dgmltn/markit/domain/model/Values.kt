package com.dgmltn.markit.domain.model

import kotlinx.serialization.Serializable

@JvmInline @Serializable value class MarkId(val value: String)

@JvmInline
@Serializable
value class ArgbColor(val argb: Int) {
    companion object {
        val White = ArgbColor(0xFFFFFFFF.toInt())
    }
}

@JvmInline @Serializable value class ImageRef(val uri: String)

enum class ArrowHead {
    Filled,
    Open,
    None,
}

enum class TextStyleKind {
    Plain,
    Box,
    Outline,
}
