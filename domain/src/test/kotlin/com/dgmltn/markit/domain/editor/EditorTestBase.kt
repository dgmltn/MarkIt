package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.marks.HandleKind
import com.dgmltn.markit.domain.marks.selectionHandles
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.ArrowHead
import com.dgmltn.markit.domain.model.ArrowMark
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import com.dgmltn.markit.domain.model.Mark
import com.dgmltn.markit.domain.model.MarkId
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StickerOutline
import com.dgmltn.markit.domain.model.StrokeMark
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.TextStyleKind
import com.dgmltn.markit.domain.ports.TextMeasurer

/**
 * An editor on a 1000x800 image at 2 image px per dp, holding a closed square stroke, an arrow, a
 * text mark and a sticker, in that order.
 */
internal abstract class EditorTestBase {
    protected val imageSize = Size(1000f, 800f)
    protected val pxPerDp = 2f

    protected val measurer = TextMeasurer { text, _, fontSize ->
        Size(text.length * fontSize * 0.6f, fontSize)
    }

    /** A 200x200 square through nine points, centred on (500, 400). */
    protected val square =
        StrokeMark(
            id = MarkId("square"),
            points =
                listOf(
                    Point(-100f, -100f),
                    Point(0f, -100f),
                    Point(100f, -100f),
                    Point(100f, 0f),
                    Point(100f, 100f),
                    Point(0f, 100f),
                    Point(-100f, 100f),
                    Point(-100f, 0f),
                    Point(-100f, -96f),
                ),
            color = ArgbColor.White,
            width = 10f,
            fill = false,
            transform = Transform2D(Point(500f, 400f)),
        )

    protected val arrow =
        ArrowMark(
            id = MarkId("arrow"),
            start = Point(100f, 150f),
            end = Point(300f, 150f),
            bend = null,
            head = ArrowHead.Filled,
            color = ArgbColor.White,
            width = 10f,
        )

    protected val text =
        TextMark(
            id = MarkId("text"),
            text = "Hi",
            style = TextStyleKind.Box,
            color = ArgbColor.White,
            fontSize = 60f,
            transform = Transform2D(Point(300f, 600f)),
        )

    protected val sticker =
        StickerMark(
            id = MarkId("sticker"),
            content = StickerContent.Emoji("✅"),
            outline = StickerOutline(width = 10f),
            size = 100f,
            transform = Transform2D(Point(800f, 300f)),
            flipped = false,
        )

    /** On the square's left edge, clear of its handles. */
    protected val squareEdge = Point(400f, 350f)

    protected val emptyPoint = Point(800f, 700f)

    private var nextId = 0

    protected fun document(
        marks: List<Mark> = listOf(square, arrow, text, sticker),
        transform: ImageTransform = ImageTransform.full(imageSize),
    ) = EditorDocument(ImageRef("content://photo"), transform, marks)

    protected fun initial(
        tool: Tool = Tool.Pen,
        document: EditorDocument = document(),
    ): EditorState =
        initialEditorState(document, imageSize)
            .apply(EditorIntent.ViewportChanged(pxPerDp), EditorIntent.SelectTool(tool))
            .copy(sheet = null)

    protected fun reduce(state: EditorState, intent: EditorIntent): EditorState =
        reduce(state, intent, measurer) { MarkId("m${nextId++}") }

    protected fun EditorState.apply(vararg intents: EditorIntent): EditorState =
        apply(intents.toList())

    protected fun EditorState.apply(intents: List<EditorIntent>): EditorState =
        intents.fold(this) { state, intent -> reduce(state, intent) }

    protected fun dragIntents(vararg points: Point): List<EditorIntent> =
        listOf(EditorIntent.DragStart(points.first())) +
            points.drop(1).map { EditorIntent.DragMove(it) } +
            EditorIntent.DragEnd

    protected fun EditorState.drag(vararg points: Point): EditorState = apply(dragIntents(*points))

    protected fun EditorState.mark(id: MarkId): Mark = document.marks.single { it.id == id }

    protected inline fun <reified T : Mark> EditorState.mark(of: T): T = mark(of.id) as T

    protected fun EditorState.handle(kind: HandleKind): Point {
        val selected = mark(checkNotNull(selection))
        return selectionHandles(selected, measurer, imagePxPerDp, showBend)
            .single { it.kind == kind }
            .position
    }

    protected fun EditorState.showsBendHandle(): Boolean {
        val selected = mark(checkNotNull(selection))
        return selectionHandles(selected, measurer, imagePxPerDp, showBend).any {
            it.kind == HandleKind.ArrowBend
        }
    }
}
