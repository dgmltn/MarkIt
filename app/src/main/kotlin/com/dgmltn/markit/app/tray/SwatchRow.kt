package com.dgmltn.markit.app.tray

import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.tooling.preview.Preview
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import com.dgmltn.markit.domain.ports.EXTRA_SWATCHES
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList

internal val DefaultSwatches = DEFAULT_SWATCHES.toImmutableList()

/**
 * The [swatches], equally far apart, with [selected] ringed if it is one of them. A tap picks a
 * colour; a hold opens the picker to replace it, which picks the new one too. [enabled] false dims
 * every swatch and ignores both. [withExtras] false leaves the extras out.
 */
@Composable
fun SwatchRow(
    swatches: ImmutableList<ArgbColor>,
    selected: ArgbColor?,
    onSelect: (ArgbColor) -> Unit,
    onReplace: (Int, ArgbColor) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    withExtras: Boolean = true,
) {
    var replacing by rememberSaveable { mutableStateOf<Int?>(null) }
    val shown = (if (withExtras) 0 else EXTRA_SWATCHES) until swatches.size
    val selectedIndex = shown.firstOrNull { swatches[it] == selected }
    Row(modifier.fillMaxWidth().selectableGroup()) {
        for (index in shown) {
            DotCell {
                ColorSwatch(
                    color = swatches[index],
                    selected = index == selectedIndex,
                    onClick = { onSelect(swatches[index]) },
                    enabled = enabled,
                    onLongClick = { replacing = index },
                )
            }
        }
    }
    replacing
        ?.takeIf { enabled }
        ?.let { index ->
            ColorPickerDialog(
                initial = swatches[index],
                onConfirm = {
                    onReplace(index, it)
                    onSelect(it)
                    replacing = null
                },
                onDismiss = { replacing = null },
            )
        }
}

/** A colour's dot, named for accessibility services. */
@Composable
internal fun ColorSwatch(
    color: ArgbColor,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    onLongClick: (() -> Unit)? = null,
) {
    Swatch(
        fill = SolidColor(Color(color.argb)),
        name = stringResource(color.nameRes),
        selected = selected,
        outlined = color == Palette.Black,
        onClick = onClick,
        modifier = modifier,
        enabled = enabled,
        onLongClick = onLongClick,
    )
}

@get:StringRes
private val ArgbColor.nameRes: Int
    get() =
        when (this) {
            Palette.Red -> R.string.color_red
            Palette.Yellow -> R.string.color_yellow
            Palette.White -> R.string.color_white
            Palette.Black -> R.string.color_black
            Palette.Blue -> R.string.color_blue
            Palette.Green -> R.string.color_green
            Palette.Purple -> R.string.color_purple
            else -> R.string.color_custom
        }

@Composable
private fun PreviewRow(
    selected: ArgbColor?,
    enabled: Boolean = true,
    withExtras: Boolean = true,
) {
    MarkItPreview {
        SwatchRow(
            swatches = DefaultSwatches,
            selected = selected,
            onSelect = {},
            onReplace = { _, _ -> },
            enabled = enabled,
            withExtras = withExtras,
        )
    }
}

@Preview(widthDp = 360)
@Composable
private fun Preview_SwatchRow_White() {
    PreviewRow(Palette.White)
}

@Preview(widthDp = 360)
@Composable
private fun Preview_SwatchRow_NoneSelected() {
    PreviewRow(selected = null)
}

@Preview(widthDp = 360)
@Composable
private fun Preview_SwatchRow_Disabled() {
    PreviewRow(Palette.Red, enabled = false)
}

@Preview
@Composable
private fun Preview_SwatchRow_WithoutExtras() {
    PreviewRow(Palette.Yellow, withExtras = false)
}

@Preview
@Composable
private fun Preview_ColorSwatch() {
    MarkItPreview { ColorSwatch(Palette.Purple, selected = true, onClick = {}) }
}
