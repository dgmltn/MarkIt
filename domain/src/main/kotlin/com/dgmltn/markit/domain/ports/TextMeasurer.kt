package com.dgmltn.markit.domain.ports

import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.TextStyleKind

fun interface TextMeasurer {
    fun measure(text: String, style: TextStyleKind, fontSize: Float): Size
}
