package com.dgmltn.markit.app.tray

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.indication
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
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
import com.dgmltn.markit.domain.editor.Palette
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.TextStyleKind

/** The Text tray: colour swatches above the Plain / Box / Outline control and Delete. */
@Composable
fun TextTray(
    color: ArgbColor,
    style: TextStyleKind,
    canDelete: Boolean,
    onColorChange: (ArgbColor) -> Unit,
    onStyleChange: (TextStyleKind) -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var pickingColor by rememberSaveable { mutableStateOf(false) }
    Column(modifier = modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(6.dp)) {
        ColorRow(
            selected = color,
            onSelect = onColorChange,
            onCustomColor = { pickingColor = true },
        )
        Row(
            modifier = Modifier.fillMaxWidth().height(44.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            StyleSegments(selected = style, onSelect = onStyleChange)
            Spacer(Modifier.weight(1f))
            Box(
                modifier =
                    Modifier.size(44.dp)
                        .clip(CircleShape)
                        .background(Tokens.NeutralContainer)
                        .clickable(enabled = canDelete, role = Role.Button, onClick = onDelete),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MarkItIcons.Trash,
                    contentDescription = stringResource(R.string.delete_text),
                    modifier = Modifier.size(22.dp),
                    tint = if (canDelete) Tokens.Text else Tokens.Disabled,
                )
            }
        }
    }
    if (pickingColor) {
        ColorPickerDialog(
            initial = color,
            onConfirm = {
                onColorChange(it)
                pickingColor = false
            },
            onDismiss = { pickingColor = false },
        )
    }
}

@Composable
private fun StyleSegments(
    selected: TextStyleKind,
    onSelect: (TextStyleKind) -> Unit,
) {
    Row(
        modifier =
            Modifier.height(44.dp)
                .background(Tokens.NeutralContainer, RoundedCornerShape(14.dp))
                .padding(horizontal = 4.dp)
                .selectableGroup(),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (kind in TextStyleKind.entries) {
            val isSelected = kind == selected
            val interaction = remember { MutableInteractionSource() }
            Box(
                modifier =
                    Modifier.fillMaxHeight()
                        .selectable(
                            selected = isSelected,
                            interactionSource = interaction,
                            indication = null,
                            role = Role.RadioButton,
                            onClick = { onSelect(kind) },
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier =
                        Modifier.height(36.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .indication(interaction, ripple())
                            .background(
                                if (isSelected) Tokens.Text else Color.Transparent,
                                RoundedCornerShape(10.dp),
                            )
                            .padding(horizontal = 18.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = stringResource(kind.label),
                        color = if (isSelected) Tokens.Background else Tokens.Text,
                        fontSize = 14.sp,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@get:StringRes
private val TextStyleKind.label: Int
    get() =
        when (this) {
            TextStyleKind.Plain -> R.string.text_plain
            TextStyleKind.Box -> R.string.text_box
            TextStyleKind.Outline -> R.string.text_outline
        }

@Preview
@Composable
private fun Preview_TextTray_Box() {
    MarkItPreview {
        TextTray(
            color = Palette.Yellow,
            style = TextStyleKind.Box,
            canDelete = true,
            onColorChange = {},
            onStyleChange = {},
            onDelete = {},
        )
    }
}

@Preview
@Composable
private fun Preview_TextTray_NothingToDelete() {
    MarkItPreview {
        TextTray(
            color = Palette.White,
            style = TextStyleKind.Plain,
            canDelete = false,
            onColorChange = {},
            onStyleChange = {},
            onDelete = {},
        )
    }
}
