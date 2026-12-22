package com.dgmltn.markit.data.image

import android.content.Context
import android.content.Intent
import android.net.Uri
import co.touchlab.kermit.Logger
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.PhotoAccess

private val log = Logger.withTag("AndroidPhotoAccess")

/**
 * Keeps a copy of a photo, and releases it along with the read access kept with
 * `takePersistableUriPermission`.
 */
class AndroidPhotoAccess(context: Context, private val copies: PhotoCopies) : PhotoAccess {
    private val resolver = context.applicationContext.contentResolver

    override suspend fun keep(ref: ImageRef, besides: ImageRef?) {
        copies.make(ref, besides)
    }

    override fun keepOnly(ref: ImageRef?) {
        copies.keepOnly(ref)
    }

    override fun release(ref: ImageRef) {
        copies.delete(ref)
        try {
            resolver.releasePersistableUriPermission(
                Uri.parse(ref.uri),
                Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
        } catch (e: SecurityException) {
            log.d { "No kept access to release: ${e::class.simpleName}" }
        }
    }
}
