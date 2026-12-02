package com.dgmltn.markit.app

import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.Hint
import com.dgmltn.markit.domain.editor.Tool
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
internal class EditorViewModelSwatchesTest : EditorViewModelTestBase() {
    private val teal = ArgbColor(0xFF008080.toInt())

    @Test
    fun aReplacedSwatchIsStoredAndShown() =
        runTest(dispatcher) {
            val swatches = FakeSwatchColors()
            val vm = openedViewModel(swatches = swatches)
            backgroundScope.launch { vm.swatches.colors.collect {} }

            vm.swatches.replace(3, teal)
            runCurrent()

            assertEquals(teal, swatches.colors.value[3])
            assertEquals(teal, vm.swatches.colors.value[3])
        }

    @Test
    fun aSwatchThatCannotBeStoredChangesNothing() =
        runTest(dispatcher) {
            val vm = openedViewModel(swatches = FakeSwatchColors(failing = true))
            backgroundScope.launch { vm.swatches.colors.collect {} }

            vm.swatches.replace(3, teal)
            runCurrent()

            assertEquals(DEFAULT_SWATCHES, vm.swatches.colors.value)
        }

    @Test
    fun theHintShowsWithTheFirstColourToolAndNeverAgain() =
        runTest(dispatcher) {
            val swatches = FakeSwatchColors(seen = false)
            val vm = openedViewModel(swatches = swatches)
            assertNull(vm.editor.hint)

            vm.onIntent(EditorIntent.SelectTool(Tool.Pen))
            runCurrent()
            assertEquals(Hint.Swatches, vm.editor.hint)
            assertTrue(swatches.hintSeen.value)

            vm.onIntent(EditorIntent.DragStart(Point(1f, 1f)))
            vm.onIntent(EditorIntent.DragCancel)
            vm.onIntent(EditorIntent.SelectTool(Tool.Arrow))
            runCurrent()
            assertNull(vm.editor.hint)
        }

    @Test
    fun aHintAlreadySeenDoesNotShow() =
        runTest(dispatcher) {
            val vm = openedViewModel()

            vm.onIntent(EditorIntent.SelectTool(Tool.Pen))
            runCurrent()

            assertNull(vm.editor.hint)
        }

    @Test
    fun theHintShowsOnceEvenWhenItCannotBeStored() =
        runTest(dispatcher) {
            val vm = openedViewModel(swatches = FakeSwatchColors(seen = false, failing = true))

            vm.onIntent(EditorIntent.SelectTool(Tool.Text))
            runCurrent()
            assertEquals(Hint.Swatches, vm.editor.hint)

            vm.onIntent(EditorIntent.SelectTool(Tool.Pen))
            runCurrent()
            assertNull(vm.editor.hint)
        }

    private val EditorViewModel.penColor
        get() = editor.styles.getValue(Tool.Pen).color

    @Test
    fun aPhotoOpensWithThePenInTheStoredColour() =
        runTest(dispatcher) {
            val swatches = FakeSwatchColors().apply { replace(3, teal) }

            assertEquals(teal, openedViewModel(swatches = swatches).penColor)
        }

    @Test
    fun aRestoredEditOpensWithThePenInTheStoredColour() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            drawStroke(openedViewModel(store))
            runCurrent()
            val swatches = FakeSwatchColors().apply { replace(3, teal) }
            val vm = viewModel(FakeImageSource { decoded }, store, swatches = swatches)

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            assertEquals(teal, vm.penColor)
        }

    @Test
    fun replacingThePensColourChangesItAtOnce() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            backgroundScope.launch { vm.swatches.colors.collect {} }
            runCurrent()

            vm.swatches.replace(3, teal)
            runCurrent()

            assertEquals(teal, vm.penColor)
        }
}
