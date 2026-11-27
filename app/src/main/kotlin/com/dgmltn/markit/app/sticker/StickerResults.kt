package com.dgmltn.markit.app.sticker

enum class ResultsSection {
    Emoji,
    Related,
}

/** The picker's main grid: its [glyphs] under the [section] label. */
data class StickerResults(
    val section: ResultsSection,
    val glyphs: List<String>,
)

/**
 * The grid for [query]: matches for its text; else emoji related to its typed emoji; else the
 * defaults. Until [catalog] has loaded there are only the defaults, and text matches nothing.
 */
fun stickerResults(catalog: EmojiCatalog?, query: EmojiQuery): StickerResults {
    if (query.text.isNotEmpty()) {
        return StickerResults(ResultsSection.Emoji, catalog?.search(query.text).orEmpty())
    }
    val related = if (query.typed.isEmpty()) emptyList() else catalog?.related(query.typed)
    return if (related.isNullOrEmpty()) {
        StickerResults(ResultsSection.Emoji, catalog?.defaults ?: DefaultGlyphs)
    } else {
        StickerResults(ResultsSection.Related, related)
    }
}
