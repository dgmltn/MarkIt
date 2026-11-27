package com.dgmltn.markit.app

import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** Which stored edit a launch brings back, and what is forgotten with it. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EditorViewModelRestoreTest : EditorViewModelTestBase() {
    private val other = ImageRef("content://other")
    private val edited = blank.copy(marks = listOf(stroke))

    @Test
    fun aFreshLaunchAfterSharingToAChosenTargetPicksAPhotoAndForgetsTheEdit() =
        runTest(dispatcher) { assertFreshLaunchPicksAfter(EditorIntent.ShareNow) }

    @Test
    fun aFreshLaunchAfterACancelledShareRestoresTheEdit() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val vm = openedViewModel(store)
            drawStroke(vm)
            share(vm, EditorIntent.ShareNow)

            val restored = launched(store, freshLaunch = true)

            assertEquals(1, restored.editor.document.marks.size)
            assertTrue(restored.editor.isDirty)
        }

    @Test
    fun aShareTargetChosenWithNoShareSheetOpenedDoesNotMarkItExported() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val sharer = FakeSharer()
            val vm = openedViewModel(store, SharePorts(sharer = sharer))
            drawStroke(vm)
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            sharer.choose()
            runCurrent()

            assertEquals(false, store.stored()?.exported)
        }

    @Test
    fun aShareTargetChosenAfterTheDocumentChangedDoesNotMarkItExported() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val sharer = FakeSharer()
            val vm = openedViewModel(store, SharePorts(sharer = sharer))
            drawStroke(vm)
            share(vm, EditorIntent.ShareNow)
            vm.onIntent(EditorIntent.DismissSheet)
            drawStroke(vm)

            sharer.choose()
            runCurrent()

            assertEquals(false, store.stored()?.exported)
        }

    @Test
    fun aFreshLaunchAfterSavingToPhotosPicksAPhotoAndForgetsTheEdit() =
        runTest(dispatcher) { assertFreshLaunchPicksAfter(EditorIntent.SaveToPhotos) }

    @Test
    fun aFreshLaunchAfterCopyingPicksAPhotoAndForgetsTheEdit() =
        runTest(dispatcher) { assertFreshLaunchPicksAfter(EditorIntent.CopyImage) }

    @Test
    fun aFreshLaunchRestoresAnEditChangedSinceItsExport() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val vm = openedViewModel(store)
            drawStroke(vm)
            share(vm, EditorIntent.SaveToPhotos)
            vm.onIntent(EditorIntent.DismissSheet)
            drawStroke(vm)
            runCurrent()

            val restored = launched(store, freshLaunch = true)

            assertEquals(2, restored.editor.document.marks.size)
            assertTrue(restored.editor.isDirty)
        }

    @Test
    fun aFreshLaunchRestoresAnEditWhoseSaveFailed() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val ports = SharePorts(saver = FakeSaver { throw IOException("Full") })
            val vm = openedViewModel(store, ports)
            drawStroke(vm)
            share(vm, EditorIntent.SaveToPhotos)

            val restored = launched(store, freshLaunch = true)

            assertEquals(1, restored.editor.document.marks.size)
        }

    @Test
    fun aRestoreAfterProcessDeathBringsBackAnExportedEditClean() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited, exported = true)

            val restored = launched(store, freshLaunch = false)

            assertEquals(edited, restored.editor.document)
            assertFalse(restored.editor.isDirty)
        }

    @Test
    fun aRestoreAfterProcessDeathBringsBackAnUnexportedEditDirty() =
        runTest(dispatcher) {
            val restored = launched(FakeDocumentStore(edited), freshLaunch = false)

            assertEquals(edited, restored.editor.document)
            assertTrue(restored.editor.isDirty)
        }

    @Test
    fun anEditAfterARestoredExportIsNoLongerExported() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited, exported = true)
            val restored = launched(store, freshLaunch = false)

            drawStroke(restored)
            runCurrent()

            assertEquals(false, store.stored()?.exported)
            assertTrue(restored.editor.isDirty)
        }

    @Test
    fun aFailedOpenAfterDiscardingAnEditForgetsTheEdit() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val access = FakePhotoAccess()
            val source = FakeImageSource {
                if (it == other) throw ImageUnreadableException(null)
                decoded.copy(ref = it)
            }
            val vm = viewModel(source, store, access = access)
            vm.open(ref)
            runCurrent()
            drawStroke(vm)
            vm.receive(other)
            vm.acceptIncoming()
            runCurrent()

            assertEquals(ScreenState.Unreadable(other), vm.state.value)
            assertNull(store.load())
            assertEquals(listOf(ref, other), access.released)
        }

    @Test
    fun aTransientFailureOnAFreshLaunchKeepsTheEditAndIsUnreadable() =
        runTest(dispatcher) { assertTransientFailureKeepsTheEdit(freshLaunch = true) }

    @Test
    fun aTransientFailureAfterProcessDeathKeepsTheEditAndIsUnreadable() =
        runTest(dispatcher) { assertTransientFailureKeepsTheEdit(freshLaunch = false) }

    @Test
    fun aPermanentFailureReleasesThePhotosAccess() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val source = FakeImageSource { throw ImageUnreadableException(null, permanent = true) }
            val vm = viewModel(source, FakeDocumentStore(edited), access = access)

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            assertEquals(listOf(ref), access.released)
        }

    @Test
    fun closingReleasesThePhotosAccess() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm = openedViewModel(access = access)

            vm.close()

            assertEquals(listOf(ref), access.released)
        }

    @Test
    fun openingAnotherPhotoReleasesOnlyThePreviousOne() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, access = access)
            vm.open(ref)
            runCurrent()

            vm.open(other)
            runCurrent()

            assertEquals(listOf(ref), access.released)
        }

    @Test
    fun reopeningTheSamePhotoKeepsItsAccess() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm = openedViewModel(access = access)

            vm.open(ref)
            runCurrent()

            assertEquals(emptyList(), access.released)
        }

    @Test
    fun aPhotoHandedOverOnAFreshLaunchAsksBeforeReplacingAnUnexportedEdit() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited)
            val access = FakePhotoAccess()
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, store, access = access)

            vm.start(incoming = other, freshLaunch = true)
            runCurrent()

            val asking = assertIs<ScreenState.Editing>(vm.state.value)
            assertEquals(edited, asking.editor.document)
            assertEquals(other, asking.incoming)
            assertEquals(edited, store.stored()?.document)
            assertEquals(emptyList(), access.released)
        }

    @Test
    fun aPhotoHandedOverOnAFreshLaunchOpensAtOnceOverAnExportedEdit() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm =
                viewModel(
                    FakeImageSource { decoded.copy(ref = it) },
                    FakeDocumentStore(edited, exported = true),
                    access = access,
                )

            vm.start(incoming = other, freshLaunch = true)
            runCurrent()

            assertEquals(other, vm.editor.document.source)
            assertEquals(listOf(ref), access.released)
        }

    @Test
    fun anUnreadablePhotoHandedOverOnAFreshLaunchForgetsTheEditOnlyOnceDiscarded() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited)
            val source = FakeImageSource {
                if (it == other) throw ImageUnreadableException(null, permanent = true)
                decoded.copy(ref = it)
            }
            val vm = viewModel(source, store)

            vm.start(incoming = other, freshLaunch = true)
            runCurrent()
            assertEquals(other, assertIs<ScreenState.Editing>(vm.state.value).incoming)
            assertEquals(edited, store.stored()?.document)

            vm.acceptIncoming()
            runCurrent()

            assertEquals(ScreenState.Unreadable(other), vm.state.value)
            assertNull(store.stored())
        }

    @Test
    fun aPhotoWaitingAfterATransientRestoreFailureAsksBeforeReplacingTheEdit() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited)
            val access = FakePhotoAccess()
            val vm = viewModel(transientlyUnreadableStoredPhoto(), store, access = access)

            vm.start(incoming = null, freshLaunch = false, waiting = other)
            runCurrent()
            assertEquals(
                ScreenState.Unreadable(ref, keepsEdit = true, incoming = other),
                vm.state.value,
            )
            assertEquals(edited, store.stored()?.document)

            vm.dismissIncoming()

            assertEquals(ScreenState.Unreadable(ref, keepsEdit = true), vm.state.value)
            assertEquals(edited, store.stored()?.document)
            assertEquals(listOf(other), access.released)
        }

    @Test
    fun discardingAnUnreadableEditForAWaitingPhotoOpensIt() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited)
            val access = FakePhotoAccess()
            val vm = viewModel(transientlyUnreadableStoredPhoto(), store, access = access)
            vm.start(incoming = null, freshLaunch = false, waiting = other)
            runCurrent()

            vm.acceptIncoming()
            runCurrent()

            assertEquals(other, vm.editor.document.source)
            assertEquals(other, store.stored()?.document?.source)
            assertEquals(listOf(ref), access.released)
        }

    @Test
    fun aPhotoHandedOverWhileAKeptEditIsUnreadableAsksFirst() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited)
            val vm = viewModel(transientlyUnreadableStoredPhoto(), store)
            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            vm.receive(other)
            runCurrent()

            assertEquals(
                ScreenState.Unreadable(ref, keepsEdit = true, incoming = other),
                vm.state.value,
            )
            assertEquals(edited, store.stored()?.document)
            assertEquals(other, vm.waitingIncoming)
        }

    @Test
    fun aPhotoPickedOverAKeptEditWithoutDiscardingAsksFirst() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited)
            val vm = keptUnreadable(store)

            vm.open(other)
            runCurrent()

            assertEquals(
                ScreenState.Unreadable(ref, keepsEdit = true, incoming = other),
                vm.state.value,
            )
            assertEquals(edited, store.stored()?.document)
        }

    @Test
    fun pickAgainOverAKeptEditAsksAndKeepEditingKeepsIt() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited)
            val vm = keptUnreadable(store)

            assertFalse(vm.pickAgain())
            assertEquals(
                ScreenState.Unreadable(ref, keepsEdit = true, askingToPick = true),
                vm.state.value,
            )

            vm.dismissIncoming()
            runCurrent()

            assertEquals(ScreenState.Unreadable(ref, keepsEdit = true), vm.state.value)
            assertEquals(edited, store.stored()?.document)
        }

    @Test
    fun discardingAKeptEditForAPickKeepsItUntilAnotherPhotoOpens() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited)
            val vm = keptUnreadable(store)
            vm.pickAgain()

            vm.discardForPick()
            runCurrent()
            assertEquals(ScreenState.Unreadable(ref, keepsEdit = true), vm.state.value)
            assertEquals(edited, store.stored()?.document)

            vm.open(other)
            runCurrent()

            assertEquals(other, vm.editor.document.source)
            assertEquals(other, store.stored()?.document?.source)
        }

    @Test
    fun aDiscardedKeptEditIsForgottenWhenThePickedPhotoCannotBeOpenedEither() =
        runTest(dispatcher) {
            val store = FakeDocumentStore(edited)
            val source = FakeImageSource { throw ImageUnreadableException(IOException("Offline")) }
            val vm = viewModel(source, store)
            vm.start(incoming = null, freshLaunch = true)
            runCurrent()
            vm.pickAgain()
            vm.discardForPick()

            vm.open(other)
            runCurrent()

            assertEquals(ScreenState.Unreadable(other), vm.state.value)
            assertNull(store.stored())
        }

    @Test
    fun pickAgainWithNoKeptEditPicksAtOnce() =
        runTest(dispatcher) {
            val vm = viewModel(FakeImageSource { throw ImageUnreadableException(null) })
            vm.open(ref)
            runCurrent()

            assertTrue(vm.pickAgain())
            assertEquals(ScreenState.Unreadable(ref), vm.state.value)
        }

    @Test
    fun aPhotoPickedOverUnsavedEditsWithoutDiscardingAsksFirst() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, store)
            vm.open(ref)
            runCurrent()
            drawStroke(vm)

            vm.open(other)
            runCurrent()

            assertEquals(other, assertIs<ScreenState.Editing>(vm.state.value).incoming)
            assertEquals(1, store.stored()?.document?.marks?.size)
        }

    @Test
    fun aPhotoPickedAfterDiscardingUnsavedEditsOpens() =
        runTest(dispatcher) {
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) })
            vm.open(ref)
            runCurrent()
            drawStroke(vm)

            vm.discardForPick()
            vm.open(other)
            runCurrent()

            assertEquals(other, vm.editor.document.source)
        }

    @Test
    fun discardingForAPickCoversOnlyTheEditAsItWasThen() =
        runTest(dispatcher) {
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) })
            vm.open(ref)
            runCurrent()
            drawStroke(vm)
            vm.discardForPick()
            drawStroke(vm)

            vm.open(other)
            runCurrent()

            assertEquals(other, assertIs<ScreenState.Editing>(vm.state.value).incoming)
        }

    @Test
    fun closingReleasesAWaitingIncomingPhotoToo() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm = openedViewModel(access = access)
            drawStroke(vm)
            vm.receive(other)

            vm.close()

            assertEquals(listOf(ref, other), access.released)
        }

    @Test
    fun keepingEditingReleasesTheIncomingPhoto() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm = openedViewModel(access = access)
            drawStroke(vm)
            vm.receive(other)

            vm.dismissIncoming()

            assertEquals(listOf(other), access.released)
        }

    @Test
    fun keepingEditingWhenTheSamePhotoWasSentAgainKeepsItsAccess() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()
            val vm = openedViewModel(access = access)
            drawStroke(vm)
            vm.receive(ref)

            vm.dismissIncoming()

            assertEquals(emptyList(), access.released)
        }

    @Test
    fun anIncomingPhotoWaitingAtProcessDeathAsksAgainAfterTheRestore() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, store)
            vm.open(ref)
            runCurrent()
            drawStroke(vm)
            vm.receive(other)
            val waiting = vm.waitingIncoming
            runCurrent()

            val recreated = viewModel(FakeImageSource { decoded.copy(ref = it) }, store)
            recreated.start(incoming = null, freshLaunch = false, waiting = waiting)
            runCurrent()

            val asking = assertIs<ScreenState.Editing>(recreated.state.value)
            assertEquals(1, asking.editor.document.marks.size)
            assertEquals(other, asking.incoming)
        }

    /**
     * Exports an edit through [action], choosing a target when it shares; a fresh launch then picks
     * and releases the photo.
     */
    private fun TestScope.assertFreshLaunchPicksAfter(action: EditorIntent) {
        val store = FakeDocumentStore()
        val sharer = FakeSharer()
        val vm = openedViewModel(store, SharePorts(sharer = sharer))
        drawStroke(vm)
        share(vm, action)
        sharer.choose()
        runCurrent()
        val access = FakePhotoAccess()
        val next = viewModel(FakeImageSource { decoded }, store, access = access)

        next.start(incoming = null, freshLaunch = true)
        runCurrent()

        assertEquals(ScreenState.Picking, next.state.value)
        assertEquals(listOf(ref), access.released)
        assertNull(store.stored())
    }

    private fun TestScope.assertTransientFailureKeepsTheEdit(freshLaunch: Boolean) {
        val store = FakeDocumentStore(edited)
        val access = FakePhotoAccess()
        val source = FakeImageSource { throw ImageUnreadableException(IOException("Offline")) }
        val vm = viewModel(source, store, access = access)

        vm.start(incoming = null, freshLaunch = freshLaunch)
        runCurrent()

        assertEquals(ScreenState.Unreadable(ref, keepsEdit = true), vm.state.value)
        assertEquals(edited, store.stored()?.document)
        assertEquals(emptyList(), access.released)
    }

    /** A view model showing the stored edit of [edited] as unreadable for now, and kept. */
    private fun TestScope.keptUnreadable(store: FakeDocumentStore): EditorViewModel {
        val vm = viewModel(transientlyUnreadableStoredPhoto(), store)
        vm.start(incoming = null, freshLaunch = true)
        runCurrent()
        return vm
    }

    /** The stored edit's photo fails to read for now; every other photo opens. */
    private fun transientlyUnreadableStoredPhoto() = FakeImageSource {
        if (it == ref) throw ImageUnreadableException(IOException("Offline"))
        decoded.copy(ref = it)
    }

    private fun TestScope.launched(
        store: FakeDocumentStore,
        freshLaunch: Boolean,
    ): EditorViewModel {
        val vm = viewModel(FakeImageSource { decoded }, store)
        vm.start(incoming = null, freshLaunch = freshLaunch)
        runCurrent()
        return vm
    }
}
