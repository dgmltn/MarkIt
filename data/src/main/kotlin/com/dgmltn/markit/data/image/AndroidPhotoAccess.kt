package com.dgmltn.markit.data.image

import android.content.Context
import android.content.Intent
import android.net.Uri
import co.touchlab.kermit.Logger
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.PhotoAccess

private val log = Logger.withTag("AndroidPhotoAccess")

/** Releases the read access kept with `takePersistableUriPermission`. */
class AndroidPhotoAccess(context: Context) : PhotoAccess {
    private val resolver = context.applicationContext.contentResolver

    override fun release(ref: ImageRef) {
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
