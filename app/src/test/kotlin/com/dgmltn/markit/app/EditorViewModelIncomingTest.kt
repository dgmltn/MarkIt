package com.dgmltn.markit.app

import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.Tool
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Photos handed over while the editor runs. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EditorViewModelIncomingTest : EditorViewModelTestBase() {
    @Test
    fun anIncomingPhotoOpensAtOnceOverACleanEdit() =
        runTest(dispatcher) {
            val incoming = ImageRef("content://incoming")
            val store = FakeDocumentStore()
            val vm = openedViewModel(store)

            vm.receive(incoming)
            runCurrent()

            assertEquals(incoming, vm.editor.document.source)
            assertEquals(incoming, store.load()?.document?.source)
        }

    @Test
    fun anIncomingPhotoOverADirtyEditAsksFirstAndDiscardOpensIt() =
        runTest(dispatcher) {
            val incoming = ImageRef("content://incoming")
            val vm = openedViewModel()
            drawStroke(vm)

            vm.receive(incoming)
            runCurrent()
            val asking = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(incoming, asking.incoming)
            assertEquals(ref, asking.editor.document.source)

            vm.acceptIncoming()
            runCurrent()

            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(incoming, editing.editor.document.source)
            assertNull(editing.incoming)
        }

    @Test
    fun theSamePhotoSentAgainOverADirtyEditAsksFirst() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            drawStroke(vm)

            vm.receive(ref)
            runCurrent()

            val asking = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(ref, asking.incoming)
            assertEquals(1, asking.editor.document.marks.size)
        }

    @Test
    fun anIncomingPhotoDuringARestoreAsksOverTheRestoredEdit() =
        runTest(dispatcher) {
            val incoming = ImageRef("content://incoming")
            val stored = blank.copy(marks = listOf(stroke))
            val gate = CompletableDeferred<Unit>()
            val store = FakeDocumentStore(stored, gateFirst(gate))
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, store)

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()
            vm.receive(incoming)
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            val asking = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(stored, asking.editor.document)
            assertEquals(incoming, asking.incoming)
            assertEquals(stored, store.load()?.document)

            vm.acceptIncoming()
            runCurrent()
            assertEquals(incoming, vm.editor.document.source)
            assertEquals(incoming, store.load()?.document?.source)
        }

    @Test
    fun keepEditingAfterARestoreKeepsTheRestoredEdit() =
        runTest(dispatcher) {
            val stored = blank.copy(marks = listOf(stroke))
            val gate = CompletableDeferred<Unit>()
            val store = FakeDocumentStore(stored, gateFirst(gate))
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, store)
            vm.start(incoming = null, freshLaunch = true)
            runCurrent()
            vm.receive(ImageRef("content://incoming"))
            gate.complete(Unit)
            runCurrent()

            vm.dismissIncoming()
            runCurrent()

            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertNull(editing.incoming)
            assertEquals(stored, editing.editor.document)
            assertEquals(stored, store.load()?.document)
        }

    @Test
    fun anIncomingPhotoDuringARestoreOfNothingOpensIt() =
        runTest(dispatcher) {
            val incoming = ImageRef("content://incoming")
            val gate = CompletableDeferred<Unit>()
            val vm =
                viewModel(
                    FakeImageSource { decoded.copy(ref = it) },
                    FakeDocumentStore(before = gateFirst(gate)),
                )
            val seen = mutableListOf<ScreenState>()
            backgroundScope.launch(dispatcher) { vm.state.collect { seen += it } }

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()
            vm.receive(incoming)
            gate.complete(Unit)
            runCurrent()

            assertEquals(incoming, vm.editor.document.source)
            assertFalse(ScreenState.Picking in seen)
        }

    @Test
    fun anIncomingPhotoDuringARestoreOfAGonePhotoOpensIt() =
        runTest(dispatcher) {
            val incoming = ImageRef("content://incoming")
            val gate = CompletableDeferred<Unit>()
            val store = FakeDocumentStore(blank.copy(marks = listOf(stroke)), gateFirst(gate))
            val source = FakeImageSource {
                if (it == ref) throw ImageUnreadableException(null, permanent = true)
                decoded.copy(ref = it)
            }
            val vm = viewModel(source, store)

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()
            vm.receive(incoming)
            gate.complete(Unit)
            runCurrent()

            assertEquals(incoming, vm.editor.document.source)
        }

    @Test
    fun keepEditingDropsTheIncomingPhoto() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            drawStroke(vm)
            vm.receive(ImageRef("content://incoming"))
            runCurrent()

            vm.dismissIncoming()
            runCurrent()

            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertNull(editing.incoming)
            assertEquals(ref, editing.editor.document.source)
            assertEquals(1, editing.editor.document.marks.size)
        }

    @Test
    fun anIncomingPhotoClosesTheShareSheetAndCommitsATextEditFirst() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.onIntent(EditorIntent.SelectTool(Tool.Text))
            vm.onIntent(EditorIntent.Tap(Point(2000f, 1500f)))
            vm.onIntent(EditorIntent.TextChanged("Roof"))

            vm.receive(ImageRef("content://incoming"))
            runCurrent()

            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertNull(editing.editor.editingText)
            assertNull(editing.editor.sheet)
            assertEquals(1, editing.editor.history.present.marks.size)
            assertEquals(ImageRef("content://incoming"), editing.incoming)
        }

    @Test
    fun anIncomingPhotoMidCropDragCommitsTheDragAndAsksFirst() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.onIntent(EditorIntent.SelectTool(Tool.Crop))
            vm.onIntent(EditorIntent.DragStart(Point(0f, 0f)))
            vm.onIntent(EditorIntent.DragMove(Point(1000f, 1000f)))
            val shown = checkNotNull(vm.editor.crop).transform

            vm.receive(ImageRef("content://incoming"))
            runCurrent()

            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(ImageRef("content://incoming"), editing.incoming)
            assertEquals(shown, editing.editor.history.present.transform)
            assertNull(editing.editor.gesture)
        }

    @Test
    fun anIncomingPhotoMidCropPinchCommitsThePinchAndAsksFirst() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            vm.onIntent(EditorIntent.SelectTool(Tool.Crop))
            vm.onIntent(EditorIntent.Pinch(2f, 0f, Point(0f, 0f)))
            val shown = checkNotNull(vm.editor.crop).transform

            vm.receive(ImageRef("content://incoming"))
            runCurrent()

            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(ImageRef("content://incoming"), editing.incoming)
            assertEquals(shown, editing.editor.history.present.transform)
        }

    @Test
    fun anIncomingPhotoWhileUnreadableOpensIt() =
        runTest(dispatcher) {
            val incoming = ImageRef("content://incoming")
            val vm =
                viewModel(
                    FakeImageSource {
                        if (it == ref) throw ImageUnreadableException(null)
                        decoded.copy(ref = it)
                    },
                )
            vm.open(ref)
            runCurrent()

            vm.receive(incoming)
            runCurrent()

            assertEquals(incoming, vm.editor.document.source)
        }

    @Test
    fun ofTwoPhotosHandedOverDuringOneRestoreTheLaterOneOpens() =
        runTest(dispatcher) {
            val first = ImageRef("content://first")
            val second = ImageRef("content://second")
            val gate = CompletableDeferred<Unit>()
            val store = FakeDocumentStore(before = gateFirst(gate))
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, store)
            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            vm.receive(first)
            vm.receive(second)
            gate.complete(Unit)
            runCurrent()

            assertEquals(second, vm.editor.document.source)
        }

    @Test
    fun aPhotoHandedOverAtLaunchSkipsTheLastEdit() =
        runTest(dispatcher) {
            val incoming = ImageRef("content://incoming")
            val loaded = mutableListOf<ImageRef>()
            val store = FakeDocumentStore(blank.copy(marks = listOf(stroke)), exported = true)
            val source = FakeImageSource {
                loaded += it
                decoded.copy(ref = it)
            }
            val vm = viewModel(source, store)

            vm.start(incoming = incoming, freshLaunch = true)
            runCurrent()

            assertEquals(incoming, vm.editor.document.source)
            assertEquals(listOf(incoming), loaded)
        }

    @Test
    fun aPhotoHandedOverOverTheLastEditOpensAtOnce() =
        runTest(dispatcher) {
            val incoming = ImageRef("content://incoming")
            val store = FakeDocumentStore(blank.copy(marks = listOf(stroke)), exported = true)
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, store)
            vm.start(incoming = null, freshLaunch = true)
            runCurrent()
            assertIs<ScreenState.LastEdit>(vm.state.value)

            vm.receive(incoming)
            runCurrent()

            assertEquals(incoming, vm.editor.document.source)
        }

    @Test
    fun aPhotoWaitingOnACleanRestoredEditOpensWithoutAsking() =
        runTest(dispatcher) {
            val incoming = ImageRef("content://incoming")
            val store = FakeDocumentStore(blank.copy(marks = listOf(stroke)), exported = true)
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, store)

            vm.start(incoming = null, freshLaunch = false, waiting = incoming)
            runCurrent()

            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(incoming, editing.editor.document.source)
            assertNull(editing.incoming)
        }
}
