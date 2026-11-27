package com.dgmltn.markit.app.sticker

import android.graphics.Paint
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.SheetGrabber
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.model.StickerContent
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList

private const val GRID_COLUMNS = 7

/**
 * The sticker picker over the lower part of the editor. Until [catalog] has loaded only the default
 * grid shows, and search finds nothing. [recent] shows while the search is blank, without any the
 * device font cannot draw.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StickerPickerSheet(
    catalog: EmojiCatalog?,
    recent: ImmutableList<String>,
    onPick: (StickerContent) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var query by rememberSaveable { mutableStateOf("") }
    val font = remember { Paint() }
    val split = remember(query) { splitEmojiQuery(query, font::hasGlyph) }
    val results = remember(catalog, split) { stickerResults(catalog, split) }
    val shownRecent =
        remember(recent, query) {
            if (query.isBlank()) recent.filter(font::hasGlyph).toImmutableList()
            else persistentListOf()
        }
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        modifier = modifier,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        shape = RoundedCornerShape(topStart = 24.dp, topEnd = 24.dp),
        containerColor = Tokens.Panel,
        contentColor = Tokens.Text,
        tonalElevation = 0.dp,
        scrimColor = Color.Transparent,
        dragHandle = { SheetGrabber() },
    ) {
        StickerPickerContent(
            query = query,
            onQueryChange = { query = it },
            typed = split.typed.toImmutableList(),
            recent = shownRecent,
            resultsSection = results.section,
            results = results.glyphs.toImmutableList(),
            nameOf = { catalog?.nameOf(it) ?: it },
            onPick = onPick,
        )
    }
}

/**
 * The search field above one scrolling grid: the [typed] emoji and the [recent] row when there are
 * any, then the [results] under [resultsSection], each under a full-width label.
 */
@Composable
fun StickerPickerContent(
    query: String,
    onQueryChange: (String) -> Unit,
    typed: ImmutableList<String>,
    recent: ImmutableList<String>,
    resultsSection: ResultsSection,
    results: ImmutableList<String>,
    nameOf: (String) -> String,
    onPick: (StickerContent) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pick = { glyph: String -> onPick(StickerContent.Emoji(glyph)) }
    val recentRow = remember(recent) { recent.take(GRID_COLUMNS).toImmutableList() }
    Column(modifier = modifier.fillMaxWidth().height(380.dp).padding(horizontal = 20.dp)) {
        StickerSearchField(query = query, onQueryChange = onQueryChange)
        LazyVerticalGrid(columns = GridCells.Fixed(GRID_COLUMNS), modifier = Modifier.weight(1f)) {
            if (typed.isNotEmpty()) {
                section(R.string.section_from_keyboard, typed, "typed", nameOf, pick)
            }
            if (recentRow.isNotEmpty()) {
                section(R.string.section_recent, recentRow, "recent", nameOf, pick)
            }
            section(
                when (resultsSection) {
                    ResultsSection.Emoji -> R.string.section_emoji
                    ResultsSection.Related -> R.string.section_related
                },
                results,
                "results",
                nameOf,
                pick,
            )
        }
    }
}

/** A full-width [label] and then [glyphs], keyed under [key] so a glyph can be in two sections. */
private fun LazyGridScope.section(
    @StringRes label: Int,
    glyphs: ImmutableList<String>,
    key: String,
    nameOf: (String) -> String,
    onPick: (String) -> Unit,
) {
    item(key = key, span = { GridItemSpan(maxLineSpan) }, contentType = "label") {
        SectionLabel(label)
    }
    items(glyphs, key = { "$key:$it" }, contentType = { "emoji" }) { glyph ->
        EmojiCell(glyph = glyph, name = nameOf(glyph), onClick = { onPick(glyph) })
    }
}

@Composable
private fun SectionLabel(
    @StringRes text: Int,
) {
    Text(
        text = stringResource(text).uppercase(),
        modifier = Modifier.padding(top = 14.dp, bottom = 2.dp),
        color = Tokens.Muted,
        fontSize = 12.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.06.em,
    )
}

@Preview(heightDp = 400)
@Composable
private fun Preview_StickerPickerContent_Defaults() {
    MarkItPreview(padding = 0.dp) {
        StickerPickerContent(
            query = "",
            onQueryChange = {},
            typed = persistentListOf(),
            recent = persistentListOf(),
            resultsSection = ResultsSection.Emoji,
            results = DefaultGlyphs.toImmutableList(),
            nameOf = { it },
            onPick = {},
        )
    }
}

@Preview(heightDp = 400)
@Composable
private fun Preview_StickerPickerContent_Recent() {
    MarkItPreview(padding = 0.dp) {
        StickerPickerContent(
            query = "",
            onQueryChange = {},
            typed = persistentListOf(),
            recent = persistentListOf("🦄", "👍", "🎉", "🔥", "👀", "🤔", "💯"),
            resultsSection = ResultsSection.Emoji,
            results = DefaultGlyphs.toImmutableList(),
            nameOf = { it },
            onPick = {},
        )
    }
}

@Preview(heightDp = 400)
@Composable
private fun Preview_StickerPickerContent_TypedEmoji() {
    MarkItPreview(padding = 0.dp) {
        StickerPickerContent(
            query = "🧑🏽\u200D🚀🪩",
            onQueryChange = {},
            typed = persistentListOf("🧑🏽\u200D🚀", "🪩"),
            recent = persistentListOf(),
            resultsSection = ResultsSection.Related,
            results =
                persistentListOf(
                    "🧑\u200D🚀",
                    "🚀",
                    "🛰️",
                    "🌌",
                    "🪐",
                    "🌙",
                    "⭐",
                    "🛸",
                    "👽",
                    "☄️",
                ),
            nameOf = { it },
            onPick = {},
        )
    }
}

@Preview(heightDp = 400)
@Composable
private fun Preview_StickerPickerContent_TextSearch() {
    MarkItPreview(padding = 0.dp) {
        StickerPickerContent(
            query = "space",
            onQueryChange = {},
            typed = persistentListOf(),
            recent = persistentListOf(),
            resultsSection = ResultsSection.Emoji,
            results = persistentListOf("🧑\u200D🚀", "🚀", "🌌", "🛸"),
            nameOf = { it },
            onPick = {},
        )
    }
}

@Preview(heightDp = 400)
@Composable
private fun Preview_StickerPickerContent_NoResults() {
    MarkItPreview(padding = 0.dp) {
        StickerPickerContent(
            query = "zzz",
            onQueryChange = {},
            typed = persistentListOf(),
            recent = persistentListOf(),
            resultsSection = ResultsSection.Emoji,
            results = persistentListOf(),
            nameOf = { it },
            onPick = {},
        )
    }
}
