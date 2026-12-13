package com.dgmltn.markit.app.sticker

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.icons.MarkItIcons
import com.dgmltn.markit.app.theme.LocalAccent
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.app.theme.Tokens

/** The sticker picker's search field, with a clear button while [query] is not empty. */
@Composable
fun StickerSearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val label = stringResource(R.string.search_emoji)
    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .height(44.dp)
                .background(Tokens.NeutralContainer, CircleShape)
                .padding(start = 16.dp, end = if (query.isEmpty()) 16.dp else 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            imageVector = MarkItIcons.Search,
            contentDescription = null,
            modifier = Modifier.size(20.dp),
            tint = Tokens.Muted,
        )
        BasicTextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f).semantics { contentDescription = label },
            singleLine = true,
            textStyle = MarkItTheme.typography.body.copy(color = Tokens.Text),
            cursorBrush = SolidColor(LocalAccent.current.accent),
            decorationBox = { field ->
                Box(contentAlignment = Alignment.CenterStart) {
                    if (query.isEmpty())
                        Text(label, color = Tokens.Muted, style = MarkItTheme.typography.body)
                    field()
                }
            },
        )
        if (query.isNotEmpty()) ClearButton(onClick = { onQueryChange("") })
    }
}

@Composable
private fun ClearButton(
    onClick: () -> Unit,
) {
    val label = stringResource(R.string.clear_search)
    Box(
        modifier =
            Modifier.size(44.dp)
                .clip(CircleShape)
                .clickable(role = Role.Button, onClick = onClick)
                .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = MarkItIcons.Close,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = Tokens.Muted,
        )
    }
}

@Preview
@Composable
private fun Preview_StickerSearchField_Empty() {
    MarkItPreview { StickerSearchField(query = "", onQueryChange = {}) }
}

@Preview
@Composable
private fun Preview_StickerSearchField_WithQuery() {
    MarkItPreview { StickerSearchField(query = "space", onQueryChange = {}) }
}
