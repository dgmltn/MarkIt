package com.dgmltn.markit.app.editor

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.theme.LocalAccent
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.geometry.Rect as GeometryRect
import com.dgmltn.markit.domain.geometry.Size
import kotlin.math.roundToInt
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf

private val BarShape = RoundedCornerShape(26.dp)
private val BarBackground = Tokens.Panel.copy(alpha = 0.94f)
private val BarShadowColor = Color.Black.copy(alpha = 0.45f)

/** One button on the floating bar. [active] shows it on the accent's tonal container. */
@Immutable
data class BarAction(
    val icon: ImageVector,
    val label: String,
    val onClick: () -> Unit,
    val enabled: Boolean = true,
    val active: Boolean = false,
)

/** The pill of 44dp icon buttons that floats by the selected mark. */
@Composable
fun FloatingActionBar(
    actions: ImmutableList<BarAction>,
    modifier: Modifier = Modifier,
) {
    val accent = LocalAccent.current
    Row(
        modifier =
            modifier
                .height(52.dp)
                .shadow(16.dp, BarShape, ambientColor = BarShadowColor, spotColor = BarShadowColor)
                .background(BarBackground, BarShape)
                .padding(4.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        for (action in actions) {
            val tint =
                when {
                    !action.enabled -> Tokens.Disabled
                    action.active -> accent.accent
                    else -> Tokens.Text
                }
            Box(
                modifier =
                    Modifier.size(44.dp)
                        .clip(CircleShape)
                        .background(if (action.active) accent.container else Color.Transparent)
                        .clickable(
                            enabled = action.enabled,
                            role = Role.Button,
                            onClick = action.onClick,
                        ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = action.icon,
                    contentDescription = action.label,
                    modifier = Modifier.size(22.dp),
                    tint = tint,
                )
            }
        }
    }
}

/**
 * Places [content] by [floatingBarOffset]: [gap] above the [selection], or below it, at least
 * [margin] inside these bounds and clear of [avoid]. Both rects are in this layout's own pixels.
 */
@Composable
fun FloatingBarPlacement(
    selection: Rect,
    avoid: Rect,
    gap: Dp,
    modifier: Modifier = Modifier,
    margin: Dp = 8.dp,
    content: @Composable () -> Unit,
) {
    Layout(content = content, modifier = modifier) { measurables, constraints ->
        val placeables = measurables.map { it.measure(Constraints()) }
        layout(constraints.maxWidth, constraints.maxHeight) {
            for (placeable in placeables) {
                val offset =
                    floatingBarOffset(
                        selection = selection.toGeometry(),
                        bar = Size(placeable.width.toFloat(), placeable.height.toFloat()),
                        canvas =
                            GeometryRect(
                                margin.toPx(),
                                margin.toPx(),
                                constraints.maxWidth - margin.toPx(),
                                constraints.maxHeight - margin.toPx(),
                            ),
                        avoid = avoid.toGeometry(),
                        gap = gap.toPx(),
                    )
                placeable.place(offset.x.roundToInt(), offset.y.roundToInt())
            }
        }
    }
}

private fun Rect.toGeometry() = GeometryRect(left, top, right, bottom)

@Preview
@Composable
private fun Preview_FloatingActionBar_Shape() {
    MarkItPreview {
        FloatingActionBar(
            persistentListOf(
                BarAction(MarkItIcons.CoverLine, "Line only", {}, enabled = false),
                BarAction(MarkItIcons.Duplicate, "Duplicate", {}),
                BarAction(MarkItIcons.BringToFront, "Bring to front", {}),
                BarAction(MarkItIcons.Trash, "Delete", {}),
            ),
        )
    }
}

@Preview
@Composable
private fun Preview_FloatingActionBar_EveryStartHead() {
    MarkItPreview {
        FloatingActionBar(
            persistentListOf(
                BarAction(MarkItIcons.StartHeadFilled, "Start head", {}),
                BarAction(MarkItIcons.StartHeadOpen, "Start head", {}),
                BarAction(MarkItIcons.StartHeadFilledReversed, "Start head", {}),
                BarAction(MarkItIcons.StartHeadOpenReversed, "Start head", {}),
                BarAction(MarkItIcons.StartHeadNone, "Start head", {}),
            ),
        )
    }
}

@Preview
@Composable
private fun Preview_FloatingActionBar_EveryEndHead() {
    MarkItPreview {
        FloatingActionBar(
            persistentListOf(
                BarAction(MarkItIcons.EndHeadFilled, "End head", {}),
                BarAction(MarkItIcons.EndHeadOpen, "End head", {}),
                BarAction(MarkItIcons.EndHeadFilledReversed, "End head", {}),
                BarAction(MarkItIcons.EndHeadOpenReversed, "End head", {}),
                BarAction(MarkItIcons.EndHeadNone, "End head", {}),
            ),
        )
    }
}

@Preview
@Composable
private fun Preview_FloatingActionBar_ArrowCurving() {
    MarkItPreview {
        FloatingActionBar(
            persistentListOf(
                BarAction(MarkItIcons.StartHeadNone, "Start head", {}),
                BarAction(MarkItIcons.Curve, "Curve", {}, active = true),
                BarAction(MarkItIcons.EndHeadFilled, "End head", {}),
                BarAction(MarkItIcons.Duplicate, "Duplicate", {}),
                BarAction(MarkItIcons.Trash, "Delete", {}),
            ),
        )
    }
}
