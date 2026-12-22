package com.dgmltn.markit.app

import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.DocumentStore
import com.dgmltn.markit.domain.ports.ExportKind
import com.dgmltn.markit.domain.ports.ExportStamp
import com.dgmltn.markit.domain.ports.StoredEdit
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest

@OptIn(ExperimentalCoroutinesApi::class)
class DocumentWriterTest {
    private val first = document("content://first")
    private val second = document("content://second")

    private val stamp = ExportStamp(ExportKind.Shared, Instant.parse("2026-12-21T12:00:00Z"))

    @Test
    fun aSlowFirstSaveStillLandsBeforeTheNextOne() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = RecordingStore(onSave = { if (it == first) gate.await() })
        val writer = writer(store)

        writer.save(first)
        runCurrent()
        writer.save(second)
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(second, store.stored)
    }

    @Test
    fun aClearThenASaveLandInThatOrder() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = RecordingStore(stored = first, onClear = { gate.await() })
        val writer = writer(store)

        writer.clear()
        runCurrent()
        writer.save(second)
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertEquals(second, store.stored)
    }

    @Test
    fun aLoadAfterAPendingClearSeesNothing() = runTest {
        val gate = CompletableDeferred<Unit>()
        val store = RecordingStore(stored = first, onClear = { gate.await() })
        val writer = writer(store)

        writer.clear()
        val loaded = async { writer.load() }
        runCurrent()
        gate.complete(Unit)
        runCurrent()

        assertNull(loaded.await())
    }

    @Test
    fun aStoreThatThrowsOnceStillTakesTheNextSave() = runTest {
        var saves = 0
        val store = RecordingStore(onSave = { if (saves++ == 0) error("Store unavailable") })
        val writer = writer(store)

        writer.save(first)
        writer.save(second)
        runCurrent()

        assertEquals(second, store.stored)
    }

    @Test
    fun aLoadThatThrowsReadsAsNothing() = runTest {
        val store = RecordingStore(stored = first, onLoad = { error("Store unavailable") })

        assertNull(writer(store).load())
    }

    @Test
    fun anExportedSaveLoadsBackExported() = runTest {
        val writer = writer(RecordingStore())

        writer.save(first, exported = true, stamp = stamp)

        assertEquals(StoredEdit(first, exported = true, stamp = stamp), writer.load())
    }

    private fun TestScope.writer(store: DocumentStore) = DocumentWriter(store, backgroundScope)

    private fun document(uri: String) =
        EditorDocument(ImageRef(uri), ImageTransform.full(Size(40f, 30f)), emptyList())
}

private class RecordingStore(
    var stored: EditorDocument? = null,
    private val onSave: suspend (EditorDocument) -> Unit = {},
    private val onClear: suspend () -> Unit = {},
    private val onLoad: suspend () -> Unit = {},
) : DocumentStore {
    var exported = false
    var stamp: ExportStamp? = null

    override suspend fun save(edit: StoredEdit) {
        onSave(edit.document)
        stored = edit.document
        exported = edit.exported
        stamp = edit.stamp
    }

    override suspend fun load(): StoredEdit? {
        onLoad()
        return stored?.let { StoredEdit(it, exported, stamp) }
    }

    override suspend fun clear() {
        onClear()
        stored = null
    }
}
