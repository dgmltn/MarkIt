package com.dgmltn.markit.app

import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.Tool
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** The sticker picker's recent emoji. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EditorViewModelRecentsTest : EditorViewModelTestBase() {
    @Test
    fun placingAnEmojiRecordsItAsRecent() =
        runTest(dispatcher) {
            val recents = FakeRecentEmoji()
            val vm = openedViewModel(recents = recents)

            pick(vm, "🔥")
            pick(vm, "👀")

            assertEquals(listOf("👀", "🔥"), recents.glyphs.value)
            assertIs<StickerMark>(vm.editor.history.present.marks.last())
        }

    @Test
    fun theRecentsAreTheStoredOnes() =
        runTest(dispatcher) {
            val recents = FakeRecentEmoji(listOf("🎉"))
            val vm = openedViewModel(recents = recents)
            backgroundScope.launch { vm.recentEmoji.collect {} }
            runCurrent()
            assertEquals(listOf("🎉"), vm.recentEmoji.value)

            pick(vm, "🔥")

            assertEquals(listOf("🔥", "🎉"), vm.recentEmoji.value)
        }

    @Test
    fun aRecentThatCannotBeStoredStillPlacesTheSticker() =
        runTest(dispatcher) {
            val vm = openedViewModel(recents = FakeRecentEmoji(failing = true))

            pick(vm, "🔥")

            assertEquals(
                StickerContent.Emoji("🔥"),
                (vm.editor.history.present.marks.single() as StickerMark).content,
            )
        }

    private fun TestScope.pick(vm: EditorViewModel, glyph: String) {
        vm.onIntent(EditorIntent.SelectTool(Tool.Sticker))
        vm.onIntent(EditorIntent.PlaceSticker(StickerContent.Emoji(glyph), Point(500f, 500f)))
        runCurrent()
    }
}
