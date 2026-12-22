package com.dgmltn.markit.app.start

import android.net.Uri
import android.os.Build
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.ScreenState
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.data.image.BitmapPixels
import com.dgmltn.markit.data.image.previewBitmap
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.editor.initialEditorState
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.ports.DecodedImage
import com.dgmltn.markit.domain.ports.ExportKind
import com.dgmltn.markit.domain.ports.ExportStamp
import com.dgmltn.markit.domain.ports.ImageFormat
import kotlin.time.Clock
import org.koin.compose.koinInject

/**
 * Offers the last edit, or another photo. With [photos], the system's photos inside this screen,
 * the edit is a card above them; without them, or once they report a failure, the screen asks which
 * it is to be, and [onOpenPicker] opens the system's own picker.
 */
@Composable
fun StartScreen(
    state: ScreenState.LastEdit,
    onKeepEditing: () -> Unit,
    onPickPhoto: (Uri) -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
    photos: (@Composable (onFail: () -> Unit, modifier: Modifier) -> Unit)? =
        embeddedPhotosOrNull(onPickPhoto),
    renderer: MarkRenderer = koinInject(),
) {
    var photosFailed by rememberSaveable { mutableStateOf(false) }
    val image = state.edit.image
    val photo = remember(image) { image.previewBitmap }
    val editor = state.edit.editor
    val preview =
        @Composable {
            LastEditPreview(
                photo = photo,
                imageSize = editor.imageSize,
                document = editor.document,
                renderer = renderer,
                modifier = Modifier.fillMaxSize(),
            )
        }
    Box(modifier.fillMaxSize().background(Tokens.Background).safeDrawingPadding()) {
        if (photos != null && !photosFailed) {
            Column {
                Column(
                    modifier = Modifier.padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.last_edit),
                        color = Tokens.Text,
                        style = MarkItTheme.typography.heading,
                    )
                    LastEditCard(state.stamp, onKeepEditing, preview = preview)
                }
                photos({ photosFailed = true }, Modifier.weight(1f).fillMaxWidth())
            }
        } else {
            LastEditPrompt(
                aspectRatio = editor.document.transform.crop.let { it.width / it.height },
                stamp = state.stamp,
                onKeepEditing = onKeepEditing,
                onOpenPicker = onOpenPicker,
                preview = preview,
            )
        }
    }
}

internal fun embeddedPhotosOrNull(
    onPick: (Uri) -> Unit,
): (@Composable (onFail: () -> Unit, modifier: Modifier) -> Unit)? =
    if (
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE && embeddedPickerAvailable()
    ) {
        { onFail, modifier -> EmbeddedPhotos(onPick, onFail, modifier) }
    } else {
        null
    }

/** An edit of a plain photo with one arrow, for previews. */
@Suppress("MagicNumber")
internal fun previewLastEdit(
    stamp: ExportStamp? = ExportStamp(ExportKind.Shared, Clock.System.now()),
): ScreenState.LastEdit {
    val ref = ImageRef("content://preview")
    val size = Size(300f, 400f)
    val photo = createBitmap(300, 400).apply { eraseColor(0xFF8A4F7D.toInt()) }
    val arrow =
        ArrowMark(
            id = MarkId("arrow"),
            start = Point(80f, 100f),
            end = Point(200f, 280f),
            bend = null,
            head = ArrowHead.Filled,
            color = Palette.Yellow,
            width = 12f,
        )
    val document = EditorDocument(ref, ImageTransform.full(size), listOf(arrow))
    return ScreenState.LastEdit(
        ScreenState.Editing(
            initialEditorState(document, size),
            DecodedImage(ref, size, ImageFormat.Jpeg, BitmapPixels(photo)),
        ),
        stamp,
    )
}

@Composable
private fun StartScreenPreview(
    state: ScreenState.LastEdit,
    photos: (@Composable (onFail: () -> Unit, modifier: Modifier) -> Unit)?,
) {
    MarkItPreview(padding = 0.dp) {
        StartScreen(
            state = state,
            onKeepEditing = {},
            onPickPhoto = {},
            onOpenPicker = {},
            photos = photos,
            renderer = MarkRenderer(StickerBitmapFactory()),
        )
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun Preview_StartScreen_WithPhotos() {
    StartScreenPreview(previewLastEdit()) { _, modifier ->
        Box(modifier.background(Tokens.Panel), contentAlignment = Alignment.Center) {
            Text(text = "Photos", style = MarkItTheme.typography.body)
        }
    }
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun Preview_StartScreen_Prompt() {
    StartScreenPreview(previewLastEdit(), photos = null)
}

@Preview(widthDp = 390, heightDp = 844)
@Composable
private fun Preview_StartScreen_PromptWithNoStamp() {
    StartScreenPreview(previewLastEdit(stamp = null), photos = null)
}
