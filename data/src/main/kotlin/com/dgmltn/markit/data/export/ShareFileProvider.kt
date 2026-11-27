package com.dgmltn.markit.data.export

import android.content.Context
import android.net.Uri
import androidx.core.content.FileProvider
import com.dgmltn.markit.data.R
import java.io.File

/** Serves [ShareCache] files to other apps under the `<applicationId>.share` authority. */
class ShareFileProvider : FileProvider(R.xml.share_paths)

internal fun Context.shareUri(file: File): Uri =
    FileProvider.getUriForFile(this, "$packageName.share", file)
