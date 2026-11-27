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
 * finishes is [adopt]ed, which deletes the exports made before it, except the one last put on the
 * clipboard, whose URI another app may still paste after this app has closed. A file still being
 * written is never deleted, so an export cancelled part way cannot take a newer one with it. The
 * clipboard choice is written to disk in [scope].
 */
class ShareCache(context: Context, private val scope: CoroutineScope) {
    val directory = File(context.applicationContext.cacheDir, DIRECTORY)

    /** The name of the file last put on the clipboard; outside [directory], so never shared. */
    private val onClipboard = File(context.applicationContext.cacheDir, ON_CLIPBOARD)

    private val lock = Any()
    private var leftoversCleared = false
    private var clipboardName: String? = null
    private var clipboardNameRead = false

    /** The order this run made its files in; a file not in it is from an earlier run. */
    private val made = mutableMapOf<String, Long>()
    private var lastMade = 0L
    private val writing = mutableSetOf<String>()

    /** Deletes every file, including those this run has made and the one on the clipboard. */
    fun clear() {
        synchronized(lock) {
            directory.listFiles()?.forEach { it.deleteRecursively() }
            onClipboard.delete()
            clipboardName = null
            clipboardNameRead = true
            made.clear()
            writing.clear()
            leftoversCleared = true
        }
    }

    /**
     * Deletes the files earlier runs of the app left behind, but for the one last put on the
     * clipboard. Once this run has made a file it does nothing, so it can never delete an export in
     * use. Blocks on the disk.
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
     * but the one on the clipboard. Blocks on the disk.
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
        synchronized(lock) {
            clipboardName = file.name
            clipboardNameRead = true
        }
        scope.launch { writeClipboardName() }
    }

    private fun writeClipboardName() {
        synchronized(lock) {
            try {
                onClipboard.writeText(clipboardName ?: return)
            } catch (e: IOException) {
                log.w { "Could not remember the copied export: ${e::class.simpleName}" }
            }
        }
    }

    /** Deletes the files made before [order] and those of earlier runs, but not the kept ones. */
    private fun deleteMadeBefore(order: Long) {
        val kept = clipboardFileName()
        directory
            .listFiles()
            ?.filter { it.name != kept && it.name !in writing && (made[it.name] ?: 0L) < order }
            ?.forEach {
                it.deleteRecursively()
                made -= it.name
            }
    }

    private fun clipboardFileName(): String? {
        if (!clipboardNameRead) {
            clipboardName =
                try {
                    onClipboard.takeIf { it.isFile }?.readText()
                } catch (e: IOException) {
                    log.w { "Could not read which export was copied: ${e::class.simpleName}" }
                    null
                }
            clipboardNameRead = true
        }
        return clipboardName
    }

    internal companion object {
        const val DIRECTORY = "share"
        private const val ON_CLIPBOARD = "share-clipboard"
        private val TIMESTAMP = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss")
    }
}
