package com.dgmltn.markit.app.sticker

import android.graphics.Paint
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import org.junit.runner.RunWith

/** Runs on a device, whose ICU segments the query and whose font decides what can be drawn. */
@RunWith(AndroidJUnit4::class)
class EmojiQueryTest {
    private val font = Paint()

    private fun split(query: String) = splitEmojiQuery(query, font::hasGlyph)

    @Test
    fun aZwjSequenceWithASkinToneAndAnotherEmojiAreTwoTypedEmoji() {
        assertEquals(EmojiQuery(listOf("🧑🏽‍🚀", "🪩"), ""), split("🧑🏽‍🚀🪩"))
    }

    @Test
    fun textAndAnEmojiSplitIntoTheTextAndTheEmoji() {
        assertEquals(EmojiQuery(listOf("🐈"), "cat"), split("cat 🐈"))
    }

    @Test
    fun aSkinToneVariantIsOneEmoji() {
        assertEquals(EmojiQuery(listOf("👍🏽"), ""), split("👍🏽"))
    }

    @Test
    fun aSkinToneVariantOfATextDefaultEmojiIsOneEmoji() {
        assertEquals(EmojiQuery(listOf("\u270C\uD83C\uDFFD"), ""), split("\u270C\uD83C\uDFFD"))
        assertEquals(EmojiQuery(listOf("\u261D\uD83C\uDFFD"), ""), split("\u261D\uD83C\uDFFD"))
    }

    @Test
    fun aClusterEndingInAZwjIsNotAnEmoji() {
        assertEquals(EmojiQuery(emptyList(), "\uD83D\uDC69\u200Dx"), split("\uD83D\uDC69\u200Dx"))
    }

    @Test
    fun aFlagIsOneEmoji() {
        assertEquals(EmojiQuery(listOf("🇨🇦"), ""), split("🇨🇦"))
    }

    @Test
    fun aKeycapIsOneEmoji() {
        assertEquals(EmojiQuery(listOf("1️⃣"), ""), split("1️⃣"))
    }

    @Test
    fun aVariationSelectorFormIsOneEmoji() {
        assertEquals(EmojiQuery(listOf("❤️"), ""), split("❤️"))
    }

    @Test
    fun digitsHashStarAndPunctuationAreNeverEmoji() {
        assertEquals(EmojiQuery(emptyList(), "123 #*"), split("123 #*"))
        assertEquals(EmojiQuery(emptyList(), "hi, there!"), split(" hi, there! "))
    }

    @Test
    fun aRepeatedEmojiAppearsOnceInTypedOrder() {
        assertEquals(EmojiQuery(listOf("🔥", "👀"), ""), split("🔥👀🔥"))
    }

    @Test
    fun textAroundAnEmojiIsSearchedAsOneSpacedPhrase() {
        assertEquals(EmojiQuery(listOf("🚀"), "space ship"), split("space 🚀 ship"))
    }

    @Test
    fun anEmojiTheFontCannotDrawIsNotTyped() {
        assertEquals(EmojiQuery(emptyList(), "🔥"), splitEmojiQuery("🔥", canDraw = { false }))
    }

    @Test
    fun aBlankQueryHasNothing() {
        assertEquals(EmojiQuery(emptyList(), ""), split("  "))
    }

    @Test
    fun aKeycapOrFlagAfterAStrayZwjIsStillTyped() {
        assertEquals(
            EmojiQuery(listOf("1️⃣"), "\uD83D\uDC69\u200D"),
            split("\uD83D\uDC69\u200D1️⃣"),
        )
        assertEquals(
            EmojiQuery(listOf("🇨🇦"), "\uD83D\uDC69\u200D"),
            split("\uD83D\uDC69\u200D🇨🇦"),
        )
    }

    @Test
    fun aDigitAfterAStrayZwjIsText() {
        assertEquals(EmojiQuery(emptyList(), "\uD83D\uDC69\u200D1"), split("\uD83D\uDC69\u200D1"))
    }

    @Test
    fun aLoneRegionalIndicatorIsText() {
        assertEquals(EmojiQuery(emptyList(), "\uD83C\uDDE8"), split("\uD83C\uDDE8"))
    }

    @Test
    fun aDigitWithAVariationSelectorButNoKeycapIsText() {
        assertEquals(EmojiQuery(emptyList(), "1\uFE0F"), split("1\uFE0F"))
    }

    @Test
    fun aTrailingZwjLeavesItsClusterAsText() {
        assertEquals(EmojiQuery(listOf("🚀"), "🔥\u200D"), split("🚀🔥\u200D"))
    }

    @Test
    fun aVeryLongPasteSplitsIntoItsDistinctEmojiAndText() {
        val pasted = "cat 🐈 🧑🏽‍🚀 1️⃣ ".repeat(REPEATS)

        val query = split(pasted)

        assertEquals(listOf("🐈", "🧑🏽‍🚀", "1️⃣"), query.typed)
        assertEquals(List(REPEATS) { "cat" }.joinToString(" "), query.text)
    }

    private companion object {
        const val REPEATS = 3_000
    }
}
