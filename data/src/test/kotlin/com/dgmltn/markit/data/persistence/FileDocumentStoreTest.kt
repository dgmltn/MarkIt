package com.dgmltn.markit.data.persistence

import com.dgmltn.markit.data.assertCarriesNoPathOrUri
import com.dgmltn.markit.domain.geometry.CropBox
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.Cover
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StickerOutline
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.TextStyleKind
import com.dgmltn.markit.domain.model.withCover
import com.dgmltn.markit.domain.ports.ExportKind
import com.dgmltn.markit.domain.ports.ExportStamp
import com.dgmltn.markit.domain.ports.StoredEdit
import java.io.File
import java.io.IOException
import kotlin.io.path.createTempDirectory
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Instant
import kotlinx.coroutines.test.runTest

class FileDocumentStoreTest {
    private val dir = createTempDirectory("document-store-test").toFile()
    private val file = File(dir, "document.json")
    private val store = FileDocumentStore(file)

    @AfterTest
    fun tearDown() {
        dir.deleteRecursively()
    }

    @Test
    fun aSavedDocumentLoadsBackEqual() = runTest {
        store.save(StoredEdit(document))

        assertEquals(StoredEdit(document), store.load())
    }

    @Test
    fun anExportedEditLoadsBackExported() = runTest {
        store.save(StoredEdit(document, exported = true))

        assertEquals(StoredEdit(document, exported = true), store.load())
    }

    @Test
    fun anExportStampSurvivesAReload() = runTest {
        for (kind in ExportKind.entries) {
            val edit =
                StoredEdit(
                    document,
                    exported = true,
                    stamp = ExportStamp(kind, Instant.parse("2026-12-21T12:00:00.123Z")),
                )

            store.save(edit)

            assertEquals(edit, store.load())
        }
    }

    @Test
    fun anExportedEditFromAnEarlierBuildLoadsWithNoStamp() = runTest {
        file.writeText(storedExport(""""exported":true"""))

        val stored = store.load()

        assertEquals(true, stored?.exported)
        assertNull(stored?.stamp)
    }

    @Test
    fun anUnknownExportKindLoadsWithNoStamp() = runTest {
        file.writeText(
            storedExport(""""exported":true,"exportedAs":"printed","exportedAt":1797854400000"""),
        )

        val stored = store.load()

        assertEquals(true, stored?.exported)
        assertNull(stored?.stamp)
        assertTrue(file.exists())
    }

    @Test
    fun anExportTimeThatIsNoNumberLoadsWithNoStamp() = runTest {
        file.writeText(
            storedExport(""""exported":true,"exportedAs":"saved","exportedAt":{"day":1}"""),
        )

        val stored = store.load()

        assertEquals(true, stored?.exported)
        assertNull(stored?.stamp)
    }

    @Test
    fun aDocumentStoredByAnEarlierBuildLoadsAsNotExported() = runTest {
        file.writeText(storedSticker("""{"type":"$EMOJI","glyph":"👀"}"""))

        assertEquals(false, store.load()?.exported)
    }

    @Test
    fun aStrokeStoredBeforeBlurInkLoadsAsPaint() = runTest {
        file.writeText(
            """{"source":"content://photo","transform":{"crop":{"center":{"x":200.0,"y":150.0},""" +
                """"width":400.0,"height":300.0}},"marks":[{"type":"$MODEL.StrokeMark",""" +
                """"id":"stroke","points":[{"x":-10.0,"y":0.0},{"x":10.0,"y":0.0}],""" +
                """"color":-50384,"width":16.0,"fill":false,""" +
                """"transform":{"translation":{"x":100.0,"y":70.0}}}]}""",
        )

        val stroke = store.load()?.document?.marks?.single() as StrokeMark
        assertFalse(stroke.blur)
        assertFalse(stroke.invert)
    }

    @Test
    fun anInvertedStrokeLoadsBackInverted() = runTest {
        val inverted =
            document.copy(
                marks =
                    document.marks.map {
                        if (it is StrokeMark) it.withCover(Cover.Outside) else it
                    },
            )

        store.save(StoredEdit(inverted))

        assertEquals(StoredEdit(inverted), store.load())
    }

    @Test
    fun aBlurStrokeLoadsBackAsBlur() = runTest {
        val blurred =
            document.copy(
                marks = document.marks.map { if (it is StrokeMark) it.copy(blur = true) else it },
            )

        store.save(StoredEdit(blurred))

        assertEquals(StoredEdit(blurred), store.load())
    }

    @Test
    fun clearLeavesNothingToLoad() = runTest {
        store.save(StoredEdit(document))

        store.clear()

        assertNull(store.load())
    }

    @Test
    fun aSaveThatCannotBeWrittenFailsWithoutThePath() = runTest {
        val blocked = File(dir, "not-a-directory").apply { writeText("a file") }
        val store = FileDocumentStore(File(blocked, "document.json"))

        val failure = assertFailsWith<IOException> { store.save(StoredEdit(document)) }

        assertCarriesNoPathOrUri(failure)
    }

    @Test fun nothingSavedLoadsAsNull() = runTest { assertNull(store.load()) }

    @Test
    fun aCorruptFileLoadsAsNull() = runTest {
        file.writeText("{\"source\": 12, \"marks\": [")

        assertNull(store.load())
    }

    @Test
    fun aStoredStickerOfARemovedKindLoadsAsNullAndIsForgotten() = runTest {
        file.writeText(storedSticker("""{"type":"$CALLOUT","kind":"Two"}"""))

        assertNull(store.load())
        assertFalse(file.exists())
    }

    @Test
    fun theSameStoredStickerWithAnEmojiLoads() = runTest {
        file.writeText(storedSticker("""{"type":"$EMOJI","glyph":"👀"}"""))

        assertEquals(
            StickerContent.Emoji("👀"),
            (store.load()?.document?.marks?.single() as StickerMark).content,
        )
    }

    /** A stored document with no marks and the [keys] of its export beside its own. */
    private fun storedExport(keys: String) =
        """{"source":"content://photo","transform":{"crop":{"center":{"x":200.0,"y":150.0},""" +
            """"width":400.0,"height":300.0}},"marks":[],$keys}"""

    /** A document as an earlier build wrote it, holding one sticker of [content]. */
    private fun storedSticker(content: String) =
        """{"source":"content://photo","transform":{"crop":{"center":{"x":200.0,"y":150.0},""" +
            """"width":400.0,"height":300.0}},"marks":[{"type":"$STICKER","id":"sticker",""" +
            """"content":$content,"outline":{"width":4.0},"size":96.0,""" +
            """"transform":{"translation":{"x":100.0,"y":70.0}},"flipped":false}]}"""

    private val document =
        EditorDocument(
            source = ImageRef("content://media/picker/0/1234"),
            transform =
                ImageTransform(
                    crop = CropBox(Point(500f, 400f), 600f, 300f),
                    rotationDegrees = 12.5f,
                    flipH = true,
                ),
            marks =
                listOf(
                    StrokeMark(
                        id = MarkId("stroke"),
                        points = listOf(Point(-10f, -10f), Point(0f, 10f), Point(10f, -10f)),
                        color = ArgbColor(0xFFFF3B30.toInt()),
                        width = 16f,
                        fill = true,
                        transform = Transform2D(Point(300f, 300f), 1.5f, 0.75f, 30f),
                    ),
                    ArrowMark(
                        id = MarkId("arrow"),
                        start = Point(10f, 20f),
                        end = Point(200f, 220f),
                        bend = Point(150f, 40f),
                        head = ArrowHead.Open,
                        color = ArgbColor(0xFFFFD60A.toInt()),
                        width = 12f,
                        startHead = ArrowHead.Filled,
                    ),
                    TextMark(
                        id = MarkId("text"),
                        text = "Check this roof!\nSecond line",
                        style = TextStyleKind.Outline,
                        color = ArgbColor.White,
                        fontSize = 60f,
                        transform = Transform2D(Point(400f, 100f), rotationDegrees = -6f),
                    ),
                    StickerMark(
                        id = MarkId("emoji"),
                        content = StickerContent.Emoji("👀"),
                        outline = StickerOutline(enabled = true, width = 10f),
                        size = 192f,
                        transform = Transform2D(Point(640f, 580f), rotationDegrees = 8f),
                        flipped = true,
                    ),
                    StickerMark(
                        id = MarkId("speech"),
                        content = StickerContent.Emoji("💬"),
                        outline =
                            StickerOutline(enabled = false, ArgbColor(0xFF000000.toInt()), 4f),
                        size = 96f,
                        transform = Transform2D(Point(100f, 700f)),
                        flipped = false,
                    ),
                ),
        )

    private companion object {
        const val MODEL = "com.dgmltn.markit.domain.model"
        const val STICKER = "$MODEL.StickerMark"
        const val EMOJI = "$MODEL.StickerContent.Emoji"
        const val CALLOUT = "$MODEL.StickerContent.Callout"
    }
}
