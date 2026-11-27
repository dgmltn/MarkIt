package com.dgmltn.markit.data.export

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.core.content.getSystemService
import com.dgmltn.markit.data.redacted
import com.dgmltn.markit.domain.ports.Clipboard
import com.dgmltn.markit.domain.ports.ExportedImage
import java.io.File

/** Copies an export's URI; [cache] keeps the file for as long as the clipboard may hold it. */
class AndroidClipboard(context: Context, private val cache: ShareCache) : Clipboard {
    private val context = context.applicationContext

    /**
     * @throws IllegalArgumentException when [img] is not in the [ShareCache].
     * @throws SecurityException when the clipboard refuses it.
     *
     * Neither carries the platform's message, which may name the file or its URI.
     */
    override fun copy(img: ExportedImage) {
        try {
            copy(File(img.path))
        } catch (e: IllegalArgumentException) {
            throw IllegalArgumentException("Could not copy the photo", redacted(e))
        } catch (e: SecurityException) {
            throw SecurityException("Not allowed to copy the photo", redacted(e))
        }
    }

    private fun copy(file: File) {
        val uri = context.shareUri(file)
        val clip = ClipData.newUri(context.contentResolver, file.name, uri)
        val clipboard = context.getSystemService<ClipboardManager>() ?: return
        clipboard.setPrimaryClip(clip)
        cache.putOnClipboard(file)
    }
}
