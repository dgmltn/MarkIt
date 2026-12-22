package com.dgmltn.markit.data.image

import android.content.Context
import android.net.Uri
import co.touchlab.kermit.Logger
import com.dgmltn.markit.domain.model.ImageRef
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private val log = Logger.withTag("PhotoCopies")

private const val BUFFER_SIZE = 1 shl 16

/**
 * The app's own copies of photos being edited, for when access to the originals has ended. They are
 * byte for byte the originals, metadata included, in private storage that is never backed up.
 */
class PhotoCopies(context: Context) {
    private val resolver = context.applicationContext.contentResolver
    private val directory = File(context.applicationContext.noBackupFilesDir, DIRECTORY)
    private val lock = Any()

    /** The names of the files being written now. */
    private val writing = mutableSetOf<String>()

    /**
     * Copies [ref], replacing its older copy, and deletes every other copy but the one of
     * [besides]. A copy that cannot be made is logged and leaves the older one, which may be all
     * that is left of the photo.
     */
    @Suppress("TooGenericExceptionCaught")
    suspend fun make(ref: ImageRef, besides: ImageRef? = null) {
        withContext(Dispatchers.IO) {
            sweep(setOfNotNull(nameOf(ref), besides?.let(::nameOf)))
            try {
                copy(ref)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                log.w { "Could not keep a copy of the photo: ${e::class.simpleName}" }
            }
        }
    }

    /** Deletes the copy of [ref], if there is one. */
    fun delete(ref: ImageRef) {
        synchronized(lock) { fileOf(ref).delete() }
    }

    /** Deletes every copy but the one of [ref]. */
    fun keepOnly(ref: ImageRef?) {
        sweep(setOfNotNull(ref?.let(::nameOf)))
    }

    /** The copy of [ref] when there is one, else [ref] itself. */
    fun uriFor(ref: ImageRef): Uri =
        fileOf(ref).takeIf { it.isFile }?.let(Uri::fromFile) ?: Uri.parse(ref.uri)

    private suspend fun copy(ref: ImageRef) {
        val pending = newPending()
        try {
            val original =
                resolver.openInputStream(Uri.parse(ref.uri))
                    ?: throw IOException("The provider gave no stream")
            original.use { input ->
                pending.outputStream().use { output -> input.copyCancellablyTo(output) }
            }
            val context = currentCoroutineContext()
            synchronized(lock) {
                context.ensureActive()
                if (!pending.renameTo(fileOf(ref))) throw IOException("Could not name the copy")
            }
        } finally {
            synchronized(lock) {
                pending.delete()
                writing -= pending.name
            }
        }
    }

    private fun newPending(): File =
        synchronized(lock) {
            directory.mkdirs()
            File.createTempFile("copy", ".pending", directory).also { writing += it.name }
        }

    private fun sweep(keeping: Set<String>) {
        synchronized(lock) {
            directory
                .listFiles()
                ?.filter { it.name !in keeping && it.name !in writing }
                ?.forEach { it.delete() }
        }
    }

    private fun fileOf(ref: ImageRef) = File(directory, nameOf(ref))

    private fun nameOf(ref: ImageRef): String =
        MessageDigest.getInstance("SHA-256").digest(ref.uri.toByteArray()).joinToString("") {
            "%02x".format(it)
        }

    private companion object {
        const val DIRECTORY = "photos"
    }
}

private suspend fun InputStream.copyCancellablyTo(output: OutputStream) {
    val buffer = ByteArray(BUFFER_SIZE)
    while (true) {
        currentCoroutineContext().ensureActive()
        val read = read(buffer)
        if (read < 0) break
        output.write(buffer, 0, read)
    }
}
