package com.dgmltn.markit.app.theme

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import com.dgmltn.markit.app.R

private val GrabberColor = Color(0xFF3A3E45)

/** The drag handle at the top of a bottom sheet. */
@Composable
fun SheetGrabber(
    modifier: Modifier = Modifier,
) {
    val description = stringResource(R.string.drag_handle)
    Box(
        modifier
            .semantics { contentDescription = description }
            .padding(top = 10.dp, bottom = 12.dp)
            .size(width = 36.dp, height = 4.dp)
            .background(GrabberColor, RoundedCornerShape(2.dp)),
    )
}

@Preview
@Composable
private fun Preview_SheetGrabber() {
    MarkItPreview { SheetGrabber() }
}
