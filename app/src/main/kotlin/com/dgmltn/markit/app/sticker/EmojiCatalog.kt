package com.dgmltn.markit.app.sticker

import android.content.Context
import android.graphics.Paint

/** The picker's grid before anything is searched, in the design's order. */
internal val DefaultGlyphs =
    listOf(
        "👀",
        "🔥",
        "❗",
        "❓",
        "✅",
        "❌",
        "👍",
        "😂",
        "😮",
        "❤️",
        "⭐",
        "💡",
        "🚧",
        "📍",
        "⚠️",
        "👉",
        "💯",
        "🙌",
        "😍",
        "🤔",
        "🎯",
    )

/**
 * Emoji searchable by name and keyword, read from `glyph<TAB>name<TAB>keyword|keyword` [lines] in
 * catalog order. The keywords column may be missing; other lines are skipped.
 */
class EmojiCatalog(lines: Sequence<String>) {
    private class Entry(val name: String, val keywords: Set<String>)

    private val entries: Map<String, Entry> =
        lines
            .mapNotNull { line ->
                val columns = line.split('\t')
                val glyph = columns[0]
                val name = columns.getOrNull(1)?.trim().orEmpty()
                val keywords =
                    columns
                        .getOrNull(2)
                        ?.split('|')
                        ?.map { it.trim().lowercase() }
                        ?.filter { it.isNotEmpty() }
                        ?.toSet()
                        .orEmpty()
                if (glyph.isEmpty() || name.isEmpty()) null else glyph to Entry(name, keywords)
            }
            .toMap(LinkedHashMap())

    /** Catalog glyphs by their form without U+FE0F, which typed sequences often leave out. */
    private val bareGlyphs: Map<String, String> = entries.keys.associateBy { it.withoutVs16() }

    val defaults: List<String> = DefaultGlyphs

    /**
     * Every emoji whose name or a keyword contains [query], ignoring case, in catalog order;
     * [defaults] for a blank query.
     */
    fun search(query: String): List<String> {
        val needle = query.trim()
        if (needle.isEmpty()) return defaults
        return entries
            .filterValues { entry ->
                entry.name.contains(needle, ignoreCase = true) ||
                    entry.keywords.any { it.contains(needle, ignoreCase = true) }
            }
            .keys
            .toList()
    }

    /**
     * Up to [MAX_RELATED] catalog emoji sharing a keyword with any of [typed], most shared keywords
     * first and then in catalog order, leaving out [typed] themselves.
     */
    fun related(typed: List<String>): List<String> {
        val wanted = typed.flatMap(::keywordsOf).toSet()
        if (wanted.isEmpty()) return emptyList()
        return entries
            .asSequence()
            .filter { (glyph, _) -> glyph !in typed }
            .map { (glyph, entry) -> glyph to entry.keywords.count { it in wanted } }
            .filter { (_, shared) -> shared > 0 }
            .sortedByDescending { (_, shared) -> shared }
            .take(MAX_RELATED)
            .map { (glyph, _) -> glyph }
            .toList()
    }

    fun nameOf(glyph: String): String? = entries[glyph]?.name

    /**
     * [glyph]'s keywords; for an emoji not in the catalog, those of its form without skin tones, or
     * else every keyword of the parts of its ZWJ sequence. Each lookup ignores U+FE0F.
     */
    private fun keywordsOf(glyph: String): Set<String> {
        val toneless = glyph.withoutSkinTones()
        return lookUp(glyph)?.keywords
            ?: lookUp(toneless)?.keywords
            ?: toneless
                .split(ZWJ)
                .takeIf { it.size > 1 }
                ?.flatMap { lookUp(it)?.keywords.orEmpty() }
                ?.toSet()
            ?: emptySet()
    }

    private fun lookUp(glyph: String): Entry? =
        entries[glyph] ?: bareGlyphs[glyph.withoutVs16()]?.let(entries::get)
}

/** The most emoji [EmojiCatalog.related] returns: seven rows of the grid. */
private const val MAX_RELATED = 49
private const val ZWJ = "\u200D"
private const val VS16 = "\uFE0F"
private val SKIN_TONES = 0x1F3FB..0x1F3FF

private fun String.withoutVs16(): String = replace(VS16, "")

private fun String.withoutSkinTones(): String = buildString {
    this@withoutSkinTones.codePoints().forEach { if (it !in SKIN_TONES) appendCodePoint(it) }
}

/** The bundled catalog, without the emoji this device's font cannot draw. */
fun loadEmojiCatalog(context: Context): EmojiCatalog {
    val paint = Paint()
    return context.assets.open(EMOJI_ASSET).bufferedReader().useLines { lines ->
        EmojiCatalog(
            lines.filter { paint.hasGlyph(it.substringBefore('\t')) }.toList().asSequence(),
        )
    }
}

private const val EMOJI_ASSET = "emoji.tsv"
