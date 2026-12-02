package com.dgmltn.markit.app

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import co.touchlab.kermit.Logger
import com.dgmltn.markit.domain.editor.ActionStatus
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.EditorState
import com.dgmltn.markit.domain.editor.initialEditorState
import com.dgmltn.markit.domain.editor.reduce
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.ports.Clipboard
import com.dgmltn.markit.domain.ports.DecodedImage
import com.dgmltn.markit.domain.ports.ImageExporter
import com.dgmltn.markit.domain.ports.ImageSaver
import com.dgmltn.markit.domain.ports.ImageSharer
import com.dgmltn.markit.domain.ports.ImageSource
import com.dgmltn.markit.domain.ports.ImageUnreadableException
import com.dgmltn.markit.domain.ports.PhotoAccess
import com.dgmltn.markit.domain.ports.RecentEmoji
import com.dgmltn.markit.domain.ports.SwatchColors
import com.dgmltn.markit.domain.ports.TextMeasurer
import java.io.IOException
import java.util.UUID
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

private val log = Logger.withTag("EditorViewModel")

sealed interface ScreenState {
    /** Nothing has been asked for yet. */
    data object Starting : ScreenState

    data object Picking : ScreenState

    data object Loading : ScreenState

    data class Editing(
        val editor: EditorState,
        val image: DecodedImage,
        val incoming: ImageRef? = null,
    ) : ScreenState

    /**
     * [ref] cannot be opened. [keepsEdit] when the stored edit of [ref] is kept for a later launch,
     * so an [incoming] photo waits to be asked about before it replaces that edit, and "Pick again"
     * asks first too while [askingToPick].
     */
    data class Unreadable(
        val ref: ImageRef?,
        val keepsEdit: Boolean = false,
        val incoming: ImageRef? = null,
        val askingToPick: Boolean = false,
    ) : ScreenState
}

/**
 * Holds the editor, keeps its committed document stored through [documents], runs the share sheet's
 * actions, and records each emoji placed from the sticker picker in [recents].
 */
@Suppress("LongParameterList")
class EditorViewModel(
    private val source: ImageSource,
    exporter: ImageExporter,
    saver: ImageSaver,
    sharer: ImageSharer,
    clipboard: Clipboard,
    private val documents: DocumentWriter,
    private val measurer: TextMeasurer,
    private val recents: RecentEmoji,
    private val access: PhotoAccess,
    swatchColors: SwatchColors,
) : ViewModel() {
    private val _state = MutableStateFlow<ScreenState>(ScreenState.Starting)
    val state: StateFlow<ScreenState> = _state.asStateFlow()

    /** The sticker picker's recent emoji, most recent first. */
    val recentEmoji: StateFlow<ImmutableList<String>> =
        recents.glyphs
            .map { it.toImmutableList() }
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(), persistentListOf())

    /** The colours the trays offer. */
    val swatches = Swatches(swatchColors, viewModelScope, ::onIntent)

    private val restorer = StoredEditRestorer(documents, source, access, swatches::load)
    private val shareActions =
        ShareActions(exporter, saver, sharer, clipboard, viewModelScope, ::onIntent)
    private var loadJob: Job? = null
    private var restoring = false

    /** The last photo [receive] took while a restore was running; it waits for the restore. */
    private var heldDuringRestore: ImageRef? = null

    /**
     * The unsaved edit the person agreed to discard for a pick, until the pick is backed out of or
     * the edit changes.
     */
    private var discarded: UnsavedEdit? = null

    /** The photo [loadJob] is opening, until it is open or has failed to. */
    private var loading: ImageRef? = null

    /** The committed document last stored as exported, so undoing back to it is exported again. */
    private var exported: EditorDocument? = null

    /** A photo handed over that has not been opened or dismissed yet, for [start] to take back. */
    val waitingIncoming: ImageRef?
        get() = heldDuringRestore ?: _state.value.incoming

    /**
     * Restores the stored edit, then takes [incoming], the photo the app was handed, as [receive]
     * does, so it asks before replacing unsaved edits. [freshLaunch] is false when the activity is
     * being recreated after process death. A fresh launch skips an edit that was exported and not
     * changed since, and picks a new photo instead. A stored photo that is gone or no longer
     * allowed is forgotten, and a fresh launch then picks a new one; any other read failure keeps
     * the edit for the next launch. [waiting] is the [waitingIncoming] photo from before process
     * death, which is asked about again. The photo held during the restore opens at once unless
     * there is an edit to ask about.
     */
    fun start(incoming: ImageRef?, freshLaunch: Boolean, waiting: ImageRef? = null) {
        if (_state.value != ScreenState.Starting) return
        heldDuringRestore = incoming ?: waiting
        shareActions.documentChanged()
        _state.value = ScreenState.Loading
        restoring = true
        loadJob = viewModelScope.launch {
            val restored = restorer.restore(freshLaunch)
            restoring = false
            val held = heldDuringRestore
            heldDuringRestore = null
            if (held != null && !restored.state.holdsEdit) {
                open(held)
            } else {
                exported = restored.exported
                _state.value = restored.state
                held?.let(::receive)
            }
        }
    }

    /**
     * Replaces whatever is open with [ref], dropping any load still in progress, once nothing
     * unsaved stands in the way. Unsaved edits, or a kept edit whose photo cannot be read now, are
     * replaced only after [discardForPick] or [acceptIncoming]; until then [ref] waits to be asked
     * about, as in [receive]. So the stored edit [ref] replaces was given up or had nothing
     * unsaved, and it is forgotten even when [ref] cannot be opened. A photo still loading for an
     * earlier call, or waiting to be asked about, is let go.
     */
    fun open(ref: ImageRef) {
        val current = _state.value
        val asking = current.asking(ref).takeIf { current.unsavedEdit != discarded }
        if (asking != null) {
            current.incomingReplacedBy(ref)?.let(access::release)
            _state.value = asking
            return
        }
        current.incomingReplacedBy(ref)?.let(access::release)
        discarded = null
        loading?.takeIf { it != ref && loadJob?.isActive == true }?.let(access::release)
        loadJob?.cancel()
        restoring = false
        heldDuringRestore = null
        shareActions.documentChanged()
        _state.value = ScreenState.Loading
        loading = ref
        exported = null
        loadJob = viewModelScope.launch {
            val replaced = documents.load()?.document?.source?.takeIf { it != ref }
            _state.value =
                try {
                    val image = source.load(ref)
                    val document = blankDocument(ref, image)
                    documents.save(document)
                    replaced?.let(access::release)
                    ScreenState.Editing(
                        initialEditorState(document, image.fullSize, swatches = swatches.load()),
                        image,
                    )
                } catch (e: ImageUnreadableException) {
                    log.w(e) { "Could not open the photo" }
                    documents.clear()
                    replaced?.let(access::release)
                    access.release(ref)
                    ScreenState.Unreadable(ref)
                }
            loading = null
        }
    }

    /**
     * Takes a photo handed over while the app runs. A text edit, sheet or drag or pinch of the crop
     * frame in progress ends first; then unsaved edits, or a kept edit whose photo cannot be read
     * now, keep [ref] waiting as the state's `incoming` for [acceptIncoming] or [dismissIncoming],
     * and otherwise [ref] opens at once. During a restore [ref] waits for it, so a restored edit is
     * asked about too. A photo that was waiting already is let go for [ref].
     */
    fun receive(ref: ImageRef) {
        if (restoring) {
            heldDuringRestore = ref
            return
        }
        (_state.value as? ScreenState.Editing)?.editor?.settlingIntents()?.forEach(::onIntent)
        val current = _state.value
        val asking = current.asking(ref)
        if (asking != null) {
            current.incomingReplacedBy(ref)?.let(access::release)
            _state.value = asking
        } else {
            open(ref)
        }
    }

    /**
     * Whether "Pick again" on a photo that cannot be opened may show the picker now. Over a kept
     * edit it first asks "Discard changes?" through [ScreenState.Unreadable.askingToPick].
     */
    fun pickAgain(): Boolean {
        val asking =
            (_state.value as? ScreenState.Unreadable)?.takeIf {
                it.keepsEdit && discarded != it.unsavedEdit
            }
        asking?.let { _state.value = it.copy(askingToPick = true) }
        return asking == null
    }

    /**
     * The person discarded the unsaved edit to pick another photo. The edit stays stored, and is
     * replaced when the picked photo opens; a pick that is backed out of leaves it as it is.
     */
    fun discardForPick() {
        val current = _state.value
        discarded = current.unsavedEdit
        if (current is ScreenState.Unreadable) _state.value = current.copy(askingToPick = false)
    }

    /** The person backed out of the picker, so a later pick asks about unsaved edits again. */
    fun pickCancelled() {
        discarded = null
    }

    /** Discards the current edit for the waiting incoming photo. */
    fun acceptIncoming() {
        val current = _state.value
        discarded = current.unsavedEdit
        current.incoming?.let(::open)
    }

    /** Keep editing: the prompt closes, and a photo that was waiting is let go. */
    fun dismissIncoming() {
        val current = _state.value
        val incoming = current.incoming
        _state.value =
            when (current) {
                is ScreenState.Editing -> current.copy(incoming = null)
                is ScreenState.Unreadable -> current.copy(incoming = null, askingToPick = false)
                else -> current
            }
        if (incoming != null && incoming != current.photo) access.release(incoming)
    }

    /** Forgets the stored edit, its photo and any photo waiting, for when the editor closes. */
    fun close() {
        documents.clear()
        val current = _state.value
        listOfNotNull(current.photo, current.incoming).distinct().forEach(access::release)
    }

    /**
     * [EditorIntent.ShareNow] is taken in only once the system share sheet has opened, and
     * [EditorIntent.ShareTargetChosen] only for the unchanged document that sheet was opened for. A
     * finished save or copy, or a target picked in the share sheet, stores the unchanged edit as
     * exported.
     */
    fun onIntent(intent: EditorIntent) {
        val editing = _state.value as? ScreenState.Editing ?: return
        if (!shareActions.takesIn(intent, editing.editor)) return
        val next = reduce(editing.editor, intent, measurer) { newId() }
        _state.value = editing.copy(editor = next)
        val committed = next.history.present
        if (committed != editing.editor.history.present) {
            discarded = null
            documents.save(committed, exported = committed == exported)
            shareActions.documentChanged()
        } else if (
            next.savedOrCopiedSince(editing.editor) || intent == EditorIntent.ShareTargetChosen
        ) {
            exported = committed
            documents.save(committed, exported = true)
        }
        shareActions.onReduced(intent, next)
        if (intent is EditorIntent.PlaceSticker) {
            viewModelScope.launch { recents.recordPlaced(intent.content) }
        }
        if (intent is EditorIntent.SelectTool) swatches.toolSelected(intent.tool)
    }
}

/**
 * Whether [editor] takes in [intent]: a share only once the system share sheet has opened, and a
 * picked target only for the unchanged document that sheet was opened for.
 */
private fun ShareActions.takesIn(intent: EditorIntent, editor: EditorState): Boolean =
    when (intent) {
        EditorIntent.ShareNow -> share(editor)
        EditorIntent.ShareTargetChosen -> sharedDocument == editor.history.present
        else -> true
    }

/** The photo shown or failing to open. */
private val ScreenState.photo: ImageRef?
    get() =
        when (this) {
            is ScreenState.Editing -> editor.document.source
            is ScreenState.Unreadable -> ref
            else -> null
        }

private val ScreenState.incoming: ImageRef?
    get() =
        when (this) {
            is ScreenState.Editing -> incoming
            is ScreenState.Unreadable -> incoming
            else -> null
        }

/** The edit that a new photo would lose. */
private sealed interface UnsavedEdit {
    /** The committed [document] of an edit with unsaved changes. */
    data class Changes(val document: EditorDocument) : UnsavedEdit

    /** A kept edit whose [photo] cannot be read now. */
    data class Kept(val photo: ImageRef) : UnsavedEdit
}

/** The edit that a new photo would lose here, or null when nothing would be lost. */
private val ScreenState.unsavedEdit: UnsavedEdit?
    get() =
        when (this) {
            is ScreenState.Editing ->
                UnsavedEdit.Changes(editor.history.present).takeIf { editor.isDirty }
            is ScreenState.Unreadable -> ref?.takeIf { keepsEdit }?.let(UnsavedEdit::Kept)
            else -> null
        }

/** The photo waiting here that [ref] takes the place of, when it is neither [ref] nor open. */
private fun ScreenState.incomingReplacedBy(ref: ImageRef): ImageRef? = incoming?.takeIf {
    it != ref && it != photo
}

/**
 * This state asking about [ref] before it replaces the edit, or null when nothing would be lost.
 */
private fun ScreenState.asking(ref: ImageRef): ScreenState? =
    when {
        unsavedEdit == null -> null
        this is ScreenState.Editing -> copy(incoming = ref)
        this is ScreenState.Unreadable -> copy(incoming = ref, askingToPick = false)
        else -> null
    }

/** The intents that end a text edit, sheet or crop drag or pinch in progress. */
private fun EditorState.settlingIntents(): List<EditorIntent> =
    listOfNotNull(
        EditorIntent.FinishTextEdit.takeIf { editingText != null },
        EditorIntent.DismissSheet.takeIf { sheet != null },
        EditorIntent.SettleCrop.takeIf { crop != null },
    )

/** An edit is open, or kept for later while its photo cannot be read. */
private val ScreenState.holdsEdit: Boolean
    get() = this is ScreenState.Editing || (this is ScreenState.Unreadable && keepsEdit)

/**
 * Whether reducing [before] to this finished a save or copy, which is when the reducer marks the
 * document clean.
 */
private fun EditorState.savedOrCopiedSince(before: EditorState): Boolean =
    share.save.finishedSince(before.share.save) || share.copy.finishedSince(before.share.copy)

private fun ActionStatus.finishedSince(before: ActionStatus): Boolean =
    this == ActionStatus.Done && before != ActionStatus.Done

/** Records the placed [content], logging rather than failing when it cannot be stored. */
private suspend fun RecentEmoji.recordPlaced(content: StickerContent) {
    val glyph =
        when (content) {
            is StickerContent.Emoji -> content.glyph
        }
    try {
        record(glyph)
    } catch (e: IOException) {
        log.w(e) { "Could not store the recent emoji" }
    }
}

private fun newId(): MarkId = MarkId(UUID.randomUUID().toString())
