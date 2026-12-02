package com.dgmltn.markit.app.editor

import com.dgmltn.markit.domain.editor.CropSession
import com.dgmltn.markit.domain.editor.initialEditorState
import com.dgmltn.markit.domain.geometry.ImageTransform
import com.dgmltn.markit.domain.geometry.Size
import com.dgmltn.markit.domain.model.EditorDocument
import com.dgmltn.markit.domain.model.ImageRef
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull

class CanvasMappingTest {
    private val imageSize = Size(1000f, 800f)
    private val editor =
        initialEditorState(
                EditorDocument(
                    ImageRef("content://photo"),
                    ImageTransform.full(imageSize),
                    emptyList(),
                ),
                imageSize,
            )
            .copy(crop = null)
    private val cropping = editor.copy(crop = CropSession(ImageTransform.full(imageSize)))
    private val cropMargin = 40f

    private val unmappable =
        listOf(
            Size(0f, 800f),
            Size(500f, 0f),
            Size(0f, 0f),
            Size(-10f, 800f),
            Size(500f, -1f),
        )

    @Test
    fun aStageWithNoWidthOrHeightHasNoMapping() {
        for (size in unmappable) {
            assertNull(canvasMapping(editor, size, cropMargin), "stage $size")
            assertNull(canvasMapping(cropping, size, cropMargin), "cropping stage $size")
        }
    }

    @Test
    fun aCropStageNoBiggerThanItsMarginsHasNoMapping() {
        assertNull(canvasMapping(cropping, Size(80f, 600f), cropMargin))
        assertNull(canvasMapping(cropping, Size(500f, 60f), cropMargin))
    }

    @Test
    fun aStageWithRoomIsMappedAtAFiniteScale() {
        val mapping = assertNotNull(canvasMapping(editor, Size(500f, 400f), cropMargin))
        assertEquals(2f, mapping.imagePxPerViewPx)

        val crop = assertNotNull(canvasMapping(cropping, Size(580f, 480f), cropMargin))
        assertEquals(2f, crop.imagePxPerViewPx)
    }
}
