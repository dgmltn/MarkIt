package com.dgmltn.markit.app.start

import android.text.format.DateUtils
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.tooling.preview.Preview
import com.dgmltn.markit.app.R
import com.dgmltn.markit.app.theme.MarkItPreview
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.ports.ExportKind
import kotlin.time.Clock
import kotlin.time.Duration.Companion.days
import kotlin.time.Instant

/** How and on which day an edit was exported, such as "Shared · Today". */
@Composable
fun ExportLabel(
    kind: ExportKind,
    at: Instant,
    modifier: Modifier = Modifier,
    style: TextStyle = MarkItTheme.typography.bodyStrong,
) {
    val day = remember(at) { relativeDay(at) }
    val how =
        when (kind) {
            ExportKind.Shared -> R.string.shared
            ExportKind.Saved -> R.string.saved
            ExportKind.Copied -> R.string.copied
        }
    Text(
        text = stringResource(R.string.exported_on, stringResource(how), day),
        modifier = modifier,
        color = Tokens.Text,
        style = style,
    )
}

private fun relativeDay(at: Instant): String =
    DateUtils.getRelativeTimeSpanString(
            at.toEpochMilliseconds(),
            Clock.System.now().toEpochMilliseconds(),
            DateUtils.DAY_IN_MILLIS,
        )
        .toString()

@Preview
@Composable
private fun Preview_ExportLabel_Today() {
    MarkItPreview { ExportLabel(ExportKind.Shared, Clock.System.now()) }
}

@Preview
@Composable
private fun Preview_ExportLabel_EarlierThisWeek() {
    MarkItPreview { ExportLabel(ExportKind.Copied, Clock.System.now() - 3.days) }
}
