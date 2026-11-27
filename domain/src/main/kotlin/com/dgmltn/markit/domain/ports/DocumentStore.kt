package com.dgmltn.markit.domain.ports

import com.dgmltn.markit.domain.model.EditorDocument

/**
 * The edit kept across launches. [exported] when [document] was shared, saved to Photos or copied
 * and has not changed since.
 */
data class StoredEdit(val document: EditorDocument, val exported: Boolean = false)

/** Keeps the edit in progress across process death. */
interface DocumentStore {
    suspend fun save(edit: StoredEdit)

    /** The last saved edit, or null when there is none. */
    suspend fun load(): StoredEdit?

    suspend fun clear()
}
