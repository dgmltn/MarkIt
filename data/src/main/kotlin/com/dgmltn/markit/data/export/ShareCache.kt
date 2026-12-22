package com.dgmltn.markit.data.export

import android.content.Context
import co.touchlab.kermit.Logger
import java.io.File
import java.io.IOException
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

private val log = Logger.withTag("ShareCache")

/**
 * Exported files waiting to be saved, shared or copied, in `cacheDir/share`. An export that
 * finishes is [adopt]ed, which deletes the exports made before it, except the ones last shared and
 * last put on the clipboard, which another app may still read after this app has closed. A file
 * still being written is never deleted, so an export cancelled part way cannot take a newer one
 * with it. The clipboard choice is written to disk in [scope].
 */
class ShareCache(context: Context, private val scope: CoroutineScope) {
    private val cacheDir = context.applicationContext.cacheDir
    val directory = File(cacheDir, DIRECTORY)

    private val onClipboard = KeptName(File(cacheDir, ON_CLIPBOARD))
    private val sent = KeptName(File(cacheDir, SENT))

    private val lock = Any()
    private var leftoversCleared = false

    /** The order this run made its files in; a file not in it is from an earlier run. */
    private val made = mutableMapOf<String, Long>()
    private var lastMade = 0L
    private val writing = mutableSetOf<String>()

    /** Deletes every file, including those this run has made and the kept ones. */
    fun clear() {
        synchronized(lock) {
            directory.listFiles()?.forEach { it.deleteRecursively() }
            onClipboard.clear()
            sent.clear()
            made.clear()
            writing.clear()
            leftoversCleared = true
        }
    }

    /**
     * Deletes the files earlier runs of the app left behind, but for the ones last shared and last
     * put on the clipboard. Once this run has made a file it does nothing, so it can never delete
     * an export in use. Blocks on the disk.
     */
    fun clearLeftovers() {
        synchronized(lock) {
            if (!leftoversCleared) deleteMadeBefore(Long.MAX_VALUE)
            leftoversCleared = true
        }
    }

    /**
     * A new, empty file named `MarkIt_<yyyyMMdd_HHmmss>.<extension>`, being written until it is
     * [adopt]ed or [discard]ed. Blocks on the disk.
     *
     * @throws IOException when it cannot be created.
     */
    fun newFile(extension: String): File =
        synchronized(lock) {
            clearLeftovers()
            directory.mkdirs()
            val stem = "MarkIt_" + LocalDateTime.now().format(TIMESTAMP)
            createNumberedFile(directory, stem, extension).also {
                made[it.name] = ++lastMade
                writing += it.name
            }
        }

    /**
     * Takes [file] as the current export: it is written, and every export made before it is deleted
     * but the ones last shared and copied. Blocks on the disk.
     */
    fun adopt(file: File) {
        synchronized(lock) {
            writing -= file.name
            deleteMadeBefore(made[file.name] ?: return)
        }
    }

    /** Deletes [file], an export that failed or is no longer wanted. */
    fun discard(file: File) {
        synchronized(lock) {
            writing -= file.name
            made -= file.name
            file.delete()
        }
    }

    /**
     * Keeps [file] through later exports and the next start of the app, as it is on the clipboard.
     */
    fun putOnClipboard(file: File) {
        synchronized(lock) { onClipboard.name = file.name }
        scope.launch { synchronized(lock) { onClipboard.write() } }
    }

    /**
     * Keeps [file] through later exports and the next start of the app, as another app is about to
     * read it. Blocks on the disk, since this app may be gone once the other one opens.
     */
    fun putOnShare(file: File) {
        synchronized(lock) {
            sent.name = file.name
            sent.write()
        }
    }

    /** Deletes the files made before [order] and those of earlier runs, but not the kept ones. */
    private fun deleteMadeBefore(order: Long) {
        val kept = setOf(onClipboard.name, sent.name)
        directory
            .listFiles()
            ?.filter { it.name !in kept && it.name !in writing && (made[it.name] ?: 0L) < order }
            ?.forEach {
                it.deleteRecursively()
                made -= it.name
            }
    }

    internal companion object {
        const val DIRECTORY = "share"
        private const val ON_CLIPBOARD = "share-clipboard"
        private const val SENT = "share-sent"
        private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}

/** The name of an export to keep, remembered in [file] between runs. Not thread-safe. */
private class KeptName(private val file: File) {
    private var known = false

    var name: String? = null
        get() {
            if (!known) name = read()
            return field
        }
        set(value) {
            field = value
            known = true
        }

    fun write() {
        try {
            file.writeText(name ?: return)
        } catch (e: IOException) {
            log.w { "Could not remember an export to keep: ${e::class.simpleName}" }
        }
    }

    fun clear() {
        name = null
        file.delete()
    }

    private fun read(): String? =
        try {
            file.takeIf { it.isFile }?.readText()
        } catch (e: IOException) {
            log.w { "Could not read which export to keep: ${e::class.simpleName}" }
            null
        }
}
