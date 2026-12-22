package com.dgmltn.markit.app.start

import android.net.Uri
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.app.theme.Tokens

/**
 * The system's photos filling the screen, for a start with no last edit to offer. Once they report
 * a failure, [onOpenPicker] opens the system's own picker instead. With no [photos] the screen is
 * empty, for that picker to open over.
 */
@Composable
fun PickPhotoScreen(
    onPickPhoto: (Uri) -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
    photos: (@Composable (onFail: () -> Unit, modifier: Modifier) -> Unit)? =
        embeddedPhotosOrNull(onPickPhoto),
) {
    var photosFailed by rememberSaveable { mutableStateOf(false) }
    Box(modifier.fillMaxSize().background(Tokens.Background).safeDrawingPadding()) {
        if (photos != null && !photosFailed) {
            photos(
                {
                    if (!photosFailed) {
                        photosFailed = true
                        onOpenPicker()
                    }
                },
                Modifier.fillMaxSize(),
            )
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun Preview_PickPhotoScreen() {
    MarkItPreview(padding = 0.dp) {
        PickPhotoScreen(
            onPickPhoto = {},
            onOpenPicker = {},
            photos = { _, modifier ->
                Box(modifier.background(Tokens.Panel), contentAlignment = Alignment.Center) {
                    Text(text = "Photos", style = MarkItTheme.typography.body)
                }
            },
        )
    }
}
