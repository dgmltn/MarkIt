package com.dgmltn.markit.domain.ports

import kotlinx.coroutines.flow.Flow

/** The emoji last placed from the sticker picker. They stay on the device. */
interface RecentEmoji {
    /** Most recent first, distinct, at most [MAX_RECENT_EMOJI]. */
    val glyphs: Flow<List<String>>

    suspend fun record(glyph: String)
}

const val MAX_RECENT_EMOJI = 7

/** These recents after [glyph] is placed: it comes first, and the oldest beyond the cap drop. */
fun List<String>.withRecent(glyph: String): List<String> =
    (listOf(glyph) + minus(glyph)).take(MAX_RECENT_EMOJI)
