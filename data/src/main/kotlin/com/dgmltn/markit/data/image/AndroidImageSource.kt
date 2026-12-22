package com.dgmltn.markit.data.image

import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import co.touchlab.kermit.Logger
import com.dgmltn.markit.data.redacted
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.DecodedImage
import com.dgmltn.markit.domain.ports.ImageSource
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import com.dgmltn.markit.domain.ports.PixelHandle
import java.io.File
import java.io.FileNotFoundException
import java.io.IOException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val log = Logger.withTag("AndroidImageSource")

class BitmapPixels(val bitmap: Bitmap) : PixelHandle

/** The decoded preview as a bitmap; every [PixelHandle] this layer hands out is one. */
val DecodedImage.previewBitmap: Bitmap
    get() = (preview as BitmapPixels).bitmap

/**
 * Decodes photos upright, from the app's own copy where [copies] has one. The preview's longer edge
 * is at most 2560 px; [DecodedImage.fullSize] is the upright full-resolution size.
 */
class AndroidImageSource(context: Context, private val copies: PhotoCopies) : ImageSource {
    private val resolver = context.applicationContext.contentResolver

    override suspend fun load(ref: ImageRef): DecodedImage =
        withContext(Dispatchers.IO) {
            val uri = copies.uriFor(ref)
            val decoded = decodeUpright(resolver, uri, PREVIEW_MAX_EDGE)
            DecodedImage(ref, decoded.fullSize, decoded.format, BitmapPixels(decoded.bitmap))
        }
}

/** Decodes with the platform decoder where there is one, else with [decodeWithBitmapFactory]. */
internal fun decodeUpright(
    resolver: ContentResolver,
    uri: Uri,
    maxEdge: Int,
    minSampleSize: Int = 1,
): DecodedBitmap =
    resolver.unreadableOnFailure(uri) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            decodeWithImageDecoder(resolver, uri, maxEdge, minSampleSize)
        } else {
            decodeWithBitmapFactory(resolver, uri, maxEdge, minSampleSize)
        }
    }

/**
 * A failure is permanent only once a check confirms it: a missing photo must be [isGone], and a
 * refused one must have no kept access left. A provider that is offline or just crashed also
 * reports a missing file, and its photo is still there.
 */
private inline fun <T> ContentResolver.unreadableOnFailure(uri: Uri, block: () -> T): T =
    try {
        block()
    } catch (e: FileNotFoundException) {
        throw ImageUnreadableException(redacted(e), permanent = isGone(uri))
    } catch (e: IOException) {
        throw ImageUnreadableException(redacted(e))
    } catch (e: SecurityException) {
        throw ImageUnreadableException(redacted(e), permanent = !keepsAccessTo(uri))
    } catch (e: IllegalArgumentException) {
        throw ImageUnreadableException(redacted(e))
    }

/**
 * Whether [uri] no longer exists: a file that is not there, or a provider that answers with no row.
 * A provider that cannot answer is not taken as gone; one that refuses the query is.
 */
private fun ContentResolver.isGone(uri: Uri): Boolean =
    if (uri.scheme == ContentResolver.SCHEME_FILE) {
        uri.path?.let { !File(it).exists() } ?: true
    } else {
        try {
            query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use {
                it.count == 0
            } ?: false
        } catch (e: SecurityException) {
            log.d { "The photo can no longer be queried: ${e::class.simpleName}" }
            true
        } catch (e: IllegalArgumentException) {
            log.d { "The photo's provider rejected the query: ${e::class.simpleName}" }
            false
        }
    }

/**
 * Whether the app still holds kept read access to [uri]. Access that lasted only for a session,
 * such as a "Share to" grant, has ended once this is false, as has access to a file.
 */
private fun ContentResolver.keepsAccessTo(uri: Uri): Boolean = persistedUriPermissions.any {
    it.uri == uri && it.isReadPermission
}
