package com.dgmltn.markit.app.sticker

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertHeightIsAtLeast
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToIndexAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.domain.model.StickerContent
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import org.junit.Rule
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class StickerPickerContentTest {
    @get:Rule val rule = createComposeRule()

    private val picked = mutableListOf<StickerContent>()
    private var query by mutableStateOf("")
    private val names = mapOf("🧑‍🚀" to "astronaut", "🔥" to "fire", "🚀" to "rocket")

    private fun show(
        typed: ImmutableList<String> = persistentListOf(),
        recent: ImmutableList<String> = persistentListOf(),
        section: ResultsSection = ResultsSection.Emoji,
        results: ImmutableList<String> = DefaultGlyphs.toImmutableList(),
    ) {
        rule.setContent {
            MarkItTheme {
                StickerPickerContent(
                    query = query,
                    onQueryChange = { query = it },
                    typed = typed,
                    recent = recent,
                    resultsSection = section,
                    results = results,
                    nameOf = { names[it] ?: it },
                    onPick = { picked += it },
                )
            }
        }
    }

    @Test
    fun aBlankSearchShowsTheRecentRowAboveTheEmoji() {
        show(recent = persistentListOf("🔥", "🦄"))

        rule.onNodeWithText("RECENT").assertExists()
        rule.onNodeWithText("EMOJI").assertExists()
        rule.onAllNodesWithContentDescription("fire").assertCountEquals(2)
        rule.onNodeWithContentDescription("🦄").performClick()
        rule.runOnIdle { assertEquals(listOf<StickerContent>(StickerContent.Emoji("🦄")), picked) }
    }

    @Test
    fun withoutRecentsThereIsNoRecentSection() {
        show()

        rule.onNodeWithText("RECENT").assertDoesNotExist()
        rule.onNodeWithText("EMOJI").assertExists()
    }

    @Test
    fun onlyTypedEmojiShowFromYourKeyboardAndRelated() {
        query = "🧑‍🚀🪩"
        show(
            typed = persistentListOf("🧑‍🚀", "🪩"),
            section = ResultsSection.Related,
            results = persistentListOf("🚀"),
        )

        rule.onNodeWithText("FROM YOUR KEYBOARD").assertExists()
        rule.onNodeWithText("RELATED").assertExists()
        rule.onNodeWithText("EMOJI").assertDoesNotExist()
        rule.onNodeWithContentDescription("rocket").assertExists()
        rule.onNodeWithContentDescription("🪩").assertExists()
        rule.onNodeWithContentDescription("astronaut").performClick()
        rule.runOnIdle {
            assertEquals(listOf<StickerContent>(StickerContent.Emoji("🧑‍🚀")), picked)
        }
    }

    @Test
    fun aTextSearchShowsOnlyItsMatches() {
        query = "rock"
        show(results = persistentListOf("🚀"))

        rule.onNodeWithText("EMOJI").assertExists()
        rule.onNodeWithText("RECENT").assertDoesNotExist()
        rule.onNodeWithText("FROM YOUR KEYBOARD").assertDoesNotExist()
        rule.onAllNodesWithContentDescription("rocket").assertCountEquals(1)
    }

    @Test
    fun clearSearchShowsOnlyWithAQueryAndEmptiesIt() {
        show()
        rule.onNodeWithContentDescription("Clear search").assertDoesNotExist()

        query = "rock"
        rule.onNodeWithContentDescription("Clear search").performClick()

        rule.runOnIdle { assertEquals("", query) }
        rule.onNodeWithContentDescription("Clear search").assertDoesNotExist()
        rule.onAllNodesWithText("rock").assertCountEquals(0)
    }

    @Test
    fun aLongPasteScrollsInOneGridWithTheSearchFieldAndResultsStillReachable() {
        val pasted = (0x1F600 until 0x1F628).map(::glyphOf).toImmutableList()
        val related = (0x1F680 until 0x1F694).map(::glyphOf).toImmutableList()
        query = pasted.joinToString("")
        show(typed = pasted, section = ResultsSection.Related, results = related)
        val grid = rule.onNode(hasScrollToIndexAction()).assertHeightIsAtLeast(150.dp)

        grid.performScrollToNode(hasContentDescription(pasted.last()))
        rule.onNodeWithContentDescription(pasted.last()).assertIsDisplayed()
        grid.performScrollToNode(hasText("RELATED"))
        rule.onNodeWithText("RELATED").assertIsDisplayed()
        grid.performScrollToNode(hasContentDescription(related.last()))
        rule.onNodeWithContentDescription(related.last()).assertIsDisplayed()
        rule.onNode(hasSetTextAction()).assertIsDisplayed()
    }

    private fun glyphOf(codePoint: Int): String = String(Character.toChars(codePoint))
}
