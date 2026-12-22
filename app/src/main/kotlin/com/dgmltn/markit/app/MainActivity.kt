package com.dgmltn.markit.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts.PickVisualMedia
import androidx.activity.result.contract.ActivityResultContracts.RequestPermission
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.content.IntentCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import androidx.lifecycle.repeatOnLifecycle
import androidx.lifecycle.withResumed
import co.touchlab.kermit.Logger
import com.dgmltn.markit.app.editor.DiscardPrompt
import com.dgmltn.markit.app.editor.EditorScreen
import com.dgmltn.markit.app.start.PickPhotoScreen
import com.dgmltn.markit.app.start.StartScreen
import com.dgmltn.markit.app.start.embeddedPickerAvailable
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.ports.ExportKind
import kotlinx.collections.immutable.ImmutableList
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import org.koin.androidx.viewmodel.ext.android.viewModel

private val log = Logger.withTag("MainActivity")

class MainActivity : ComponentActivity() {
    private val viewModel: EditorViewModel by viewModel()
    private var pickerOpen = false

    /** The person backed out of the picker; picking again waits until that is settled. */
    private var pickCancelled = false

    /** The launcher icon was tapped during a pick, which closes the picker as if backed out of. */
    private var relaunchedWhilePicking = false

    private val picker =
        registerForActivityResult(PickVisualMedia()) { uri ->
            pickerOpen = false
            if (uri != null) {
                relaunchedWhilePicking = false
                openPhoto(uri)
            } else {
                pickCancelled = true
                viewModel.pickCancelled()
                finishIfStillPickingOnResume()
            }
        }

    private val storagePermission =
        registerForActivityResult(RequestPermission()) {
            viewModel.onIntent(EditorIntent.SaveToPhotos)
        }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
        )
        super.onCreate(savedInstanceState)
        pickerOpen = savedInstanceState?.getBoolean(PICKER_OPEN) == true
        val incoming = if (savedInstanceState == null) intent.sharedImage() else null
        incoming?.let(::keepAccess)
        viewModel.start(
            incoming = incoming?.let { ImageRef(it.toString()) },
            freshLaunch = savedInstanceState?.getBoolean(AT_START) ?: true,
            waiting = savedInstanceState?.getString(WAITING_INCOMING)?.let(::ImageRef),
        )
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect {
                    val waitsForPicker = it == ScreenState.Picking && !embeddedPickerAvailable()
                    if (waitsForPicker && !pickerOpen && !pickCancelled) pickPhoto()
                }
            }
        }
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.RESUMED) { viewModel.onResumed() }
        }
        lifecycleScope.launch { leaveAfter(viewModel.finished.filterNotNull().first()) }
        val discardAndPick = {
            viewModel.discardForPick()
            pickPhoto()
        }
        setContent {
            MarkItTheme {
                val state by viewModel.state.collectAsStateWithLifecycle()
                val recentEmoji by viewModel.recentEmoji.collectAsStateWithLifecycle()
                val swatches by viewModel.swatches.colors.collectAsStateWithLifecycle()
                MarkItContent(
                    state = state,
                    recentEmoji = recentEmoji,
                    swatches = swatches,
                    onReplaceSwatch = viewModel.swatches::replace,
                    onIntent = ::onEditorIntent,
                    onPickAgain = { if (viewModel.pickAgain()) pickPhoto() },
                    onClose = ::closeEditor,
                    onPickAnother = discardAndPick,
                    onDiscardForPick = discardAndPick,
                    onAcceptIncoming = viewModel::acceptIncoming,
                    onDismissIncoming = viewModel::dismissIncoming,
                    onKeepEditing = viewModel::keepEditing,
                    onPickPhoto = ::openPhoto,
                    onOpenPicker = ::pickPhoto,
                )
            }
        }
    }

    /**
     * The one editor is already running: a photo handed over by "Edit with" or "Share to" goes to
     * [EditorViewModel.receive]; a launcher start only brings the editor forward, and during a
     * pick, shows the picker again.
     */
    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        val uri = intent.sharedImage()
        if (uri == null) {
            if (pickerOpen || pickCancelled) relaunchedWhilePicking = true
            return
        }
        keepAccess(uri)
        viewModel.receive(ImageRef(uri.toString()))
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putBoolean(PICKER_OPEN, pickerOpen)
        val state = viewModel.state.value
        outState.putBoolean(
            AT_START,
            state is ScreenState.LastEdit || (state == ScreenState.Picking && !pickerOpen),
        )
        viewModel.waitingIncoming?.let { outState.putString(WAITING_INCOMING, it.uri) }
    }

    /**
     * Below API 29 saving needs the storage permission, so Save to Photos asks for it first. A
     * denied save still runs, fails to write, and shows its error in the share sheet.
     */
    private fun onEditorIntent(intent: EditorIntent) {
        if (intent == EditorIntent.SaveToPhotos && needsStoragePermission()) {
            storagePermission.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
        } else {
            viewModel.onIntent(intent)
        }
    }

    private fun needsStoragePermission(): Boolean =
        Build.VERSION.SDK_INT < Build.VERSION_CODES.Q &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) !=
                PackageManager.PERMISSION_GRANTED

    private fun pickPhoto() {
        pickerOpen = true
        pickCancelled = false
        picker.launch(PickVisualMediaRequest(PickVisualMedia.ImageOnly))
    }

    /**
     * A photo handed over while the picker is open closes the picker as cancelled, and its intent
     * may arrive after the cancel. Both land before the activity resumes, so only then is a
     * cancelled pick with nothing else to open taken as leaving, unless the launcher closed the
     * picker, when it opens again. After process death the restore may still be running then, so
     * the decision waits for it.
     */
    private fun finishIfStillPickingOnResume() {
        lifecycleScope.launch {
            withResumed {}
            val settled =
                viewModel.state.first { it != ScreenState.Starting && it != ScreenState.Loading }
            val relaunched = relaunchedWhilePicking
            relaunchedWhilePicking = false
            when {
                settled != ScreenState.Picking -> pickCancelled = false
                relaunched -> pickPhoto()
                else -> finish()
            }
        }
    }

    private fun openPhoto(uri: Uri) {
        keepAccess(uri)
        viewModel.open(ImageRef(uri.toString()))
    }

    /** Keeps read access to [uri] past this process, where the provider allows it. */
    private fun keepAccess(uri: Uri) {
        try {
            contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (e: SecurityException) {
            log.i { "Access to the photo lasts only while the app runs: ${e::class.simpleName}" }
        }
    }

    private fun closeEditor() {
        viewModel.close()
        finish()
    }

    private companion object {
        const val PICKER_OPEN = "pickerOpen"

        /** The start screen was showing, so coming back to it is a fresh launch again. */
        const val AT_START = "atStart"
        const val WAITING_INCOMING = "waitingIncoming"
    }
}

/**
 * Ends the visit once the edit is exported, leaving it stored. The message outlives the activity;
 * from Android 13 the system shows its own for a copy.
 */
private fun MainActivity.leaveAfter(export: ExportKind) {
    val message =
        when (export) {
            ExportKind.Shared -> null
            ExportKind.Saved -> R.string.saved_to_photos
            ExportKind.Copied ->
                R.string.copied.takeIf { Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU }
        }
    message?.let { Toast.makeText(applicationContext, it, Toast.LENGTH_SHORT).show() }
    finish()
}

/**
 * The photo handed over by "Edit with" or "Share to", if this launch carries one. A start from
 * Recents repeats the intent of the first one, whose photo was taken in then.
 */
internal fun Intent.sharedImage(): Uri? =
    when {
        flags and Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY != 0 -> null
        action == Intent.ACTION_EDIT -> data
        action == Intent.ACTION_SEND ->
            IntentCompat.getParcelableExtra(this, Intent.EXTRA_STREAM, Uri::class.java)
                ?: clipData?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.uri
        else -> null
    }

@Composable
private fun MarkItContent(
    state: ScreenState,
    recentEmoji: ImmutableList<String>,
    swatches: ImmutableList<ArgbColor>,
    onReplaceSwatch: (Int, ArgbColor) -> Unit,
    onIntent: (EditorIntent) -> Unit,
    onPickAgain: () -> Unit,
    onClose: () -> Unit,
    onPickAnother: () -> Unit,
    onDiscardForPick: () -> Unit,
    onAcceptIncoming: () -> Unit,
    onDismissIncoming: () -> Unit,
    onKeepEditing: () -> Unit,
    onPickPhoto: (Uri) -> Unit,
    onOpenPicker: () -> Unit,
) {
    when (state) {
        ScreenState.Starting,
        ScreenState.Loading -> Box(Modifier.fillMaxSize().background(Tokens.Background))
        ScreenState.Picking ->
            PickPhotoScreen(onPickPhoto = onPickPhoto, onOpenPicker = onOpenPicker)
        is ScreenState.LastEdit ->
            StartScreen(
                state = state,
                onKeepEditing = onKeepEditing,
                onPickPhoto = onPickPhoto,
                onOpenPicker = onOpenPicker,
            )
        is ScreenState.Editing ->
            EditorScreen(
                state = state,
                onIntent = onIntent,
                onClose = onClose,
                onPickAnother = onPickAnother,
                onAcceptIncoming = onAcceptIncoming,
                onDismissIncoming = onDismissIncoming,
                recentEmoji = recentEmoji,
                swatches = swatches,
                onReplaceSwatch = onReplaceSwatch,
            )
        is ScreenState.Unreadable -> {
            UnreadablePhoto(onPickAgain = onPickAgain)
            DiscardPrompt(
                incoming = state.incoming != null,
                leaving = state.askingToPick,
                onAcceptIncoming = onAcceptIncoming,
                onDismissIncoming = onDismissIncoming,
                onLeave = onDiscardForPick,
                onKeepEditing = onDismissIncoming,
            )
        }
    }
}
