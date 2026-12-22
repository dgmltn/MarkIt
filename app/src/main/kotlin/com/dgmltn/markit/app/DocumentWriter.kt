package com.dgmltn.markit.app

import co.touchlab.kermit.Logger
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.ports.DocumentStore
import com.dgmltn.markit.domain.ports.ExportStamp
import com.dgmltn.markit.domain.ports.StoredEdit
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch

private val log = Logger.withTag("DocumentWriter")

/**
 * The app's one way into [store]. Saves, clears and loads from every screen run one at a time, in
 * the order they were asked for, in [scope], which outlives any screen so a clear on close still
 * lands. A failing store is logged and never stops later requests.
 */
class DocumentWriter(private val store: DocumentStore, scope: CoroutineScope) {
    private sealed interface Request

    /** [edit] null clears the store. */
    private class Write(val edit: StoredEdit?) : Request

    private class Load(val result: CompletableDeferred<StoredEdit?>) : Request

    private val requests = Channel<Request>(Channel.UNLIMITED)

    init {
        scope.launch {
            for (request in requests) {
                when (request) {
                    is Write -> write(request.edit)
                    is Load -> request.result.complete(read())
                }
            }
        }
    }

    /** [exported] and [stamp] when [doc] was shared, saved or copied; see [StoredEdit]. */
    fun save(doc: EditorDocument, exported: Boolean = false, stamp: ExportStamp? = null) {
        requests.trySend(Write(StoredEdit(doc, exported, stamp)))
    }

    fun clear() {
        requests.trySend(Write(null))
    }

    /** The stored edit once every earlier save and clear has landed; null when unreadable. */
    suspend fun load(): StoredEdit? {
        val result = CompletableDeferred<StoredEdit?>()
        requests.send(Load(result))
        return result.await()
    }

    private suspend fun write(edit: StoredEdit?) {
        guarded("store the document") { if (edit == null) store.clear() else store.save(edit) }
    }

    private suspend fun read(): StoredEdit? = guarded("read the document") { store.load() }

    @Suppress("TooGenericExceptionCaught")
    private suspend fun <T> guarded(action: String, block: suspend () -> T): T? =
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            log.e(e) { "Could not $action" }
            null
        }
}
