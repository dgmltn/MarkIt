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
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Opening, restoring and storing the document. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EditorViewModelTest : EditorViewModelTestBase() {
    @Test
    fun openingAPhotoLoadsAndThenEditsItAtFullSize() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val vm = viewModel(FakeImageSource { gate.await().let { decoded } })

            vm.open(ref)
            runCurrent()
            assertEquals(ScreenState.Loading, vm.state.value)

            gate.complete(Unit)
            runCurrent()
            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(fullSize, editing.editor.imageSize)
            assertEquals(decoded, editing.image)
        }

    @Test
    fun openingAPhotoKeepsItBeforeLoadingIt() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            var keptAtLoad = emptyList<ImageRef>()
            val source = FakeImageSource {
                keptAtLoad = access.kept.toList()
                decoded
            }

            viewModel(source, access = access).open(ref)
            runCurrent()

            assertEquals(listOf(ref), keptAtLoad)
        }

    @Test
    fun theStoredEditsPhotoIsKeptWhileItsReplacementOpens() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm =
                viewModel(FakeImageSource { decoded }, FakeDocumentStore(blank), access = access)

            vm.open(ImageRef("content://other"))
            runCurrent()

            assertEquals(listOf<ImageRef?>(ref), access.keptBesides)
        }

    @Test
    fun anOpenReplacedDuringItsCopyReleasesThatPhoto() =
        runTest(dispatcher) {
            var copyCancelled = false
            val access = FakePhotoAccess { photo ->
                if (photo == ref) {
                    try {
                        awaitCancellation()
                    } finally {
                        copyCancelled = true
                    }
                }
            }
            val vm = viewModel(FakeImageSource { decoded }, access = access)
            vm.open(ref)
            runCurrent()

            vm.open(ImageRef("content://other"))
            runCurrent()

            assertTrue(copyCancelled)
            assertEquals(listOf(ref), access.released)
        }

    @Test
    fun aPhotoThatCannotBeReadIsUnreadable() =
        runTest(dispatcher) {
            val vm = viewModel(FakeImageSource { throw ImageUnreadableException(null) })

            vm.open(ref)
            runCurrent()

            assertEquals(ScreenState.Unreadable(ref), vm.state.value)
        }

    @Test
    fun aPenDragAddsOneMark() =
        runTest(dispatcher) {
            val vm = openedViewModel()

            vm.onIntent(EditorIntent.SelectTool(Tool.Pen))
            vm.onIntent(EditorIntent.DragStart(Point(100f, 100f)))
            vm.onIntent(EditorIntent.DragMove(Point(400f, 300f)))
            vm.onIntent(EditorIntent.DragMove(Point(800f, 600f)))
            vm.onIntent(EditorIntent.DragEnd)

            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(1, editing.editor.document.marks.size)
        }

    @Test
    fun aCommittedEditIsSaved() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val vm = openedViewModel(store)

            vm.onIntent(EditorIntent.SelectTool(Tool.Pen))
            vm.onIntent(EditorIntent.DragStart(Point(100f, 100f)))
            vm.onIntent(EditorIntent.DragMove(Point(800f, 600f)))
            vm.onIntent(EditorIntent.DragEnd)
            runCurrent()

            assertEquals(1, store.load()?.document?.marks?.size)
        }

    @Test
    fun aCropIsSavedWhileTheCropToolIsStillOpenAndRestored() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val vm = openedViewModel(store)

            vm.onIntent(EditorIntent.SelectTool(Tool.Crop))
            vm.onIntent(EditorIntent.CropRotate)
            runCurrent()
            val cropped = vm.editor.history.present
            val restored = viewModel(FakeImageSource { decoded }, store)
            restored.start(incoming = null, freshLaunch = false)
            runCurrent()

            assertEquals(Tool.Crop, vm.editor.tool)
            assertEquals(90f, store.load()?.document?.transform?.rotationDegrees)
            assertEquals(cropped, restored.editor.document)
        }

    @Test
    fun aLauncherStartWithNothingStoredPicksAPhoto() =
        runTest(dispatcher) {
            val vm = viewModel(FakeImageSource { decoded })

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            assertEquals(ScreenState.Picking, vm.state.value)
        }

    @Test
    fun aLauncherStartRestoresTheStoredEditWithFreshHistory() =
        runTest(dispatcher) {
            val stored = blank.copy(marks = listOf(stroke))
            val vm = viewModel(FakeImageSource { decoded }, FakeDocumentStore(stored))

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(stored, editing.editor.document)
            assertFalse(editing.editor.history.canUndo)
            assertTrue(editing.editor.isDirty)
        }

    @Test
    fun aRestoreAfterProcessDeathWhosePhotoIsGoneIsUnreadableAndCleared() =
        runTest(dispatcher) {
            val newRef = ImageRef("content://other")
            val store = FakeDocumentStore(blank.copy(marks = listOf(stroke)))
            val source = FakeImageSource { ref ->
                if (ref == this@EditorViewModelTest.ref) {
                    throw ImageUnreadableException(null, permanent = true)
                }
                decoded.copy(ref = ref)
            }
            val vm = viewModel(source, store)

            vm.start(incoming = null, freshLaunch = false)
            runCurrent()
            assertEquals(ScreenState.Unreadable(ref), vm.state.value)
            assertNull(store.load())

            vm.open(newRef)
            runCurrent()
            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(newRef, editing.editor.document.source)
        }

    @Test
    fun aFreshLaunchWhoseStoredPhotoIsGonePicksAPhotoAndClearsTheStoredEdit() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(blank.copy(marks = listOf(stroke)))
            val vm =
                viewModel(
                    FakeImageSource { throw ImageUnreadableException(null, permanent = true) },
                    store,
                )

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            assertEquals(ScreenState.Picking, vm.state.value)
            assertNull(store.load())
        }

    @Test
    fun anIncomingPhotoReplacesAStoredEditWithNoChanges() =
        runTest(dispatcher) {
            val incoming = ImageRef("content://shared")
            val store = FakeDocumentStore(blank)
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, store)

            vm.start(incoming = incoming, freshLaunch = true)
            runCurrent()

            val editing = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(incoming, editing.editor.document.source)
            assertTrue(editing.editor.document.marks.isEmpty())
            assertEquals(incoming, store.load()?.document?.source)
        }

    @Test
    fun closingClearsTheStoredEdit() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val vm = openedViewModel(store)
            drawStroke(vm)
            runCurrent()

            vm.close()
            runCurrent()

            assertNull(store.load())
        }

    @Test
    fun aSlowFirstSaveDoesNotLetTheNextOneLandFirst() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            var calls = 0
            val openingSave = 1
            val store = FakeDocumentStore(before = { if (calls++ == openingSave) gate.await() })
            val vm = openedViewModel(store)

            drawStroke(vm)
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            assertEquals(1, store.load()?.document?.marks?.size)
        }

    @Test
    fun aCloseFromOneScreenLandsBeforeTheNextScreensSave() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val store = FakeDocumentStore(blank.copy(marks = listOf(stroke)), gateFirst(gate))
            val closing = viewModel(FakeImageSource { decoded }, store)
            val next = viewModel(FakeImageSource { decoded }, store)

            closing.close()
            runCurrent()
            next.open(ref)
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            assertEquals(blank, store.load()?.document)
        }

    @Test
    fun aRestoreAfterAPendingCloseFindsNothing() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val store = FakeDocumentStore(blank.copy(marks = listOf(stroke)), gateFirst(gate))
            val closing = viewModel(FakeImageSource { decoded }, store)
            val next = viewModel(FakeImageSource { decoded }, store)

            closing.close()
            runCurrent()
            next.start(incoming = null, freshLaunch = true)
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            assertEquals(ScreenState.Picking, next.state.value)
        }

    @Test
    fun aStoreThatFailsOnceStillTakesTheNextSave() =
        runTest(dispatcher) {
            var calls = 0
            val store = FakeDocumentStore(before = { if (calls++ == 0) error("Store unavailable") })
            val vm = openedViewModel(store)

            drawStroke(vm)
            runCurrent()

            assertEquals(1, store.load()?.document?.marks?.size)
        }

    @Test
    fun openingAPhotoCancelsAPendingRestore() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val store = FakeDocumentStore(before = gateFirst(gate))
            val vm = viewModel(FakeImageSource { decoded }, store)

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()
            vm.open(ref)
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            assertIs<ScreenState.Editing>(vm.state.value)
        }
}
