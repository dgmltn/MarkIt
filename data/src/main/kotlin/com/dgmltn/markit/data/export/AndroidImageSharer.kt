package com.dgmltn.markit.data.export

import android.app.PendingIntent
import android.content.ClipData
import android.content.Context
import android.content.Intent
import com.dgmltn.markit.domain.ports.ExportedImage
import com.dgmltn.markit.domain.ports.ImageSharer
import java.io.File
import kotlinx.coroutines.flow.Flow

class AndroidImageSharer(context: Context) : ImageSharer {
    private val context = context.applicationContext

    override val targetsChosen: Flow<Unit> = ShareTargetChosenReceiver.targetsChosen

    override fun share(img: ExportedImage) {
        context.startActivity(chooserIntent(img))
    }

    /**
     * The system chooser for [img], startable from a non-activity context. A pick in it is reported
     * to [ShareTargetChosenReceiver]; the callback carries nothing about the photo.
     */
    fun chooserIntent(img: ExportedImage): Intent {
        val uri = context.shareUri(File(img.path))
        val send =
            Intent(Intent.ACTION_SEND).apply {
                type = img.mimeType
                putExtra(Intent.EXTRA_STREAM, uri)
                clipData = ClipData.newRawUri(null, uri)
                addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
            }
        return Intent.createChooser(send, null, targetChosenCallback().intentSender)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
    }

    private fun targetChosenCallback(): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            0,
            Intent(context, ShareTargetChosenReceiver::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
}
