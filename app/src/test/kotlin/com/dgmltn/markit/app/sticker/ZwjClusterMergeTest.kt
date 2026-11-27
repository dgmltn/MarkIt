package com.dgmltn.markit.app.sticker

import kotlin.test.Test
import kotlin.test.assertEquals

/**
 * ICU before 62 (Android 9 and earlier) ends a grapheme cluster after a ZWJ unless the next
 * character is one of a few old emoji, so these inputs are what that segmenter returns.
 */
class ZwjClusterMergeTest {
    private val startsWithEmoji = { cluster: String -> cluster.codePointAt(0) >= 0x2000 }

    @Test
    fun aClusterEndingInAZwjJoinsTheEmojiAfterIt() {
        assertEquals(
            listOf("👩‍💻", "a"),
            joinZwjClusters(listOf("👩‍", "💻", "a"), startsWithEmoji),
        )
    }

    @Test
    fun aLongSequenceJoinsIntoOne() {
        assertEquals(
            listOf("👨‍👩‍👧"),
            joinZwjClusters(listOf("👨‍", "👩‍", "👧"), startsWithEmoji),
        )
    }

    @Test
    fun aZwjBeforeTextIsLeftAlone() {
        assertEquals(
            listOf("👩‍", "x"),
            joinZwjClusters(listOf("👩‍", "x"), startsWithEmoji),
        )
    }

    @Test
    fun aZwjAtTheEndIsLeftAlone() {
        assertEquals(listOf("a", "👩‍"), joinZwjClusters(listOf("a", "👩‍"), startsWithEmoji))
    }

    @Test
    fun aZwjBeforeAKeycapBaseOrARegionalIndicatorIsLeftAlone() {
        val everything = { _: String -> true }

        assertEquals(listOf("👩‍", "1️⃣"), joinZwjClusters(listOf("👩‍", "1️⃣"), everything))
        assertEquals(listOf("👩‍", "#"), joinZwjClusters(listOf("👩‍", "#"), everything))
        assertEquals(listOf("👩‍", "🇨🇦"), joinZwjClusters(listOf("👩‍", "🇨🇦"), everything))
    }
}
