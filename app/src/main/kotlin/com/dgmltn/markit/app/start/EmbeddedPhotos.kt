package com.dgmltn.markit.app.start

import android.content.res.Configuration
import android.net.Uri
import android.os.Build
import android.os.ext.SdkExtensions
import android.widget.photopicker.EmbeddedPhotoPickerFeatureInfo
import androidx.annotation.ChecksSdkIntAtLeast
import androidx.annotation.RequiresApi
import androidx.annotation.RequiresExtension
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.photopicker.compose.EmbeddedPhotoPicker
import androidx.photopicker.compose.ExperimentalPhotoPickerComposeApi
import androidx.photopicker.compose.rememberEmbeddedPhotoPickerState
import co.touchlab.kermit.Logger
import com.dgmltn.markit.app.theme.LocalAccent

private val log = Logger.withTag("EmbeddedPhotos")

private const val PICKER_EXTENSION = 15
private const val OPAQUE_ARGB = 0xFFFFFFFFL

@ChecksSdkIntAtLeast(api = PICKER_EXTENSION, extension = Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
internal fun embeddedPickerAvailable(): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE &&
        SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) >= PICKER_EXTENSION

/**
 * The system's photo picker as a part of this screen, which needs no photo permission. The system
 * draws it above the window, so nothing of MarkIt's shows on top of it.
 */
@OptIn(ExperimentalPhotoPickerComposeApi::class)
@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@RequiresExtension(extension = Build.VERSION_CODES.UPSIDE_DOWN_CAKE, version = PICKER_EXTENSION)
@Composable
internal fun EmbeddedPhotos(
    onPick: (Uri) -> Unit,
    onFail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current.accent
    val featureInfo = remember(accent) { singlePhotoFeatures(accent) }
    val state =
        rememberEmbeddedPhotoPickerState(
            initialExpandedValue = true,
            onSessionError = {
                log.w { "The embedded photo picker failed: ${it::class.simpleName}" }
                onFail()
            },
            onUriPermissionGranted = { uris -> uris.firstOrNull()?.let(onPick) },
        )
    EmbeddedPhotoPicker(
        state = state,
        modifier = modifier,
        embeddedPhotoPickerFeatureInfo = featureInfo,
    )
}

@RequiresApi(Build.VERSION_CODES.UPSIDE_DOWN_CAKE)
@RequiresExtension(extension = Build.VERSION_CODES.UPSIDE_DOWN_CAKE, version = PICKER_EXTENSION)
private fun singlePhotoFeatures(accent: Color): EmbeddedPhotoPickerFeatureInfo =
    EmbeddedPhotoPickerFeatureInfo.Builder()
        .setMaxSelectionLimit(1)
        .setMimeTypes(listOf("image/*"))
        .setThemeNightMode(Configuration.UI_MODE_NIGHT_YES)
        .setAccentColor(accent.toArgb().toLong() and OPAQUE_ARGB)
        .build()
