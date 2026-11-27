package com.dgmltn.markit.domain.editor

/**
 * Save and Copy wait for the export. A result arriving for an action that is no longer working,
 * because the document changed meanwhile, is dropped.
 */
internal fun EditorState.shareIntent(intent: EditorIntent.ShareIntent): EditorState =
    when (intent) {
        EditorIntent.OpenShare -> openShare()
        is EditorIntent.ExportFinished -> withShare { exportFinished(intent) }
        EditorIntent.RetryExport ->
            withShare {
                if (export == ActionStatus.Failed) copy(export = ActionStatus.Working) else this
            }
        EditorIntent.ShareNow,
        EditorIntent.ShareTargetChosen ->
            if (intent == SharingMarksClean && share.export == ActionStatus.Done) markedClean()
            else this
        EditorIntent.SaveToPhotos -> withShare { copy(save = save.startedIf(isExported)) }
        is EditorIntent.SaveFinished -> actionFinished(share.save, intent.ok) { copy(save = it) }
        EditorIntent.SaveFeedbackEnded -> withShare { copy(save = save.withoutDone()) }
        EditorIntent.CopyImage -> withShare { copy(copy = copy.startedIf(isExported)) }
        is EditorIntent.CopyFinished -> actionFinished(share.copy, intent.ok) { copy(copy = it) }
        EditorIntent.CopyFeedbackEnded -> withShare { copy(copy = copy.withoutDone()) }
    }

/**
 * The share intent that marks the document clean in memory: sharing counts as soon as the system
 * share sheet opens. [EditorIntent.ShareTargetChosen] would count it only once a target is picked.
 */
private val SharingMarksClean: EditorIntent.ShareIntent = EditorIntent.ShareNow

/** A changed committed document makes any export, save or copy stale. */
internal fun EditorState.withShareResetIfEdited(before: EditorState): EditorState =
    if (history.present != before.history.present) copy(share = ShareState()) else this

/** A save or copy still working when the sheet closed carries on and still reports back. */
private fun EditorState.openShare(): EditorState {
    val reopened =
        share.copy(
            export =
                if (share.export == ActionStatus.Done) ActionStatus.Done else ActionStatus.Working,
            save = share.save.withoutDone(),
            copy = share.copy.withoutDone(),
            sourceUnreadable = false,
        )
    return withoutStylePreview().copy(sheet = Sheet.Share, share = reopened)
}

private fun ShareState.exportFinished(intent: EditorIntent.ExportFinished): ShareState =
    if (export == ActionStatus.Working) {
        copy(
            export = intent.ok.toStatus(),
            sourceUnreadable = !intent.ok && intent.sourceUnreadable,
        )
    } else {
        this
    }

private val ShareState.isExported: Boolean
    get() = export == ActionStatus.Done

/** Ends a save or copy at [status]; one that succeeds marks the document clean. */
private inline fun EditorState.actionFinished(
    status: ActionStatus,
    ok: Boolean,
    update: ShareState.(ActionStatus) -> ShareState,
): EditorState {
    if (status != ActionStatus.Working) return this
    val finished = copy(share = share.update(ok.toStatus()))
    return if (ok) finished.markedClean() else finished
}

private inline fun EditorState.withShare(edit: ShareState.() -> ShareState): EditorState =
    copy(share = share.edit())

private fun EditorState.markedClean(): EditorState = copy(cleanDocument = history.present)

private fun ActionStatus.startedIf(ready: Boolean): ActionStatus =
    if (ready) ActionStatus.Working else this

private fun Boolean.toStatus(): ActionStatus = if (this) ActionStatus.Done else ActionStatus.Failed

private fun ActionStatus.withoutDone(): ActionStatus =
    if (this == ActionStatus.Done) ActionStatus.Idle else this
