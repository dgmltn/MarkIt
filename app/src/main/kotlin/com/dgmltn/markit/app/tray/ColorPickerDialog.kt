package com.dgmltn.markit.app.tray

import android.graphics.Color as AndroidColor
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.LocalAccent
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.withOpacity

private const val FULL_TURN = 360f
private const val HUE_STOPS = 6
private const val HSV_CHANNELS = 3

/** A colour as hue in degrees, saturation and value in 0..1, and [alpha] in 0..255. */
data class Hsv(
    val hue: Float,
    val saturation: Float,
    val value: Float,
    val alpha: Int = OPAQUE,
) {
    fun toArgb(): ArgbColor =
        ArgbColor(AndroidColor.HSVToColor(alpha, floatArrayOf(hue, saturation, value)))

    /** Takes [color] but for its alpha; a grey has no hue of its own, so leaves the hue alone. */
    fun withColorOf(color: ArgbColor): Hsv {
        val other = of(color)
        val hue = if (other.saturation == 0f) hue else other.hue
        return other.copy(hue = hue, alpha = alpha)
    }

    companion object {
        private const val OPAQUE = 0xFF

        fun of(color: ArgbColor): Hsv {
            val hsv = FloatArray(HSV_CHANNELS).also { AndroidColor.colorToHSV(color.argb, it) }
            return Hsv(hsv[0], hsv[1], hsv[2], AndroidColor.alpha(color.argb))
        }
    }
}

/** Picks a custom colour, starting from [initial], which Done returns unchanged if left alone. */
@Composable
fun ColorPickerDialog(
    initial: ArgbColor,
    onConfirm: (ArgbColor) -> Unit,
    onDismiss: () -> Unit,
) {
    var picked by remember { mutableStateOf<Hsv?>(null) }
    Dialog(onDismissRequest = onDismiss) {
        ColorPicker(
            hsv = picked ?: Hsv.of(initial),
            onChange = { picked = it },
            onConfirm = { onConfirm(picked?.toArgb() ?: initial) },
            onDismiss = onDismiss,
        )
    }
}

@Composable
fun ColorPicker(
    hsv: Hsv,
    onChange: (Hsv) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier =
            modifier
                .fillMaxWidth()
                .background(Tokens.Panel, RoundedCornerShape(24.dp))
                .padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Presets(hsv, onChange)
        SaturationValueSquare(hsv, onChange)
        HueBar(hsv, onChange)
        Row(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(Modifier.size(30.dp).background(Color(hsv.toArgb().argb), CircleShape))
            Spacer(Modifier.weight(1f))
            DialogButton(stringResource(R.string.cancel), filled = false, onClick = onDismiss)
            DialogButton(stringResource(R.string.done), filled = true, onClick = onConfirm)
        }
    }
}

@Composable
private fun SaturationValueSquare(
    hsv: Hsv,
    onChange: (Hsv) -> Unit,
) {
    val description = stringResource(R.string.color_picker_saturation_value)
    val latestHsv by rememberUpdatedState(hsv)
    val latestOnChange by rememberUpdatedState(onChange)
    val hueColor = Color(Hsv(hsv.hue, 1f, 1f).toArgb().argb)
    Canvas(
        modifier =
            Modifier.fillMaxWidth()
                .aspectRatio(1f)
                .semantics { contentDescription = description }
                .pickPosition { position, size ->
                    latestOnChange(
                        latestHsv.copy(
                            saturation = (position.x / size.width).coerceIn(0f, 1f),
                            value = 1f - (position.y / size.height).coerceIn(0f, 1f),
                        ),
                    )
                },
    ) {
        val corner = CornerRadius(12.dp.toPx())
        drawRoundRect(
            Brush.horizontalGradient(listOf(Color.White, hueColor)),
            cornerRadius = corner,
        )
        drawRoundRect(
            Brush.verticalGradient(listOf(Color.Transparent, Color.Black)),
            cornerRadius = corner,
        )
        val centre = Offset(hsv.saturation * size.width, (1f - hsv.value) * size.height)
        drawCircle(Color.White, 10.dp.toPx(), centre, style = Stroke(3.dp.toPx()))
    }
}

@Composable
private fun HueBar(
    hsv: Hsv,
    onChange: (Hsv) -> Unit,
) {
    val description = stringResource(R.string.color_picker_hue)
    val latestHsv by rememberUpdatedState(hsv)
    val latestOnChange by rememberUpdatedState(onChange)
    val stops = remember {
        (0..HUE_STOPS).map { Color(Hsv(it * FULL_TURN / HUE_STOPS, 1f, 1f).toArgb().argb) }
    }
    Canvas(
        modifier =
            Modifier.fillMaxWidth()
                .height(44.dp)
                .semantics { contentDescription = description }
                .pickPosition { position, size ->
                    val fraction = (position.x / size.width).coerceIn(0f, 1f)
                    latestOnChange(latestHsv.copy(hue = fraction * FULL_TURN))
                },
    ) {
        val barHeight = 28.dp.toPx()
        val top = (size.height - barHeight) / 2
        drawRoundRect(
            Brush.horizontalGradient(stops),
            topLeft = Offset(0f, top),
            size = size.copy(height = barHeight),
            cornerRadius = CornerRadius(barHeight / 2),
        )
        val centre = Offset(hsv.hue / FULL_TURN * size.width, size.height / 2)
        drawCircle(Color.White, barHeight / 2, centre, style = Stroke(3.dp.toPx()))
    }
}

@Composable
private fun DialogButton(
    label: String,
    filled: Boolean,
    onClick: () -> Unit,
) {
    val accent = LocalAccent.current
    Box(
        modifier =
            Modifier.height(44.dp)
                .clip(CircleShape)
                .background(if (filled) accent.accent else Color.Transparent)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (filled) accent.onAccent else Tokens.Text,
            fontSize = 15.sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

/**
 * Reports the touch position while a finger is down, from the first touch on. [onPick] is captured
 * once, so it must read changing values through state.
 */
private fun Modifier.pickPosition(onPick: (Offset, IntSize) -> Unit): Modifier =
    pointerInput(Unit) {
        awaitEachGesture {
            val down = awaitFirstDown()
            down.consume()
            onPick(down.position, size)
            while (true) {
                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                if (change == null || !change.pressed) break
                change.consume()
                onPick(change.position, size)
            }
        }
    }

/** The app's own colours, as a start or a way back; they narrow to fit. */
@Composable
private fun Presets(
    hsv: Hsv,
    onChange: (Hsv) -> Unit,
) {
    val picked = hsv.toArgb().withOpacity(1f)
    Row(Modifier.fillMaxWidth().selectableGroup()) {
        for (color in Palette.swatches) {
            ColorSwatch(
                color = color,
                selected = color == picked,
                onClick = { onChange(hsv.withColorOf(color)) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Preview
@Composable
private fun Preview_ColorPicker_Purple() {
    MarkItPreview(padding = 0.dp) {
        ColorPicker(
            hsv = Hsv(280f, 0.7f, 0.8f),
            onChange = {},
            onConfirm = {},
            onDismiss = {},
        )
    }
}

@Preview
@Composable
private fun Preview_ColorPicker_White() {
    MarkItPreview(padding = 0.dp) {
        ColorPicker(
            hsv = Hsv(0f, 0f, 1f),
            onChange = {},
            onConfirm = {},
            onDismiss = {},
        )
    }
}
