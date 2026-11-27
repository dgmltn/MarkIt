package com.dgmltn.markit.app.editor

import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.isImeVisible
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp

/**
 * An invisible field that owns the keyboard while a text mark is typed into; the mark itself shows
 * the text. Reports each change to [onTextChange], and [onKeyboardDismiss] once the keyboard that
 * opened for it closes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun TextEntry(
    initialText: String,
    onTextChange: (String) -> Unit,
    onKeyboardDismiss: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var field by remember {
        mutableStateOf(TextFieldValue(initialText, TextRange(initialText.length)))
    }
    val focus = remember { FocusRequester() }
    val keyboard = LocalSoftwareKeyboardController.current
    val imeVisible by rememberUpdatedState(WindowInsets.isImeVisible)
    val latestDismiss by rememberUpdatedState(onKeyboardDismiss)
    LaunchedEffect(Unit) {
        focus.requestFocus()
        keyboard?.show()
    }
    LaunchedEffect(Unit) {
        var opened = false
        snapshotFlow { imeVisible }
            .collect { visible -> if (visible) opened = true else if (opened) latestDismiss() }
    }
    BasicTextField(
        value = field,
        onValueChange = {
            val changed = it.text != field.text
            field = it
            if (changed) onTextChange(it.text)
        },
        modifier = modifier.size(1.dp).alpha(0f).focusRequester(focus),
    )
}
