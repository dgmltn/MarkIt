package com.dgmltn.markit.app.sticker

import android.annotation.SuppressLint
import android.icu.lang.UCharacter
import android.icu.lang.UProperty
import android.icu.text.BreakIterator

/** A sticker search: the emoji in it, in typed order, and the [text] left to search by name. */
data class EmojiQuery(
    val typed: List<String>,
    val text: String,
)

/**
 * Splits [query] into extended grapheme clusters. A cluster is a typed emoji when it is an emoji
 * sequence that [canDraw] says the font can draw; the other clusters, with runs of whitespace
 * collapsed and trimmed, are the text.
 */
fun splitEmojiQuery(
    query: String,
    canDraw: (String) -> Boolean,
): EmojiQuery {
    val typed = LinkedHashSet<String>()
    val text = StringBuilder()
    val clusters = joinZwjClusters(query.graphemeClusters()) { it.codePointAt(0).isEmoji() }
    for (cluster in clusters) {
        if (cluster.isEmojiSequence() && canDraw(cluster)) typed += cluster
        else text.append(cluster)
    }
    return EmojiQuery(typed.toList(), text.replace(WHITESPACE, " ").trim())
}

private fun String.graphemeClusters(): List<String> {
    val clusters = BreakIterator.getCharacterInstance().apply { setText(this@graphemeClusters) }
    val found = mutableListOf<String>()
    var start = clusters.first()
    var end = clusters.next()
    while (end != BreakIterator.DONE) {
        found += substring(start, end)
        start = end
        end = clusters.next()
    }
    return found
}

/**
 * Joins each cluster ending in a ZWJ to the next one when [startsWithEmoji] says it begins with an
 * emoji other than a keycap base or a regional indicator, which never follow a ZWJ. ICU before 62
 * (Android 9 and earlier) breaks after a ZWJ unless a few old emoji follow, so it splits sequences
 * such as 👩‍💻 that the font can still draw.
 */
internal fun joinZwjClusters(
    clusters: List<String>,
    startsWithEmoji: (String) -> Boolean,
): List<String> {
    val joined = mutableListOf<String>()
    for (cluster in clusters) {
        val last = joined.lastOrNull()
        if (last != null && last.endsWith(ZWJ_CHAR) && cluster.canFollowZwj(startsWithEmoji)) {
            joined[joined.lastIndex] = last + cluster
        } else {
            joined += cluster
        }
    }
    return joined
}

private fun String.canFollowZwj(startsWithEmoji: (String) -> Boolean): Boolean {
    val first = codePointAt(0)
    return first !in KEYCAP_BASES && first !in REGIONAL_INDICATORS && startsWithEmoji(this)
}

/**
 * A keycap base counts only with its keycap mark, a regional indicator only as half of a flag, and
 * any other emoji when it is drawn as an emoji by default or is made one by U+FE0F, a skin tone, a
 * ZWJ or a tag sequence. A cluster ending in a ZWJ is never one.
 */
private fun String.isEmojiSequence(): Boolean {
    val codePoints = codePoints().toArray()
    val first = codePoints.first()
    return when {
        codePoints.last() == ZWJ -> false
        first in KEYCAP_BASES -> KEYCAP in codePoints
        first in REGIONAL_INDICATORS -> codePoints.size == 2 && codePoints[1] in REGIONAL_INDICATORS
        else -> first.hasEmojiPresentation() || (first.isEmoji() && codePoints.any(::makesEmoji))
    }
}

private fun makesEmoji(codePoint: Int): Boolean =
    codePoint == VS16 || codePoint == ZWJ || codePoint in SKIN_TONES || codePoint in TAGS

/**
 * [UProperty.EMOJI] and [UProperty.EMOJI_PRESENTATION] are compile-time constants that ICU has
 * answered since ICU 57; Android 8.0 (API 26) ships ICU 58, though the SDK lists them from API 28.
 */
@SuppressLint("InlinedApi")
private fun Int.isEmoji(): Boolean = UCharacter.hasBinaryProperty(this, UProperty.EMOJI)

@SuppressLint("InlinedApi")
private fun Int.hasEmojiPresentation(): Boolean =
    UCharacter.hasBinaryProperty(this, UProperty.EMOJI_PRESENTATION)

private val KEYCAP_BASES = setOf('#'.code, '*'.code) + ('0'.code..'9'.code)
private const val KEYCAP = 0x20E3
private const val VS16 = 0xFE0F
private const val ZWJ = 0x200D
private const val ZWJ_CHAR = '\u200D'
private val SKIN_TONES = 0x1F3FB..0x1F3FF
private val TAGS = 0xE0020..0xE007F
private val REGIONAL_INDICATORS = 0x1F1E6..0x1F1FF
private val WHITESPACE = Regex("\\s+")
