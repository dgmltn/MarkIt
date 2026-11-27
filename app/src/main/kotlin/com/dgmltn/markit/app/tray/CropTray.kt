package com.dgmltn.markit.app.tray

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.CropAspect

/** The Crop tray: aspect chips above Rotate, Flip and Reset. */
@Composable
fun CropTray(
    aspect: CropAspect,
    onAspectChange: (CropAspect) -> Unit,
    onRotate: () -> Unit,
    onFlip: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp).selectableGroup(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            for (entry in CropAspect.entries) {
                AspectChip(
                    label = stringResource(entry.label),
                    selected = entry == aspect,
                    onClick = { onAspectChange(entry) },
                )
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            CropAction(stringResource(R.string.rotate), MarkItIcons.Rotate, Tokens.Text, onRotate)
            CropAction(stringResource(R.string.flip), MarkItIcons.Flip, Tokens.Text, onFlip)
            CropAction(stringResource(R.string.reset), null, Tokens.Muted, onReset)
        }
    }
}

@Composable
private fun AspectChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier =
            Modifier.height(44.dp)
                .clip(CircleShape)
                .background(if (selected) Tokens.Text else Tokens.NeutralContainer)
                .selectable(selected = selected, role = Role.RadioButton, onClick = onClick)
                .padding(horizontal = 18.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            color = if (selected) Tokens.Background else Tokens.Text,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold,
        )
    }
}

@Composable
private fun CropAction(
    label: String,
    icon: ImageVector?,
    color: Color,
    onClick: () -> Unit,
) {
    Row(
        modifier =
            Modifier.height(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .padding(start = 8.dp, end = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (icon != null) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(22.dp), tint = color)
        }
        Text(text = label, color = color, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
    }
}

@get:StringRes
private val CropAspect.label: Int
    get() =
        when (this) {
            CropAspect.Free -> R.string.aspect_free
            CropAspect.Square -> R.string.aspect_square
            CropAspect.FourThree -> R.string.aspect_four_three
            CropAspect.ThreeFour -> R.string.aspect_three_four
            CropAspect.SixteenNine -> R.string.aspect_sixteen_nine
        }

@Preview
@Composable
private fun Preview_CropTray_Free() {
    MarkItPreview {
        CropTray(
            aspect = CropAspect.Free,
            onAspectChange = {},
            onRotate = {},
            onFlip = {},
            onReset = {},
        )
    }
}

@Preview
@Composable
private fun Preview_CropTray_Square() {
    MarkItPreview {
        CropTray(
            aspect = CropAspect.Square,
            onAspectChange = {},
            onRotate = {},
            onFlip = {},
            onReset = {},
        )
    }
}
