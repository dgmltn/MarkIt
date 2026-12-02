package com.dgmltn.markit.app

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Bundle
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
import com.dgmltn.markit.app.theme.MarkItTheme
import com.dgmltn.markit.app.theme.Tokens
import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ImageRef
import kotlinx.collections.immutable.ImmutableList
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
            freshLaunch = savedInstanceState == null,
            waiting = savedInstanceState?.getString(WAITING_INCOMING)?.let(::ImageRef),
        )
        lifecycleScope.launch {
            repeatOnLifecycle(Lifecycle.State.STARTED) {
                viewModel.state.collect {
                    if (it == ScreenState.Picking && !pickerOpen && !pickCancelled) pickPhoto()
                }
            }
        }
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
        const val WAITING_INCOMING = "waitingIncoming"
    }
}

/** The photo handed over by "Edit with" or "Share to", if this launch carries one. */
internal fun Intent.sharedImage(): Uri? =
    when (action) {
        Intent.ACTION_EDIT -> data
        Intent.ACTION_SEND ->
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
) {
    when (state) {
        ScreenState.Starting,
        ScreenState.Picking,
        ScreenState.Loading -> Box(Modifier.fillMaxSize().background(Tokens.Background))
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
