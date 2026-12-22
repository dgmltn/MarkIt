package com.dgmltn.markit.app

import android.content.ClipData
import android.content.Intent
import android.net.Uri
import androidx.test.ext.junit.runners.AndroidJUnit4
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class SharedImageTest {
    private val photo = Uri.parse("content://media/external/images/media/1")

    @Test
    fun aLauncherStartCarriesNoPhoto() {
        val launcher = Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER)

        assertNull(launcher.sharedImage())
    }

    @Test
    fun editWithCarriesItsData() {
        assertEquals(
            photo,
            Intent(Intent.ACTION_EDIT).setDataAndType(photo, "image/jpeg").sharedImage(),
        )
    }

    @Test
    fun shareToCarriesItsStream() {
        val send =
            Intent(Intent.ACTION_SEND).setType("image/jpeg").putExtra(Intent.EXTRA_STREAM, photo)

        assertEquals(photo, send.sharedImage())
    }

    @Test
    fun aStartFromRecentsCarriesNoPhotoAgain() {
        val replayed =
            Intent(Intent.ACTION_EDIT)
                .setDataAndType(photo, "image/jpeg")
                .addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY)

        assertNull(replayed.sharedImage())
    }

    @Test
    fun shareToWithOnlyClipDataUsesTheClip() {
        val send =
            Intent(Intent.ACTION_SEND).setType("image/jpeg").apply {
                clipData = ClipData.newRawUri(null, photo)
            }

        assertEquals(photo, send.sharedImage())
    }
}
