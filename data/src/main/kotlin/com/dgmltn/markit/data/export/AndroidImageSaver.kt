package com.dgmltn.markit.data.export

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import androidx.annotation.RequiresApi
import com.dgmltn.markit.data.redacted
import com.dgmltn.markit.data.undoneOnFailure
import com.dgmltn.markit.domain.ports.ExportedImage
import com.dgmltn.markit.domain.ports.ImageSaver
import com.dgmltn.markit.domain.ports.SavedUri
import java.io.File
import java.io.IOException
import java.io.InputStream
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

private const val ALBUM = "MarkIt"

/**
 * Copies exports into `Pictures/MarkIt` and returns the photo's MediaStore URI. Below API 29 this
 * writes the file into [legacyAlbum] directly and needs the `WRITE_EXTERNAL_STORAGE` permission to
 * have been granted; from API 29 [legacyAlbum] is null and MediaStore writes the file. A save that
 * fails part way leaves nothing behind.
 */
class AndroidImageSaver
internal constructor(
    context: Context,
    private val legacyAlbum: File?,
    private val openExport: (File) -> InputStream,
) : ImageSaver {
    constructor(context: Context) : this(context, publicAlbumBeforeQ(), File::inputStream)

    private val resolver = context.applicationContext.contentResolver

    /**
     * @throws IOException when the photo cannot be written.
     * @throws SecurityException when writing it is not allowed.
     *
     * Neither carries the platform's message, which may name the file or its URI.
     */
    override suspend fun saveToGallery(img: ExportedImage): SavedUri =
        withContext(Dispatchers.IO) {
            val file = File(img.path)
            val uri =
                try {
                    when {
                        legacyAlbum != null -> writeToAlbum(legacyAlbum, file, img.mimeType)
                        Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q ->
                            insertIntoMediaStore(file, img.mimeType)
                        else -> throw IOException("No album to save into")
                    }
                } catch (e: IOException) {
                    throw IOException("Could not save the photo", redacted(e))
                } catch (e: SecurityException) {
                    throw SecurityException("Not allowed to save the photo", redacted(e))
                }
            SavedUri(uri.toString())
        }

    /**
     * Inserts a pending row so the gallery never shows a half-written photo, and makes it visible
     * only if the save is still wanted once the copy is done.
     */
    @RequiresApi(Build.VERSION_CODES.Q)
    private suspend fun insertIntoMediaStore(file: File, mimeType: String): Uri {
        val values =
            ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(
                    MediaStore.MediaColumns.RELATIVE_PATH,
                    "${Environment.DIRECTORY_PICTURES}/$ALBUM",
                )
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
        val collection = MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
        val uri =
            resolver.insert(collection, values) ?: throw IOException("MediaStore refused the photo")
        undoneOnFailure({ resolver.delete(uri, null, null) }) {
            val output = resolver.openOutputStream(uri) ?: throw IOException("No stream to write")
            output.use { stream -> openExport(file).use { it.copyTo(stream) } }
            currentCoroutineContext().ensureActive()
            resolver.update(
                uri,
                ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) },
                null,
                null,
            )
        }
        return uri
    }

    /**
     * Writes the file, then has MediaStore index it, so the save is a `content://` URI as above.
     */
    @Suppress("DEPRECATION")
    private suspend fun writeToAlbum(album: File, file: File, mimeType: String): Uri {
        if (!album.isDirectory && !album.mkdirs()) throw IOException("Cannot create the album")
        val target = createNumberedFile(album, file.name.substringBeforeLast('.'), file.extension)
        return undoneOnFailure({ target.delete() }) {
            openExport(file).use { input -> target.outputStream().use { input.copyTo(it) } }
            currentCoroutineContext().ensureActive()
            val values =
                ContentValues().apply {
                    put(MediaStore.MediaColumns.DATA, target.absolutePath)
                    put(MediaStore.MediaColumns.DISPLAY_NAME, target.name)
                    put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                }
            resolver.insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, values)
                ?: throw IOException("MediaStore refused the photo")
        }
    }
}

@Suppress("DEPRECATION")
private fun publicAlbumBeforeQ(): File? =
    if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
        File(Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_PICTURES), ALBUM)
    } else {
        null
    }
