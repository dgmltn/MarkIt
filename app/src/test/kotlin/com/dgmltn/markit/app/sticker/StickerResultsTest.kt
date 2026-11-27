package com.dgmltn.markit.app.sticker

import kotlin.test.Test
import kotlin.test.assertEquals

class StickerResultsTest {
    private val catalog =
        EmojiCatalog(
            sequenceOf(
                "🐈\tcat\tanimal|pet",
                "🐕\tdog\tanimal|pet",
                "🚀\trocket\tspace",
                "🌌\tmilky way\tspace",
                "🍕\tpizza\tslice",
            ),
        )

    @Test
    fun aBlankQueryShowsTheDefaultEmoji() {
        assertEquals(
            StickerResults(ResultsSection.Emoji, DefaultGlyphs),
            stickerResults(catalog, EmojiQuery(emptyList(), "")),
        )
    }

    @Test
    fun searchTextShowsItsMatchesWithOrWithoutTypedEmoji() {
        val matches = StickerResults(ResultsSection.Emoji, listOf("🐈"))

        assertEquals(matches, stickerResults(catalog, EmojiQuery(emptyList(), "cat")))
        assertEquals(matches, stickerResults(catalog, EmojiQuery(listOf("🚀"), "cat")))
    }

    @Test
    fun searchTextWithNoMatchesShowsAnEmptyEmojiSection() {
        assertEquals(
            StickerResults(ResultsSection.Emoji, emptyList()),
            stickerResults(catalog, EmojiQuery(emptyList(), "zzz")),
        )
    }

    @Test
    fun onlyTypedEmojiShowWhatIsRelatedToThem() {
        assertEquals(
            StickerResults(ResultsSection.Related, listOf("🌌")),
            stickerResults(catalog, EmojiQuery(listOf("🚀"), "")),
        )
    }

    @Test
    fun typedEmojiWithNothingRelatedShowTheDefaultEmoji() {
        assertEquals(
            StickerResults(ResultsSection.Emoji, DefaultGlyphs),
            stickerResults(catalog, EmojiQuery(listOf("🍕"), "")),
        )
    }

    @Test
    fun beforeTheCatalogLoadsOnlyTheDefaultsShow() {
        assertEquals(
            StickerResults(ResultsSection.Emoji, DefaultGlyphs),
            stickerResults(null, EmojiQuery(listOf("🚀"), "")),
        )
        assertEquals(
            StickerResults(ResultsSection.Emoji, emptyList()),
            stickerResults(null, EmojiQuery(emptyList(), "cat")),
        )
    }
}
