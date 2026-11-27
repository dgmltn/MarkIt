package com.dgmltn.markit.app

import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/**
 * What is left behind when a pick is backed out of, a photo is dropped unopened, or an edit is
 * undone back to its export.
 */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EditorViewModelLeftoverTest : EditorViewModelTestBase() {
    private val other = ImageRef("content://other")
    private val third = ImageRef("content://third")

    @Test
    fun aPickBackedOutOfAfterDiscardingAKeptEditAsksAgainOnTheNextPickAgain() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(blank.copy(marks = listOf(stroke)))
            val source = FakeImageSource {
                if (it == ref) throw ImageUnreadableException(IOException("Offline"))
                decoded.copy(ref = it)
            }
            val vm = viewModel(source, store)
            vm.start(incoming = null, freshLaunch = true)
            runCurrent()
            vm.pickAgain()
            vm.discardForPick()

            vm.pickCancelled()

            assertFalse(vm.pickAgain())
            assertTrue(assertIs<ScreenState.Unreadable>(vm.state.value).askingToPick)
        }

    @Test
    fun aPickBackedOutOfAfterDiscardingUnsavedEditsAsksBeforeTheNextPhoto() =
        runTest(dispatcher) {
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) })
            vm.open(ref)
            runCurrent()
            drawStroke(vm)
            vm.discardForPick()

            vm.pickCancelled()
            vm.open(other)
            runCurrent()

            assertEquals(other, assertIs<ScreenState.Editing>(vm.state.value).incoming)
        }

    @Test
    fun anEditUndoneBackToWhatWasDiscardedAsksBeforeTheNextPhoto() =
        runTest(dispatcher) {
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) })
            vm.open(ref)
            runCurrent()
            drawStroke(vm)
            vm.discardForPick()
            drawStroke(vm)
            vm.onIntent(EditorIntent.Undo)

            vm.open(other)
            runCurrent()

            assertEquals(other, assertIs<ScreenState.Editing>(vm.state.value).incoming)
        }

    @Test
    fun aSecondPhotoHandedOverWhileOneWaitsReleasesTheFirst() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm = openedViewModel(access = access)
            drawStroke(vm)
            vm.receive(other)

            vm.receive(third)

            assertEquals(third, assertIs<ScreenState.Editing>(vm.state.value).incoming)
            assertEquals(listOf(other), access.released)
        }

    @Test
    fun aPhotoPickedWhileAnotherWaitsReleasesTheWaitingOne() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm = openedViewModel(access = access)
            drawStroke(vm)
            vm.receive(other)

            vm.open(third)

            assertEquals(third, assertIs<ScreenState.Editing>(vm.state.value).incoming)
            assertEquals(listOf(other), access.released)
        }

    @Test
    fun aPhotoPickedAfterDiscardingReleasesThePhotoWaitingSince() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm = openedViewModel(access = access)
            drawStroke(vm)
            vm.discardForPick()
            vm.receive(other)

            vm.open(third)
            runCurrent()

            assertEquals(third, vm.editor.document.source)
            assertEquals(listOf(other, ref), access.released)
        }

    @Test
    fun anOpenPhotoHandedOverAgainKeepsItsAccessWhenAnotherReplacesIt() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm = openedViewModel(access = access)
            drawStroke(vm)
            vm.receive(ref)

            vm.receive(other)

            assertEquals(emptyList(), access.released)
        }

    @Test
    fun anOpenReplacedBeforeItsPhotoLoadedReleasesThatPhoto() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val gate = CompletableDeferred<Unit>()
            val vm = gatedViewModel(gate, access)

            vm.open(other)
            runCurrent()
            vm.open(third)
            gate.complete(Unit)
            runCurrent()

            assertEquals(third, vm.editor.document.source)
            assertEquals(listOf(other), access.released)
        }

    @Test
    fun theSamePhotoOpenedAgainDuringItsLoadKeepsItsAccess() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val gate = CompletableDeferred<Unit>()
            val vm = gatedViewModel(gate, access)

            vm.open(other)
            runCurrent()
            vm.open(other)
            gate.complete(Unit)
            runCurrent()

            assertEquals(other, vm.editor.document.source)
            assertEquals(emptyList(), access.released)
        }

    @Test
    fun anEditUndoneBackToItsSaveIsStoredExported() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val vm = openedViewModel(store)
            drawStroke(vm)
            share(vm, EditorIntent.SaveToPhotos)
            vm.onIntent(EditorIntent.DismissSheet)
            drawStroke(vm)

            vm.onIntent(EditorIntent.Undo)
            runCurrent()

            assertFalse(vm.editor.isDirty)
            assertEquals(true, store.stored()?.exported)

            vm.onIntent(EditorIntent.Redo)
            runCurrent()

            assertEquals(false, store.stored()?.exported)
        }

    @Test
    fun aRestoredExportUndoneBackToAfterAnEditIsStoredExported() =
        runTest(dispatcher) {
            val edited = blank.copy(marks = listOf(stroke))
            val store = FakeDocumentStore(edited, exported = true)
            val vm = viewModel(FakeImageSource { decoded }, store)
            vm.start(incoming = null, freshLaunch = false)
            runCurrent()
            drawStroke(vm)

            vm.onIntent(EditorIntent.Undo)
            runCurrent()

            assertEquals(edited, store.stored()?.document)
            assertEquals(true, store.stored()?.exported)
        }

    /** A view model whose first photo load waits for [gate]; every photo opens. */
    private fun TestScope.gatedViewModel(
        gate: CompletableDeferred<Unit>,
        access: FakePhotoAccess,
    ): EditorViewModel {
        val waitOnce = gateFirst(gate)
        val source = FakeImageSource {
            waitOnce()
            decoded.copy(ref = it)
        }
        return viewModel(source, access = access)
    }
}
