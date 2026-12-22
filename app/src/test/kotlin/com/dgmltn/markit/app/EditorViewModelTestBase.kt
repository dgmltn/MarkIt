package com.dgmltn.markit.app

import com.dgmltn.markit.domain.editor.EditorIntent
import com.dgmltn.markit.domain.editor.EditorState
import com.dgmltn.markit.domain.editor.Tool
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.ports.Clipboard
import com.dgmltn.markit.domain.ports.DEFAULT_SWATCHES
import com.dgmltn.markit.domain.ports.DecodedImage
import com.dgmltn.markit.domain.ports.DocumentStore
import com.dgmltn.markit.domain.ports.ExportStamp
import com.dgmltn.markit.domain.ports.ExportedImage
import com.dgmltn.markit.domain.ports.ImageExporter
import com.dgmltn.markit.domain.ports.ImageFormat
import com.dgmltn.markit.domain.ports.ImageSaver
import com.dgmltn.markit.domain.ports.ImageSharer
import com.dgmltn.markit.domain.ports.ImageSource
import com.dgmltn.markit.domain.ports.PhotoAccess
import com.dgmltn.markit.domain.ports.PixelHandle
import com.dgmltn.markit.domain.ports.RecentEmoji
import com.dgmltn.markit.domain.ports.SavedUri
import com.dgmltn.markit.domain.ports.StoredEdit
import com.dgmltn.markit.domain.ports.SwatchColors
import com.dgmltn.markit.domain.ports.withRecent
import com.dgmltn.markit.domain.ports.withSwatch
import java.io.IOException
import kotlin.test.AfterTest
import kotlin.test.BeforeTest
import kotlin.test.assertIs
import kotlin.time.Clock
import kotlin.time.Instant
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.setMain

/** A view model over fake ports, on a test main dispatcher. */
@OptIn(ExperimentalCoroutinesApi::class)
internal abstract class EditorViewModelTestBase {
    protected val dispatcher = StandardTestDispatcher()
    protected val ref = ImageRef("content://photo")
    protected val fullSize = Size(4000f, 3000f)
    protected val decoded = DecodedImage(ref, fullSize, ImageFormat.Jpeg, object : PixelHandle {})
    protected val blank = EditorDocument(ref, ImageTransform.full(fullSize), emptyList())
    protected val now = Instant.parse("2026-12-21T12:00:00Z")
    protected val stroke =
        StrokeMark(
            id = MarkId("stroke"),
            points = listOf(Point(-10f, 0f), Point(10f, 0f)),
            color = ArgbColor.White,
            width = 8f,
            fill = false,
            transform = Transform2D(Point(500f, 500f)),
        )

    @BeforeTest
    fun setUp() {
        Dispatchers.setMain(dispatcher)
    }

    @AfterTest
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** Opens the share sheet, waits for the export, then runs [action]. */
    protected fun TestScope.share(vm: EditorViewModel, action: EditorIntent) {
        vm.onIntent(EditorIntent.OpenShare)
        runCurrent()
        vm.onIntent(action)
        runCurrent()
    }

    protected val EditorViewModel.editor: EditorState
        get() = assertIs<ScreenState.Editing>(state.value).editor

    /** Holds the store's first call until [gate] opens. */
    protected fun gateFirst(gate: CompletableDeferred<Unit>): suspend () -> Unit {
        var calls = 0
        return { if (calls++ == 0) gate.await() }
    }

    protected fun drawStroke(vm: EditorViewModel) {
        vm.onIntent(EditorIntent.SelectTool(Tool.Pen))
        vm.onIntent(EditorIntent.DragStart(Point(100f, 100f)))
        vm.onIntent(EditorIntent.DragMove(Point(800f, 600f)))
        vm.onIntent(EditorIntent.DragEnd)
    }

    protected fun TestScope.openedViewModel(
        store: DocumentStore = FakeDocumentStore(),
        ports: SharePorts = SharePorts(),
        recents: RecentEmoji = FakeRecentEmoji(),
        access: PhotoAccess = FakePhotoAccess(),
        swatches: SwatchColors = FakeSwatchColors(),
    ): EditorViewModel {
        val vm = viewModel(FakeImageSource { decoded }, store, ports, recents, access, swatches)
        vm.open(ref)
        runCurrent()
        return vm
    }

    /** One writer per store, as the app has one for its one store. */
    protected val writers = mutableMapOf<DocumentStore, DocumentWriter>()

    @Suppress("LongParameterList")
    protected fun TestScope.viewModel(
        source: ImageSource,
        store: DocumentStore = FakeDocumentStore(),
        ports: SharePorts = SharePorts(),
        recents: RecentEmoji = FakeRecentEmoji(),
        access: PhotoAccess = FakePhotoAccess(),
        swatches: SwatchColors = FakeSwatchColors(),
    ) =
        EditorViewModel(
            source = source,
            exporter = ports.exporter,
            saver = ports.saver,
            sharer = ports.sharer,
            clipboard = ports.clipboard,
            documents = writers.getOrPut(store) { DocumentWriter(store, backgroundScope) },
            measurer = { text, _, fontSize -> Size(text.length * fontSize, fontSize) },
            recents = recents,
            access = access,
            swatchColors = swatches,
            clock =
                object : Clock {
                    override fun now() = now
                },
        )
}

internal class FakeImageSource(private val load: suspend (ImageRef) -> DecodedImage) : ImageSource {
    override suspend fun load(ref: ImageRef): DecodedImage = load.invoke(ref)
}

/** Runs [before] ahead of every save, load and clear. */
internal class FakeDocumentStore(
    stored: EditorDocument? = null,
    private val before: suspend () -> Unit = {},
    exported: Boolean = false,
    stamp: ExportStamp? = null,
) : DocumentStore {
    private var edit: StoredEdit? = stored?.let { StoredEdit(it, exported, stamp) }

    /** What is stored, without waiting on [before]. */
    fun stored(): StoredEdit? = edit

    override suspend fun save(edit: StoredEdit) {
        before()
        this.edit = edit
    }

    override suspend fun load(): StoredEdit? {
        before()
        return edit
    }

    override suspend fun clear() {
        before()
        edit = null
    }
}

/** Records each photo kept and released; [copy] stands for the time a copy takes. */
internal class FakePhotoAccess(
    private val copy: suspend (ImageRef) -> Unit = {},
) : PhotoAccess {
    val kept = mutableListOf<ImageRef>()
    val keptBesides = mutableListOf<ImageRef?>()
    val released = mutableListOf<ImageRef>()
    val keptOnly = mutableListOf<ImageRef?>()

    override suspend fun keep(ref: ImageRef, besides: ImageRef?) {
        kept += ref
        keptBesides += besides
        copy(ref)
    }

    override fun keepOnly(ref: ImageRef?) {
        keptOnly += ref
    }

    override fun release(ref: ImageRef) {
        released += ref
    }
}

internal class SharePorts(
    val exporter: ImageExporter = FakeExporter(),
    val saver: ImageSaver = FakeSaver(),
    val sharer: ImageSharer = FakeSharer(),
    val clipboard: Clipboard = FakeClipboard(),
)

/** Counts renders; [render] decides each one's outcome. */
internal class FakeExporter(
    private val render: suspend (EditorDocument) -> ExportedImage = { exportedImage(it) },
) : ImageExporter {
    val rendered = mutableListOf<EditorDocument>()

    override suspend fun render(doc: EditorDocument): ExportedImage {
        rendered += doc
        return render.invoke(doc)
    }
}

internal fun exportedImage(doc: EditorDocument) =
    ExportedImage("/cache/share/${doc.marks.size}.jpg", "image/jpeg", 4000, 3000)

internal class FakeSaver(
    private val save: suspend (ExportedImage) -> SavedUri = {
        SavedUri("content://saved/${it.path}")
    },
) : ImageSaver {
    val saved = mutableListOf<ExportedImage>()

    override suspend fun saveToGallery(img: ExportedImage): SavedUri {
        saved += img
        return save(img)
    }
}

/** [choose] stands for the person picking a target in the share sheet. */
internal class FakeSharer : ImageSharer {
    val shared = mutableListOf<ExportedImage>()
    override val targetsChosen = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override fun share(img: ExportedImage) {
        shared += img
    }

    fun choose() {
        targetsChosen.tryEmit(Unit)
    }
}

internal class FakeClipboard : Clipboard {
    val copied = mutableListOf<ExportedImage>()

    override fun copy(img: ExportedImage) {
        copied += img
    }
}

/** Recents in memory; [failing] makes every record throw as an unwritable store does. */
internal class FakeRecentEmoji(
    initial: List<String> = emptyList(),
    private val failing: Boolean = false,
) : RecentEmoji {
    override val glyphs = MutableStateFlow(initial)

    override suspend fun record(glyph: String) {
        if (failing) throw IOException("No room")
        glyphs.value = glyphs.value.withRecent(glyph)
    }
}

/** Swatches in memory; [failing] makes every write throw as an unwritable store does. */
internal class FakeSwatchColors(
    seen: Boolean = true,
    private val failing: Boolean = false,
) : SwatchColors {
    override val colors = MutableStateFlow(DEFAULT_SWATCHES)
    override val hintSeen = MutableStateFlow(seen)

    override suspend fun replace(index: Int, color: ArgbColor) {
        if (failing) throw IOException("No room")
        colors.value = colors.value.withSwatch(index, color)
    }

    override suspend fun markHintSeen() {
        if (failing) throw IOException("No room")
        hintSeen.value = true
    }
}
