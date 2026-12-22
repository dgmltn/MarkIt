package com.dgmltn.markit.app

import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.ExportKind
import com.dgmltn.markit.domain.ports.ExportStamp
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** The exported edit that a fresh launch offers. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EditorViewModelLastEditTest : EditorViewModelTestBase() {
    private val other = ImageRef("content://other")
    private val edited = blank.copy(marks = listOf(stroke))

    @Test
    fun aFreshLaunchAfterSharingToAChosenTargetOffersTheLastEdit() =
        runTest(dispatcher) {
            assertFreshLaunchOffersAfter(EditorIntent.ShareNow, ExportKind.Shared)
        }

    @Test
    fun aFreshLaunchAfterSavingToPhotosOffersTheLastEdit() =
        runTest(dispatcher) {
            assertFreshLaunchOffersAfter(EditorIntent.SaveToPhotos, ExportKind.Saved)
        }

    @Test
    fun aFreshLaunchAfterCopyingOffersTheLastEdit() =
        runTest(dispatcher) {
            assertFreshLaunchOffersAfter(EditorIntent.CopyImage, ExportKind.Copied)
        }

    @Test
    fun keepEditingOpensTheLastEditClean() =
        runTest(dispatcher) {
            val vm = offering(exportedStore())

            vm.keepEditing()

            assertEquals(edited, vm.editor.document)
            assertFalse(vm.editor.isDirty)
        }

    @Test
    fun anExportedEditFromAnEarlierBuildIsOfferedWithNoStamp() =
        runTest(dispatcher) {
            val vm = offering(FakeDocumentStore(edited, exported = true))

            assertNull(assertIs<ScreenState.LastEdit>(vm.state.value).stamp)
        }

    @Test
    fun aFreshLaunchWhoseLastEditIsGonePicksAPhotoAndForgetsIt() =
        runTest(dispatcher) {
            val store = exportedStore()
            val access = FakePhotoAccess()
            val source = FakeImageSource { throw ImageUnreadableException(null, permanent = true) }
            val vm = viewModel(source, store, access = access)

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            assertEquals(ScreenState.Picking, vm.state.value)
            assertNull(store.stored())
            assertEquals(listOf(ref), access.released)
        }

    @Test
    fun aLastEditUnreadableForNowPicksAPhotoAndStaysStored() =
        runTest(dispatcher) {
            val store = exportedStore()
            val access = FakePhotoAccess()
            val vm =
                viewModel(
                    FakeImageSource { throw ImageUnreadableException(IOException("Offline")) },
                    store,
                    access = access,
                )

            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            assertEquals(ScreenState.Picking, vm.state.value)
            assertEquals(edited, store.stored()?.document)
            assertEquals(emptyList(), access.released)
        }

    @Test
    fun aPhotoPickedOverTheLastEditOpensWithoutAskingAndReplacesIt() =
        runTest(dispatcher) {
            val store = exportedStore()
            val access = FakePhotoAccess()
            val vm = offering(store, access)

            vm.open(other)
            runCurrent()

            assertEquals(other, vm.editor.document.source)
            assertEquals(other, store.stored()?.document?.source)
            assertEquals(listOf(ref), access.released)
        }

    @Test
    fun aPhotoThatCannotBeOpenedLeavesTheLastEditStored() =
        runTest(dispatcher) {
            val store = exportedStore()
            val access = FakePhotoAccess()
            val source = FakeImageSource {
                if (it == other) throw ImageUnreadableException(IOException("Offline"))
                decoded.copy(ref = it)
            }
            val vm = viewModel(source, store, access = access)
            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            vm.open(other)
            runCurrent()

            assertEquals(ScreenState.Unreadable(other), vm.state.value)
            assertEquals(edited, store.stored()?.document)
            assertEquals(true, store.stored()?.exported)
            assertEquals(listOf(other), access.released)
        }

    @Test
    fun theLastEditsOwnPhotoFailingToOpenAgainLeavesItStored() =
        runTest(dispatcher) {
            val store = exportedStore()
            val access = FakePhotoAccess()
            var offline = false
            val source = FakeImageSource {
                if (offline) throw ImageUnreadableException(IOException("Offline"))
                decoded.copy(ref = it)
            }
            val vm = viewModel(source, store, access = access)
            vm.start(incoming = null, freshLaunch = true)
            runCurrent()

            offline = true
            vm.open(ref)
            runCurrent()

            assertEquals(ScreenState.Unreadable(ref), vm.state.value)
            assertEquals(edited, store.stored()?.document)
            assertEquals(emptyList(), access.released)
        }

    @Test
    fun aLaunchKeepsOnlyTheStoredEditsPhoto() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()

            offering(exportedStore(), access)

            assertEquals(listOf<ImageRef?>(ref), access.keptOnly)
        }

    @Test
    fun aLaunchWithNothingStoredKeepsNoPhoto() =
        runTest(dispatcher) {
            val access = FakePhotoAccess()

            viewModel(FakeImageSource { decoded }, access = access)
                .start(incoming = null, freshLaunch = true)
            runCurrent()

            assertEquals(listOf<ImageRef?>(null), access.keptOnly)
        }

    @Test
    fun aPickBackedOutOfLeavesTheLastEditOffered() =
        runTest(dispatcher) {
            val vm = offering(exportedStore())

            vm.pickCancelled()
            runCurrent()

            assertIs<ScreenState.LastEdit>(vm.state.value)
        }

    @Test
    fun closingAReopenedLastEditUnchangedKeepsItStored() =
        runTest(dispatcher) {
            val store = exportedStore()
            val access = FakePhotoAccess()
            val vm = offering(store, access)
            vm.keepEditing()

            vm.close()
            runCurrent()

            assertEquals(edited, store.stored()?.document)
            assertEquals(emptyList(), access.released)
        }

    @Test
    fun discardingAChangedLastEditForgetsIt() =
        runTest(dispatcher) {
            val store = exportedStore()
            val access = FakePhotoAccess()
            val vm = offering(store, access)
            vm.keepEditing()
            drawStroke(vm)

            vm.close()
            runCurrent()

            assertNull(store.stored())
            assertEquals(listOf(ref), access.released)
        }

    @Test
    fun sharingSavingAndCopyingEachStoreTheirKindAndTime() =
        runTest(dispatcher) {
            val kinds =
                mapOf(
                    EditorIntent.ShareNow to ExportKind.Shared,
                    EditorIntent.SaveToPhotos to ExportKind.Saved,
                    EditorIntent.CopyImage to ExportKind.Copied,
                )
            for ((action, kind) in kinds) {
                val store = FakeDocumentStore()
                exportedThrough(action, store)

                assertEquals(true, store.stored()?.exported, "$action")
                assertEquals(ExportStamp(kind, now), store.stored()?.stamp, "$action")
            }
        }

    /**
     * Exports an edit through [action], choosing a target when it shares; a fresh launch then
     * offers it, exported as [kind], and keeps it and its photo.
     */
    private fun TestScope.assertFreshLaunchOffersAfter(action: EditorIntent, kind: ExportKind) {
        val store = FakeDocumentStore()
        exportedThrough(action, store)
        val access = FakePhotoAccess()
        val next = viewModel(FakeImageSource { decoded }, store, access = access)

        next.start(incoming = null, freshLaunch = true)
        runCurrent()

        val offered = assertIs<ScreenState.LastEdit>(next.state.value)
        assertEquals(1, offered.edit.editor.document.marks.size)
        assertEquals(ExportStamp(kind, now), offered.stamp)
        assertEquals(offered.edit.editor.document, store.stored()?.document)
        assertEquals(emptyList(), access.released)
    }

    /** Draws on a photo and exports it through [action], choosing a target when it shares. */
    private fun TestScope.exportedThrough(action: EditorIntent, store: FakeDocumentStore) {
        val sharer = FakeSharer()
        val vm = openedViewModel(store, SharePorts(sharer = sharer))
        drawStroke(vm)
        share(vm, action)
        sharer.choose()
        runCurrent()
    }

    private fun exportedStore() =
        FakeDocumentStore(edited, exported = true, stamp = ExportStamp(ExportKind.Shared, now))

    /** A fresh launch over the exported edit in [store], where every photo opens. */
    private fun TestScope.offering(
        store: FakeDocumentStore,
        access: FakePhotoAccess = FakePhotoAccess(),
    ): EditorViewModel {
        val vm = viewModel(FakeImageSource { decoded.copy(ref = it) }, store, access = access)
        vm.start(incoming = null, freshLaunch = true)
        runCurrent()
        assertIs<ScreenState.LastEdit>(vm.state.value)
        return vm
    }
}
