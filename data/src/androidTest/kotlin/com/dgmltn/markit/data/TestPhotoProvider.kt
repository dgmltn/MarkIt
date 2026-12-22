package com.dgmltn.markit.data

import android.content.ContentProvider
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.OpenableColumns
import java.io.FileNotFoundException

/**
 * Photos that fail the way providers do: [NULL_STREAM] is listed but opens to no stream, as from a
 * provider that just crashed, [GONE] has no row and no file, as after the photo was deleted, and
 * [SLOW] arrives through [slowPhoto], as fast as a test feeds it.
 */
class TestPhotoProvider : ContentProvider() {
    override fun onCreate(): Boolean = true

    override fun query(
        uri: Uri,
        projection: Array<out String>?,
        selection: String?,
        selectionArgs: Array<out String>?,
        sortOrder: String?,
    ): Cursor =
        MatrixCursor(arrayOf(OpenableColumns.DISPLAY_NAME)).apply {
            if (uri.lastPathSegment != GONE) addRow(arrayOf(uri.lastPathSegment))
        }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor? =
        when (uri.lastPathSegment) {
            GONE -> throw FileNotFoundException("No such photo")
            SLOW -> slowPhoto
            else -> null
        }

    override fun getType(uri: Uri): String = "image/jpeg"

    override fun insert(uri: Uri, values: ContentValues?): Uri? = null

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = 0

    override fun update(
        uri: Uri,
        values: ContentValues?,
        selection: String?,
        selectionArgs: Array<out String>?,
    ): Int = 0

    companion object {
        const val NULL_STREAM = "null-stream"
        const val GONE = "gone"
        const val SLOW = "slow"

        @Volatile var slowPhoto: ParcelFileDescriptor? = null

        fun uri(name: String): Uri = Uri.parse("content://com.dgmltn.markit.data.test.photos/$name")
    }
}
