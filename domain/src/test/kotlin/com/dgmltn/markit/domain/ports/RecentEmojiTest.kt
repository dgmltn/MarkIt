package com.dgmltn.markit.domain.ports

import kotlin.test.Test
import kotlin.test.assertEquals

class RecentEmojiTest {
    @Test
    fun theNewestEmojiComesFirst() {
        assertEquals(listOf("🔥", "👀"), listOf("👀").withRecent("🔥"))
    }

    @Test
    fun anEmojiAlreadyRecentMovesToTheFront() {
        assertEquals(listOf("👀", "🔥", "🎉"), listOf("🔥", "👀", "🎉").withRecent("👀"))
    }

    @Test
    fun onlyTheSevenNewestAreKept() {
        val full = listOf("1", "2", "3", "4", "5", "6", "7")

        assertEquals(listOf("new", "1", "2", "3", "4", "5", "6"), full.withRecent("new"))
    }

    @Test
    fun theFirstRecentIsAListOfOne() {
        assertEquals(listOf("👍"), emptyList<String>().withRecent("👍"))
    }
}
