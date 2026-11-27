package com.dgmltn.markit.app.sticker

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class EmojiCatalogTest {
    private val catalog =
        EmojiCatalog(
            sequenceOf(
                "😀\tgrinning face\tface|grin|grinning face",
                "🔥\tfire\tflame|hot|tool",
                "🚒\tfire engine\tengine|fire|truck",
                "👀\teyes\teye|face",
                "🧑\tperson\tadult|gender-neutral|person",
                "🚀\trocket\trocket|space",
                "🧑‍🚀\tastronaut\tastronaut|rocket|space",
                "🌌\tmilky way\tspace",
                "👍\tthumbs up\t+1|hand|thumb|up",
                "✋\traised hand\thand",
                "🪐\tringed planet\tplanet|ringed|saturn",
                "🍕\tpizza\tcheese|slice",
                "❤️\tred heart\theart|love",
                "🦄\tunicorn",
                "\u270C\uFE0F\tvictory hand\thand|v|victory",
                "not a valid line",
                "",
            ),
        )

    @Test
    fun searchFindsAnEmojiByName() {
        assertTrue("🔥" in catalog.search("fire"))
    }

    @Test
    fun searchMatchesPartOfANameInCatalogOrder() {
        assertEquals(listOf("🔥", "🚒"), catalog.search("fir"))
    }

    @Test
    fun searchIgnoresCase() {
        assertEquals(catalog.search("fire"), catalog.search("FiRe"))
    }

    @Test
    fun searchFindsAnEmojiByKeyword() {
        assertEquals(listOf("🍕"), catalog.search("chees"))
    }

    @Test
    fun searchMatchesANameOrAKeywordInCatalogOrder() {
        assertEquals(listOf("🔥", "🚒"), catalog.search("hot").plus(catalog.search("truck")))
        assertEquals(listOf("🚀", "🧑‍🚀", "🌌"), catalog.search("space"))
    }

    @Test
    fun aLineWithoutKeywordsIsStillSearchableByName() {
        assertEquals(listOf("🦄"), catalog.search("unicorn"))
    }

    @Test
    fun aBlankQueryReturnsTheDefaultsInDesignOrder() {
        val blank = catalog.search("  ")

        assertEquals(catalog.defaults, blank)
        assertEquals(21, blank.size)
        assertEquals("👀", blank.first())
    }

    @Test
    fun anEmojiHasItsName() {
        assertEquals("fire engine", catalog.nameOf("🚒"))
    }

    @Test
    fun relatedEmojiShareAKeywordAndComeMostSharedFirstThenInCatalogOrder() {
        assertEquals(listOf("🧑‍🚀", "🌌"), catalog.related(listOf("🚀")))
    }

    @Test
    fun relatedLeavesOutTheTypedEmoji() {
        assertEquals(listOf("🌌"), catalog.related(listOf("🚀", "🧑‍🚀")))
    }

    @Test
    fun anUnknownSkinToneVariantIsRelatedThroughItsBaseEmoji() {
        assertEquals(listOf("👍", "✋", "\u270C\uFE0F"), catalog.related(listOf("👍🏽")))
    }

    @Test
    fun aSkinToneVariantIsRelatedThroughABaseStoredWithAVariationSelector() {
        assertEquals(
            listOf("\u270C\uFE0F", "👍", "✋"),
            catalog.related(listOf("\u270C\uD83C\uDFFD")),
        )
    }

    @Test
    fun anUnknownZwjSequenceIsRelatedThroughItsParts() {
        assertEquals(listOf("🧑", "🪐"), catalog.related(listOf("🧑‍🪐")))
    }

    @Test
    fun aZwjSequenceWithSkinTonesIsRelatedThroughItsPartsWithoutThem() {
        assertEquals(
            listOf("🧑", "🚀", "🧑‍🚀", "🌌"),
            catalog.related(listOf("🧑🏽‍🚀‍🌌")),
        )
    }

    @Test
    fun relatedStopsAtFortyNine() {
        val big = EmojiCatalog((1..60).asSequence().map { "x$it\tthing $it\tshared" })

        val related = big.related(listOf("x1"))

        assertEquals(49, related.size)
        assertEquals("x2", related.first())
    }

    @Test
    fun anEmojiWithNoSharedKeywordHasNothingRelated() {
        assertEquals(emptyList(), catalog.related(listOf("🍕")))
        assertEquals(emptyList(), catalog.related(listOf("🦖")))
    }
}
