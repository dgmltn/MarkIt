package com.dgmltn.markit.data.persistence

import co.touchlab.kermit.Logger
import com.dgmltn.markit.data.redacted
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.ports.DocumentStore
import com.dgmltn.markit.domain.ports.ExportKind
import com.dgmltn.markit.domain.ports.ExportStamp
import com.dgmltn.markit.domain.ports.StoredEdit
import java.io.File
import java.io.IOException
import kotlin.time.Instant
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull

private val log = Logger.withTag("FileDocumentStore")

/**
 * Keeps the document as JSON in [file], with an `exported` key beside its own when
 * [StoredEdit.exported]; a file without the key, as earlier builds wrote, is not exported. Its
 * [ExportStamp] is in `exportedAs` and `exportedAt`, in epoch milliseconds. A save writes a sibling
 * file and renames it over [file], so a crash mid-write leaves the previous edit intact.
 */
class FileDocumentStore(private val file: File) : DocumentStore {
    private val json = Json { ignoreUnknownKeys = true }

    /** @throws IOException, carrying no path, when the file cannot be written. */
    override suspend fun save(edit: StoredEdit) {
        withContext(Dispatchers.IO) {
            try {
                val pending = File(file.parentFile, "${file.name}.pending")
                pending.writeText(encoded(edit).toString())
                if (!pending.renameTo(file)) throw IOException("Could not replace it")
            } catch (e: IOException) {
                throw IOException("Could not write the stored document", redacted(e))
            }
        }
    }

    /**
     * Null when nothing is stored, or when what is stored cannot be read back. A document that
     * cannot be decoded, such as one holding a mark this build no longer has, is deleted.
     */
    override suspend fun load(): StoredEdit? =
        withContext(Dispatchers.IO) {
            try {
                if (file.exists()) decoded(json.parseToJsonElement(file.readText()).jsonObject)
                else null
            } catch (e: IOException) {
                log.w(redacted(e)) { "Could not read the stored document" }
                null
            } catch (e: SerializationException) {
                forgetUndecodable(e)
            } catch (e: IllegalArgumentException) {
                forgetUndecodable(e)
            }
        }

    private fun encoded(edit: StoredEdit): JsonObject {
        val document =
            json.encodeToJsonElement(EditorDocument.serializer(), edit.document).jsonObject
        return if (edit.exported) JsonObject(document + exportKeys(edit.stamp)) else document
    }

    private fun exportKeys(stamp: ExportStamp?): Map<String, JsonPrimitive> = buildMap {
        put(EXPORTED, JsonPrimitive(true))
        if (stamp != null) {
            put(EXPORTED_AS, JsonPrimitive(stamp.kind.key))
            put(EXPORTED_AT, JsonPrimitive(stamp.at.toEpochMilliseconds()))
        }
    }

    private fun decoded(stored: JsonObject): StoredEdit =
        StoredEdit(
            document = json.decodeFromJsonElement(EditorDocument.serializer(), stored),
            exported = stored[EXPORTED]?.jsonPrimitive?.booleanOrNull == true,
            stamp = stampIn(stored),
        )

    /** Null unless both of its keys can be read, so a stamp never costs the edit it belongs to. */
    private fun stampIn(stored: JsonObject): ExportStamp? {
        val key = (stored[EXPORTED_AS] as? JsonPrimitive)?.contentOrNull
        val kind = ExportKind.entries.find { it.key == key }
        val at = (stored[EXPORTED_AT] as? JsonPrimitive)?.longOrNull
        return if (kind != null && at != null) {
            ExportStamp(kind, Instant.fromEpochMilliseconds(at))
        } else {
            null
        }
    }

    private val ExportKind.key: String
        get() =
            when (this) {
                ExportKind.Shared -> "shared"
                ExportKind.Saved -> "saved"
                ExportKind.Copied -> "copied"
            }

    private fun forgetUndecodable(e: Exception): StoredEdit? {
        log.w(redacted(e)) { "The stored document cannot be decoded; deleting it" }
        file.delete()
        return null
    }

    override suspend fun clear() {
        withContext(Dispatchers.IO) { file.delete() }
    }

    private companion object {
        const val EXPORTED = "exported"
        const val EXPORTED_AS = "exportedAs"
        const val EXPORTED_AT = "exportedAt"
    }
}
