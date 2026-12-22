package com.dgmltn.markit.domain.ports

import com.dgmltn.markit.domain.model.EditorDocument
import kotlin.time.Instant

enum class ExportKind {
    Shared,
    Saved,
    Copied,
}

data class ExportStamp(val kind: ExportKind, val at: Instant)

/**
 * The edit kept across launches. [exported] when [document] was shared, saved to Photos or copied
 * and has not changed since; [stamp] says how and when, where that is known.
 */
data class StoredEdit(
    val document: EditorDocument,
    val exported: Boolean = false,
    val stamp: ExportStamp? = null,
)

/** Keeps the edit in progress across process death. */
interface DocumentStore {
    suspend fun save(edit: StoredEdit)

    /** The last saved edit, or null when there is none. */
    suspend fun load(): StoredEdit?

    suspend fun clear()
}
