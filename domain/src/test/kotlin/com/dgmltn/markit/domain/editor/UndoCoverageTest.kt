package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.marks.HandleKind
import com.dgmltn.markit.domain.marks.arrowMidpoint
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.TextStyleKind
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotEquals

internal class UndoCoverageTest : EditorTestBase() {
    private class Case(
        val name: String,
        val setup: List<EditorIntent>,
        val edit: (EditorState) -> List<EditorIntent>,
    )

    private val arrowShaft = Point(200f, 150f)
    private val selectSquare = listOf(EditorIntent.Tap(squareEdge))
    private val selectArrow = listOf(EditorIntent.Tap(arrowShaft))
    private val selectBentArrow =
        selectArrow + EditorIntent.ToggleCurve + dragIntents(arrowMidpoint(arrow), Point(200f, 90f))
    private val selectText = listOf(EditorIntent.Tap(text.transform.translation))
    private val selectSticker = listOf(EditorIntent.Tap(sticker.transform.translation))

    private val cases =
        listOf(
            Case("draw", emptyList()) { dragIntents(Point(100f, 500f), Point(300f, 520f)) },
            Case("move", selectSquare) { dragIntents(squareEdge, squareEdge + Point(40f, 0f)) },
            Case("resize", selectSquare) {
                val corner = it.handle(HandleKind.BottomRight)
                dragIntents(corner, corner + Point(60f, 60f))
            },
            Case("rotate", selectSquare) {
                dragIntents(it.handle(HandleKind.Rotate), Point(700f, 400f))
            },
            Case("pinch", selectSquare) {
                listOf(EditorIntent.Pinch(1.5f, 20f, Point(5f, 5f)), EditorIntent.PinchEnd)
            },
            Case("recolour", selectSquare) { listOf(EditorIntent.SetColor(Palette.Blue)) },
            Case("width", selectSquare) { listOf(EditorIntent.SetWidth(3f)) },
            Case("fill", selectSquare) { listOf(EditorIntent.CycleCover) },
            Case("duplicate", selectSquare) { listOf(EditorIntent.Duplicate) },
            Case("front", selectSquare) { listOf(EditorIntent.BringToFront) },
            Case("delete", selectSquare) { listOf(EditorIntent.Delete) },
            Case("bend", selectArrow + EditorIntent.ToggleCurve) {
                dragIntents(it.handle(HandleKind.ArrowBend), Point(200f, 90f))
            },
            Case("straighten", selectBentArrow) { listOf(EditorIntent.ToggleCurve) },
            Case("arrow end", selectArrow) { dragIntents(arrow.end, Point(320f, 260f)) },
            Case("end head", selectArrow) { listOf(EditorIntent.CycleEndHead) },
            Case("start head", selectArrow) { listOf(EditorIntent.CycleStartHead) },
            Case("flip", selectSticker) { listOf(EditorIntent.FlipSticker) },
            Case("text edit", emptyList()) {
                listOf(
                    EditorIntent.DoubleTap(text.transform.translation),
                    EditorIntent.TextChanged("Hello"),
                    EditorIntent.FinishTextEdit,
                )
            },
            Case("new text", listOf(EditorIntent.SelectTool(Tool.Text))) {
                listOf(
                    EditorIntent.Tap(emptyPoint),
                    EditorIntent.TextChanged("New"),
                    EditorIntent.FinishTextEdit,
                )
            },
            Case("text style", selectText) {
                listOf(EditorIntent.SetTextStyle(TextStyleKind.Outline))
            },
            Case("text colour", selectText) { listOf(EditorIntent.SetColor(Palette.Red)) },
            Case("sticker place", emptyList()) {
                listOf(EditorIntent.PlaceSticker(StickerContent.Emoji("A"), Point(400f, 300f)))
            },
            Case("no outline", selectSticker) { listOf(EditorIntent.SetOutlineWidth(null)) },
            Case("outline colour", selectSticker) {
                listOf(EditorIntent.SetOutlineColor(Palette.Red))
            },
            Case("outline width", selectSticker) { listOf(EditorIntent.SetOutlineWidth(9f)) },
        )

    @Test
    fun everyDocumentEditUndoesAndRedoesExactly() {
        for (case in cases) {
            val before = initial().apply(case.setup)
            val after = before.apply(case.edit(before))
            assertNotEquals(before.history.present, after.history.present, "${case.name} edits")
            assertEquals(before.history.past.size + 1, after.history.past.size, case.name)

            val undone = reduce(after, EditorIntent.Undo)
            assertEquals(before.history.present, undone.history.present, "${case.name} undo")

            val redone = reduce(undone, EditorIntent.Redo)
            assertEquals(after.history.present, redone.history.present, "${case.name} redo")
        }
    }

    @Test
    fun aNewEditAfterUndoDropsTheRedoStep() {
        for (case in cases) {
            val before = initial().apply(case.setup)
            val undone = before.apply(case.edit(before)).apply(EditorIntent.Undo)

            val edited =
                undone.apply(
                    listOf(EditorIntent.SelectTool(Tool.Pen)) +
                        dragIntents(Point(600f, 650f), Point(700f, 650f)),
                )

            assertFalse(edited.history.canRedo, case.name)
        }
    }
}
