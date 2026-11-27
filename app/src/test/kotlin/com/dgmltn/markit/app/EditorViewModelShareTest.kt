package com.dgmltn.markit.app

import co.touchlab.kermit.LogWriter
import co.touchlab.kermit.Logger
import co.touchlab.kermit.Severity
import co.touchlab.kermit.platformLogWriter
import com.dgmltn.markit.domain.editor.ActionStatus
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.ShareState
import com.dgmltn.markit.domain.editor.Tool
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.ExportFailedException
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import java.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlin.time.Duration.Companion.seconds
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

/** The share sheet's export, share, save and copy. */
@OptIn(ExperimentalCoroutinesApi::class)
internal class EditorViewModelShareTest : EditorViewModelTestBase() {
    @Test
    fun openingShareTwiceOnTheSameDocumentRendersOnce() =
        runTest(dispatcher) {
            val exporter = FakeExporter()
            val vm = openedViewModel(ports = SharePorts(exporter = exporter))
            drawStroke(vm)

            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()
            vm.onIntent(EditorIntent.DismissSheet)
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            assertEquals(1, exporter.rendered.size)
            assertEquals(ActionStatus.Done, vm.editor.share.export)
        }

    @Test
    fun openingShareAgainWhileTheExportRunsRendersOnce() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val exporter = FakeExporter { gate.await().let { _ -> exportedImage(it) } }
            val vm = openedViewModel(ports = SharePorts(exporter = exporter))

            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()
            vm.onIntent(EditorIntent.DismissSheet)
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()
            gate.complete(Unit)
            runCurrent()

            assertEquals(1, exporter.rendered.size)
            assertEquals(ActionStatus.Done, vm.editor.share.export)
        }

    @Test
    fun anEditAfterSharingRendersAgain() =
        runTest(dispatcher) {
            val exporter = FakeExporter()
            val vm = openedViewModel(ports = SharePorts(exporter = exporter))
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()
            vm.onIntent(EditorIntent.DismissSheet)

            drawStroke(vm)
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            assertEquals(listOf(blank, vm.editor.document), exporter.rendered)
            assertEquals(ActionStatus.Done, vm.editor.share.export)
        }

    @Test
    fun anEditDuringTheExportDropsIt() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val exporter = FakeExporter { gate.await().let { _ -> exportedImage(it) } }
            val sharer = FakeSharer()
            val vm = openedViewModel(ports = SharePorts(exporter = exporter, sharer = sharer))
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()
            vm.onIntent(EditorIntent.DismissSheet)

            drawStroke(vm)
            gate.complete(Unit)
            runCurrent()
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            assertEquals(ActionStatus.Done, vm.editor.share.export)
            assertEquals(2, exporter.rendered.size)
            vm.onIntent(EditorIntent.ShareNow)
            sharer.choose()
            runCurrent()
            assertFalse(vm.editor.isDirty)
        }

    @Test
    fun aFailedExportFailsAndRetryRendersAgain() =
        runTest(dispatcher) {
            var fail = true
            val exporter = FakeExporter {
                if (fail) throw ExportFailedException(null)
                exportedImage(it)
            }
            val vm = openedViewModel(ports = SharePorts(exporter = exporter))

            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()
            assertEquals(ActionStatus.Failed, vm.editor.share.export)
            assertFalse(vm.editor.share.sourceUnreadable)

            fail = false
            vm.onIntent(EditorIntent.RetryExport)
            runCurrent()

            assertEquals(ActionStatus.Done, vm.editor.share.export)
            assertEquals(2, exporter.rendered.size)
        }

    @Test
    fun anUnexpectedExportFailureFailsTheExportAndRetryRendersAgain() =
        runTest(dispatcher) {
            var fail = true
            val exporter = FakeExporter {
                if (fail) error("Broken")
                exportedImage(it)
            }
            val vm = openedViewModel(ports = SharePorts(exporter = exporter))

            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()
            assertEquals(ActionStatus.Failed, vm.editor.share.export)
            assertFalse(vm.editor.share.sourceUnreadable)

            fail = false
            vm.onIntent(EditorIntent.RetryExport)
            runCurrent()

            assertEquals(ActionStatus.Done, vm.editor.share.export)
        }

    @Test
    fun anExportCancelledInTheExporterNeitherFailsNorLogsAFailure() =
        runTest(dispatcher) {
            val logs = RecordingLogWriter()
            Logger.setLogWriters(logs)
            try {
                val exporter = FakeExporter { throw CancellationException("Stopped") }
                val vm = openedViewModel(ports = SharePorts(exporter = exporter))

                vm.onIntent(EditorIntent.OpenShare)
                runCurrent()

                assertEquals(ActionStatus.Working, vm.editor.share.export)
                assertEquals(emptyList(), logs.failures)
            } finally {
                Logger.setLogWriters(platformLogWriter())
            }
        }

    @Test
    fun aPhotoGoneAtExportFailsTheExport() =
        runTest(dispatcher) {
            val exporter = FakeExporter { throw ImageUnreadableException(null, permanent = true) }
            val vm = openedViewModel(ports = SharePorts(exporter = exporter))

            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            assertEquals(ActionStatus.Failed, vm.editor.share.export)
            assertTrue(vm.editor.share.sourceUnreadable)
        }

    @Test
    fun aPhotoUnreadableForNowAtExportKeepsRetry() =
        runTest(dispatcher) {
            val exporter = FakeExporter { throw ImageUnreadableException(IOException("Offline")) }
            val vm = openedViewModel(ports = SharePorts(exporter = exporter))

            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            assertEquals(ActionStatus.Failed, vm.editor.share.export)
            assertFalse(vm.editor.share.sourceUnreadable)
        }

    @Test
    fun savingTwiceSavesOnce() =
        runTest(dispatcher) {
            val saver = FakeSaver()
            val vm = openedViewModel(ports = SharePorts(saver = saver))
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            vm.onIntent(EditorIntent.SaveToPhotos)
            vm.onIntent(EditorIntent.SaveToPhotos)
            runCurrent()
            advanceTimeBy(3.seconds)
            vm.onIntent(EditorIntent.SaveToPhotos)
            runCurrent()

            assertEquals(1, saver.saved.size)
            assertEquals(ActionStatus.Done, vm.editor.share.save)
        }

    @Test
    fun anEditAfterSavingSavesAgain() =
        runTest(dispatcher) {
            val saver = FakeSaver()
            val vm = openedViewModel(ports = SharePorts(saver = saver))
            share(vm, EditorIntent.SaveToPhotos)
            vm.onIntent(EditorIntent.DismissSheet)

            drawStroke(vm)
            share(vm, EditorIntent.SaveToPhotos)

            assertEquals(2, saver.saved.size)
        }

    @Test
    fun aSuccessfulSaveMakesTheDocumentCleanAndShowsSavedForTwoSeconds() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            drawStroke(vm)
            assertTrue(vm.editor.isDirty)

            share(vm, EditorIntent.SaveToPhotos)

            assertFalse(vm.editor.isDirty)
            assertEquals(ActionStatus.Done, vm.editor.share.save)
            advanceTimeBy(1.9.seconds)
            assertEquals(ActionStatus.Done, vm.editor.share.save)
            advanceTimeBy(0.2.seconds)
            assertEquals(ActionStatus.Idle, vm.editor.share.save)
        }

    @Test
    fun aFailedSaveFailsAndLeavesTheDocumentDirty() =
        runTest(dispatcher) {
            val vm =
                openedViewModel(ports = SharePorts(saver = FakeSaver { throw IOException("Full") }))
            drawStroke(vm)

            share(vm, EditorIntent.SaveToPhotos)

            assertEquals(ActionStatus.Failed, vm.editor.share.save)
            assertTrue(vm.editor.isDirty)
        }

    @Test
    fun sharingSendsTheExportAndAPickedTargetMakesTheDocumentClean() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val sharer = FakeSharer()
            val vm = openedViewModel(store, SharePorts(sharer = sharer))
            drawStroke(vm)

            share(vm, EditorIntent.ShareNow)

            assertEquals(listOf(exportedImage(vm.editor.document)), sharer.shared)
            assertTrue(vm.editor.isDirty)

            sharer.choose()
            runCurrent()

            assertFalse(vm.editor.isDirty)
            assertEquals(true, store.stored()?.exported)
        }

    @Test
    fun backingOutOfTheSystemShareSheetLeavesTheDocumentDirty() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val vm = openedViewModel(store)
            drawStroke(vm)

            share(vm, EditorIntent.ShareNow)
            vm.onIntent(EditorIntent.DismissSheet)
            runCurrent()

            assertTrue(vm.editor.isDirty)
            assertEquals(false, store.stored()?.exported)
        }

    @Test
    fun aShareTargetChosenWithNoSystemShareSheetOpenedLeavesTheDocumentDirty() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val sharer = FakeSharer()
            val vm = openedViewModel(store, SharePorts(sharer = sharer))
            drawStroke(vm)
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            sharer.choose()
            runCurrent()

            assertTrue(vm.editor.isDirty)
            assertEquals(false, store.stored()?.exported)
        }

    @Test
    fun aShareTargetChosenAfterAnEditLeavesTheEditDirty() =
        runTest(dispatcher) {
            val store = FakeDocumentStore()
            val sharer = FakeSharer()
            val vm = openedViewModel(store, SharePorts(sharer = sharer))
            drawStroke(vm)
            share(vm, EditorIntent.ShareNow)
            vm.onIntent(EditorIntent.DismissSheet)
            drawStroke(vm)
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            sharer.choose()
            runCurrent()

            assertTrue(vm.editor.isDirty)
            assertEquals(false, store.stored()?.exported)
        }

    @Test
    fun copyingPutsTheExportOnTheClipboardAndShowsCopiedForTwoSeconds() =
        runTest(dispatcher) {
            val clipboard = FakeClipboard()
            val vm = openedViewModel(ports = SharePorts(clipboard = clipboard))
            drawStroke(vm)

            share(vm, EditorIntent.CopyImage)

            assertEquals(listOf(exportedImage(vm.editor.document)), clipboard.copied)
            assertEquals(ActionStatus.Done, vm.editor.share.copy)
            assertFalse(vm.editor.isDirty)
            advanceTimeBy(2.1.seconds)
            assertEquals(ActionStatus.Idle, vm.editor.share.copy)
        }

    @Test
    fun saveCopyAndShareWaitForTheExport() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            val saver = FakeSaver()
            val sharer = FakeSharer()
            val clipboard = FakeClipboard()
            val vm =
                openedViewModel(
                    ports =
                        SharePorts(
                            exporter = FakeExporter { gate.await().let { _ -> exportedImage(it) } },
                            saver = saver,
                            sharer = sharer,
                            clipboard = clipboard,
                        ),
                )
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            vm.onIntent(EditorIntent.SaveToPhotos)
            vm.onIntent(EditorIntent.CopyImage)
            vm.onIntent(EditorIntent.ShareNow)
            runCurrent()

            assertTrue(saver.saved.isEmpty())
            assertTrue(sharer.shared.isEmpty())
            assertTrue(clipboard.copied.isEmpty())
        }

    @Test
    fun sharingDuringATextEditCommitsTheTextAndExportsIt() =
        runTest(dispatcher) {
            val exporter = FakeExporter()
            val vm = openedViewModel(ports = SharePorts(exporter = exporter))
            vm.onIntent(EditorIntent.SelectTool(Tool.Text))
            vm.onIntent(EditorIntent.Tap(Point(2000f, 1500f)))
            vm.onIntent(EditorIntent.TextChanged("Roof"))

            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            assertEquals(listOf(vm.editor.document), exporter.rendered)
            assertEquals(1, vm.editor.document.marks.size)
            assertEquals(ActionStatus.Done, vm.editor.share.export)
        }

    @Test
    fun anExportOfThePreviousPhotoCannotFinishTheNextOnesExport() =
        runTest(dispatcher) {
            val gate = CompletableDeferred<Unit>()
            var renders = 0
            val exporter = FakeExporter {
                if (renders++ == 0) gate.await()
                exportedImage(it)
            }
            val sharer = FakeSharer()
            val vm = openedViewModel(ports = SharePorts(exporter = exporter, sharer = sharer))
            vm.onIntent(EditorIntent.OpenShare)
            runCurrent()

            vm.receive(ImageRef("content://incoming"))
            runCurrent()
            vm.onIntent(EditorIntent.OpenShare)
            gate.complete(Unit)
            runCurrent()

            assertEquals(ActionStatus.Done, vm.editor.share.export)
            vm.onIntent(EditorIntent.ShareNow)
            assertEquals(ImageRef("content://incoming"), exporter.rendered.last().source)
            assertEquals(listOf(exportedImage(exporter.rendered.last())), sharer.shared)
        }

    @Test
    fun saveAndCopyWithNoMatchingExportFail() =
        runTest(dispatcher) {
            val vm = openedViewModel()
            val stale =
                vm.editor.copy(
                    share = ShareState(export = ActionStatus.Done, save = ActionStatus.Working),
                )
            val sent = mutableListOf<EditorIntent>()
            val reporting =
                ShareActions(
                    FakeExporter(),
                    FakeSaver(),
                    FakeSharer(),
                    FakeClipboard(),
                    backgroundScope,
                ) {
                    sent += it
                }

            reporting.onReduced(EditorIntent.SaveToPhotos, stale)
            reporting.onReduced(
                EditorIntent.CopyImage,
                stale.copy(share = stale.share.copy(copy = ActionStatus.Working)),
            )

            assertEquals(
                listOf<EditorIntent>(
                    EditorIntent.SaveFinished(false),
                    EditorIntent.CopyFinished(false),
                ),
                sent,
            )
        }
}

/** Keeps every warning or error logged. */
private class RecordingLogWriter : LogWriter() {
    val failures = mutableListOf<String>()

    override fun log(severity: Severity, message: String, tag: String, throwable: Throwable?) {
        if (severity >= Severity.Warn) failures += "$tag: $message"
    }
}
