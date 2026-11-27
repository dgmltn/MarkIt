package com.dgmltn.markit.domain.editor

import com.dgmltn.markit.domain.geometry.Affine
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Point
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.geometry.Transform2D
import com.dgmltn.markit.domain.geometry.Viewport
import com.dgmltn.markit.domain.geometry.assertPointEquals
import com.dgmltn.markit.domain.model.ArgbColor
import com.dgmltn.markit.domain.model.StickerContent
import com.dgmltn.markit.domain.model.StickerMark
import com.dgmltn.markit.domain.model.StickerOutline
import com.dgmltn.markit.domain.model.TextMark
import com.dgmltn.markit.domain.model.TextStyleKind
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

internal class TextStickerReducerTest : EditorTestBase() {
    private val heart = StickerContent.Emoji("❤️")

    private fun EditorState.editedText(): TextMark =
        assertIs<TextMark>(mark(checkNotNull(editingText)))

    @Test
    fun tappingEmptyCanvasWithTextCreatesAnEmptyTextBeingEdited() {
        val start = initial(Tool.Text)

        val state = reduce(start, EditorIntent.Tap(emptyPoint))

        val created = state.editedText()
        assertEquals("", created.text)
        assertEquals(30f * pxPerDp, created.fontSize)
        assertEquals(Palette.Yellow, created.color)
        assertEquals(TextStyleKind.Box, created.style)
        assertPointEquals(emptyPoint, created.transform.translation)
        assertEquals(created.id, state.selection)
        assertEquals(start.history, state.history)
    }

    @Test
    fun newTextUsesTheTextStyleAndColour() {
        val state =
            initial(Tool.Text)
                .apply(
                    EditorIntent.SetColor(Palette.Blue),
                    EditorIntent.SetTextStyle(TextStyleKind.Outline),
                    EditorIntent.Tap(emptyPoint),
                )

        assertEquals(Palette.Blue, state.editedText().color)
        assertEquals(TextStyleKind.Outline, state.editedText().style)
    }

    @Test
    fun typingUpdatesTheLiveTextAndFinishingCommitsOneStep() {
        val start = initial(Tool.Text)

        val typing =
            start.apply(
                EditorIntent.Tap(emptyPoint),
                EditorIntent.TextChanged("H"),
                EditorIntent.TextChanged("Hello"),
            )
        assertEquals("Hello", typing.editedText().text)
        assertEquals(start.history, typing.history)

        val state = reduce(typing, EditorIntent.FinishTextEdit)
        assertNull(state.editingText)
        assertEquals("Hello", assertIs<TextMark>(state.history.present.marks.last()).text)
        assertEquals(start.history.past.size + 1, state.history.past.size)
        assertEquals(start.history.present, reduce(state, EditorIntent.Undo).document)
    }

    @Test
    fun textBeingTypedCountsAsUnsavedOnceItWouldCommit() {
        val start = initial(Tool.Text)

        val typing = start.apply(EditorIntent.Tap(emptyPoint), EditorIntent.TextChanged("hello"))
        val blank = start.apply(EditorIntent.Tap(emptyPoint), EditorIntent.TextChanged(" "))

        assertFalse(typing.isDirty)
        assertTrue(typing.isDirtyOnceTextCommits)
        assertFalse(blank.isDirtyOnceTextCommits)
        assertFalse(start.isDirtyOnceTextCommits)
    }

    @Test
    fun finishingABlankNewTextLeavesHistoryUnchanged() {
        val start = initial(Tool.Text)

        for (blank in listOf("", "   ")) {
            val state =
                start.apply(
                    EditorIntent.Tap(emptyPoint),
                    EditorIntent.TextChanged(blank),
                    EditorIntent.FinishTextEdit,
                )

            assertEquals(start.history, state.history)
            assertEquals(start.document, state.document)
            assertNull(state.editingText)
            assertNull(state.selection)
        }
    }

    @Test
    fun editingExistingTextToBlankRemovesItAsOneUndoStep() {
        val start = initial(Tool.Pen)

        val state =
            start.apply(
                EditorIntent.DoubleTap(text.transform.translation),
                EditorIntent.TextChanged(""),
                EditorIntent.FinishTextEdit,
            )

        assertFalse(state.document.marks.any { it.id == text.id })
        assertEquals(start.history.past.size + 1, state.history.past.size)
        assertEquals(start.document, reduce(state, EditorIntent.Undo).document)
    }

    @Test
    fun deletingANewTextWhileTypingLeavesNoUndoOrRedoStep() {
        val start = initial(Tool.Text)

        val state =
            start.apply(
                EditorIntent.Tap(emptyPoint),
                EditorIntent.TextChanged("Note"),
                EditorIntent.Delete,
            )

        assertNull(state.editingText)
        assertNull(state.selection)
        assertNull(state.gesture)
        assertEquals(start.history, state.history)
    }

    @Test
    fun deletingAnExistingTextWhileEditingItIsOneUndoStep() {
        val start = initial(Tool.Pen)

        val state =
            start.apply(
                EditorIntent.DoubleTap(text.transform.translation),
                EditorIntent.TextChanged("Changed"),
                EditorIntent.Delete,
            )

        assertNull(state.editingText)
        assertFalse(state.document.marks.any { it.id == text.id })
        assertEquals(start.history.past.size + 1, state.history.past.size)
        assertEquals(start.document, reduce(state, EditorIntent.Undo).document)
    }

    @Test
    fun doubleTappingATextMarkStartsEditingIt() {
        val state = reduce(initial(Tool.Pen), EditorIntent.DoubleTap(text.transform.translation))

        assertEquals(text.id, state.editingText)
        assertEquals(text.id, state.selection)
        assertEquals(Tool.Text, state.tool)
    }

    @Test
    fun tappingElsewhereWhileEditingFinishesTheEdit() {
        val start = initial(Tool.Text)

        val state =
            start.apply(
                EditorIntent.Tap(emptyPoint),
                EditorIntent.TextChanged("Note"),
                EditorIntent.Tap(Point(700f, 600f)),
            )

        assertNull(state.editingText)
        assertEquals("Note", assertIs<TextMark>(state.history.present.marks.last()).text)
        assertEquals(start.history.past.size + 1, state.history.past.size)
    }

    @Test
    fun setColorRecoloursTheSelectedTextAsOneStep() {
        val selected = reduce(initial(), EditorIntent.Tap(text.transform.translation))

        val state = reduce(selected, EditorIntent.SetColor(Palette.Green))

        assertEquals(Palette.Green, state.mark(text).color)
        assertEquals(Palette.Green, state.styles.getValue(Tool.Text).color)
        assertEquals(selected.history.past.size + 1, state.history.past.size)
    }

    @Test
    fun styleAndColourChangesWhileEditingLandInTheEditsOneStep() {
        val start = initial(Tool.Pen)

        val editing =
            start.apply(
                EditorIntent.DoubleTap(text.transform.translation),
                EditorIntent.SetColor(Palette.Green),
                EditorIntent.SetTextStyle(TextStyleKind.Plain),
                EditorIntent.TextChanged("Hey"),
            )
        assertEquals(start.history, editing.history)
        assertEquals(Palette.Green, editing.editedText().color)
        assertEquals(TextStyleKind.Plain, editing.editedText().style)

        val state = reduce(editing, EditorIntent.FinishTextEdit)
        assertEquals(
            text.copy(text = "Hey", color = Palette.Green, style = TextStyleKind.Plain),
            state.history.present.marks.single { it.id == text.id },
        )
        assertEquals(start.history.past.size + 1, state.history.past.size)
    }

    @Test
    fun setTextStyleOnTheSelectedTextIsOneStepAndBecomesTheDefault() {
        val selected = reduce(initial(), EditorIntent.Tap(text.transform.translation))

        val state = reduce(selected, EditorIntent.SetTextStyle(TextStyleKind.Plain))

        assertEquals(TextStyleKind.Plain, state.mark(text).style)
        assertEquals(TextStyleKind.Plain, state.textStyle)
        assertEquals(selected.history.past.size + 1, state.history.past.size)
    }

    @Test
    fun setWidthDoesNotApplyToTextOrStickers() {
        for (point in listOf(text.transform.translation, sticker.transform.translation)) {
            val selected = reduce(initial(), EditorIntent.Tap(point))

            val state = reduce(selected, EditorIntent.SetWidth(20f))

            assertEquals(selected.history, state.history)
        }
    }

    @Test
    fun placeStickerAddsASelectedStickerAtTheViewCentreAndClosesTheSheet() {
        val start = initial(Tool.Sticker).copy(sheet = Sheet.StickerPicker)
        val centre = Point(420f, 380f)

        val state = reduce(start, EditorIntent.PlaceSticker(heart, centre))

        val placed = assertIs<StickerMark>(state.document.marks.last())
        assertEquals(heart, placed.content)
        assertEquals(96f * pxPerDp, placed.size)
        assertEquals(StickerOutline(true, ArgbColor.White, 5f * pxPerDp), placed.outline)
        assertEquals(Transform2D(centre), placed.transform)
        assertFalse(placed.flipped)
        assertEquals(placed.id, state.selection)
        assertNull(state.sheet)
        assertEquals(start.history.past.size + 1, state.history.past.size)
    }

    @Test
    fun newStickersAndTextAreUprightOnAFlippedRotatedPicture() {
        val full = ImageTransform.full(imageSize)
        for (rotation in listOf(90f, 30f)) {
            val transform = ImageTransform(full.crop, rotation, flipH = true)
            val viewport = Viewport(imageSize, transform, Size(390f, 540f))
            val start = initial(Tool.Text, document(transform = transform))

            val sticker = reduce(start, EditorIntent.PlaceSticker(heart, Point(500f, 400f)))
            val text = reduce(start, EditorIntent.Tap(emptyPoint))

            for ((name, mark) in
                listOf(
                    "sticker" to assertIs<StickerMark>(sticker.document.marks.last()).transform,
                    "text" to text.editedText().transform,
                )) {
                val toView = viewport.imageToView * mark.toAffine()
                val right = toView.direction(Point(1f, 0f))
                val down = toView.direction(Point(0f, 1f))
                val label = "$name at rotation $rotation"
                assertTrue(right.x > 0f && abs(right.y) < 1e-3f * right.x, "$label: $right")
                assertTrue(down.y > 0f && abs(down.x) < 1e-3f * down.y, "$label: $down")
            }
        }
    }

    @Test
    fun outlineEditsApplyToTheSelectedStickerOneStepEach() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))

        val state =
            selected.apply(
                EditorIntent.SetOutlineColor(Palette.Black),
                EditorIntent.SetOutlineWidth(7f),
            )

        assertEquals(
            StickerOutline(true, Palette.Black, 7f * pxPerDp),
            state.mark(sticker).outline,
        )
        assertEquals(selected.history.past.size + 2, state.history.past.size)
    }

    @Test
    fun draggingToNoOutlineIsOneStepThatKeepsTheWidthAndColour() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))
        val outline = selected.mark(sticker).outline

        val previewed =
            selected.apply(
                EditorIntent.PreviewOutlineWidth(2f),
                EditorIntent.PreviewOutlineWidth(1f),
                EditorIntent.PreviewOutlineWidth(null),
            )

        assertFalse(previewed.mark(sticker).outline.enabled)
        assertEquals(selected.history, previewed.history)

        val committed = reduce(previewed, EditorIntent.SetOutlineWidth(null))

        assertEquals(outline.copy(enabled = false), committed.mark(sticker).outline)
        assertEquals(selected.history.past.size + 1, committed.history.past.size)
        assertNull(committed.gesture)
    }

    @Test
    fun draggingFromNoOutlineToAWidthIsOneStepThatTurnsItOnAtThatWidth() {
        val off =
            reduce(initial(), EditorIntent.Tap(sticker.transform.translation))
                .apply(
                    EditorIntent.SetOutlineWidth(null),
                    EditorIntent.SetOutlineColor(Palette.Red),
                )

        val committed =
            off.apply(
                EditorIntent.PreviewOutlineWidth(1f),
                EditorIntent.PreviewOutlineWidth(3f),
                EditorIntent.SetOutlineWidth(3f),
            )

        assertEquals(
            StickerOutline(true, Palette.Red, 3f * pxPerDp),
            committed.mark(sticker).outline,
        )
        assertEquals(off.history.past.size + 1, committed.history.past.size)
    }

    @Test
    fun aDragAcrossNoOutlineBackToTheStartAddsNoStep() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))
        val original = selected.mark(sticker).outline.width / pxPerDp

        val committed =
            selected.apply(
                EditorIntent.PreviewOutlineWidth(null),
                EditorIntent.PreviewOutlineWidth(1f),
                EditorIntent.PreviewOutlineWidth(original),
                EditorIntent.SetOutlineWidth(original),
            )

        assertEquals(selected.history, committed.history)
        assertNull(committed.gesture)
    }

    @Test
    fun undoAndRedoRestoreTheOutlineBothWays() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))
        val on = selected.mark(sticker).outline
        val off = reduce(selected, EditorIntent.SetOutlineWidth(null))
        val onAgain = reduce(off, EditorIntent.SetOutlineWidth(4f))

        val undone = onAgain.apply(EditorIntent.Undo)
        assertEquals(off.mark(sticker).outline, undone.mark(sticker).outline)
        assertEquals(on, undone.apply(EditorIntent.Undo).mark(sticker).outline)

        val redone = undone.apply(EditorIntent.Undo, EditorIntent.Redo, EditorIntent.Redo)
        assertEquals(StickerOutline(true, on.color, 4f * pxPerDp), redone.mark(sticker).outline)
    }

    @Test
    fun pickingAColourWhileTheOutlineIsOnKeepsItOnAtItsWidth() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))
        val outline = selected.mark(sticker).outline

        val state = reduce(selected, EditorIntent.SetOutlineColor(Palette.Blue))

        assertEquals(outline.copy(color = Palette.Blue), state.mark(sticker).outline)
        assertEquals(selected.history.past.size + 1, state.history.past.size)
    }

    @Test
    fun outlineWidthIsClampedToOneToTwelveDp() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))

        assertEquals(
            12f * pxPerDp,
            reduce(selected, EditorIntent.SetOutlineWidth(40f)).mark(sticker).outline.width,
        )
        assertEquals(
            1f * pxPerDp,
            reduce(selected, EditorIntent.SetOutlineWidth(0f)).mark(sticker).outline.width,
        )
    }

    @Test
    fun previewingOutlineWidthAddsNoStepUntilItIsSet() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))

        val previewed = reduce(selected, EditorIntent.PreviewOutlineWidth(9f))

        assertEquals(9f * pxPerDp, previewed.mark(sticker).outline.width)
        assertEquals(selected.history, previewed.history)

        val committed = reduce(previewed, EditorIntent.SetOutlineWidth(9f))

        assertEquals(selected.history.past.size + 1, committed.history.past.size)
        assertEquals(9f * pxPerDp, committed.mark(sticker).outline.width)
        assertNull(committed.gesture)
    }

    @Test
    fun previewingOutlineWidthBackToTheOriginalKeepsTheGestureUntilItIsSet() {
        val selected = reduce(initial(), EditorIntent.Tap(sticker.transform.translation))
        val original = selected.mark(sticker).outline.width / pxPerDp

        val previewed =
            selected.apply(
                EditorIntent.PreviewOutlineWidth(original + 3f),
                EditorIntent.PreviewOutlineWidth(original),
            )

        assertIs<StyleGesture>(previewed.gesture)

        val committed = reduce(previewed, EditorIntent.SetOutlineWidth(original))

        assertNull(committed.gesture)
        assertEquals(selected.history, committed.history)
    }

    @Test
    fun dismissSheetClosesIt() {
        val open = initial(Tool.Sticker).copy(sheet = Sheet.StickerPicker)

        assertNull(reduce(open, EditorIntent.DismissSheet).sheet)
        assertNotNull(open.sheet)
    }

    private fun Affine.direction(local: Point): Point = map(local) - map(Point(0f, 0f))
}
