# Crop First, See-Through Ink, Blur Ink Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A photo opens on Crop, Pen and Arrow get an opacity slider for highlighting, and the Pen gets a blur ink that hides part of the photo.

**Architecture:** Opacity and blur are style state in the `:domain` reducer. A mark's opacity lives in the alpha of its existing `ArgbColor`; a blur stroke is a `StrokeMark` with `blur = true`. `MarkRenderer` paints a blur stroke with a shader over one small, heavily blurred copy of the photo that the caller supplies, so the canvas and the export share the code.

**Tech Stack:** Kotlin, Jetpack Compose, `android.graphics` (`BitmapShader`, `saveLayerAlpha`), kotlinx-serialization, Koin. No new dependencies.

**Spec:** `resources/docs/superpowers/specs/2026-12-01-crop-first-opacity-blur-design.md`

## Global Constraints

- `minSdk` is 26. Nothing may need API 31 (`RenderEffect`) or a deprecated `RenderScript`.
- Blur strength is fixed. No slider, setting or code path may weaken it, and opacity never applies to a blur stroke.
- A blur stroke must never show the sharp photo, on screen or in the export.
- Opacity range is 0.1..1.0 in steps of 0.1; the highlighter stop is 0.4.
- The stored document format stays loadable: every new serialized field has a default.
- Opacity is for Pen and Arrow only. Blur is for Pen only. Text and stickers are unchanged.
- ktfmt and detekt run from hooks; do not hand-format. `./gradlew build ktfmtCheck detekt` must pass at the end.
- Use the `kotlin-preferences`, `jetpack-compose-preferences`, `comment-preferences` and `git-preferences` skills while implementing. Commit messages follow the repo's style: `[area] Past-tense sentence`.
- Device tests (`connectedDebugAndroidTest`) need a phone on adb. If none is attached, say so in the task report instead of skipping silently.

## Review Focus

1. **No blurred copy available** (it failed to build, or a caller forgot it): a blur stroke paints opaque mid-grey, never nothing. Test in Task 5.
2. **Export retried smaller after running out of memory:** the plate is as blurred as at full size. Test in Task 5.
3. **Custom colour picked while the tool is see-through:** the new colour keeps the tool's opacity and the swatch ring still finds the palette colour. Tests in Tasks 2 and 6.
4. **A restored edit that was already cropped:** it opens on Crop with the frame on its saved crop, not on the full photo, and is not dirty. Test in Task 1.
5. **A very small or very thin photo** (under 48 px on a side, or 1 px wide): the blurred copy is built without upscaling or crashing. Test in Task 5.

---

### Task 1: Open on Crop

**Files:**
- Modify: `domain/src/main/kotlin/com/dgmltn/markit/domain/editor/EditorState.kt`
- Test: `domain/src/test/kotlin/com/dgmltn/markit/domain/editor/CropReducerTest.kt`
- Fix as needed: tests in `domain/src/test`, `app/src/test`, `app/src/androidTest` that assumed the Pen at start

**Interfaces:**
- Produces: `initialEditorState(...)` returns `tool == Tool.Crop` and `crop == CropSession(document.transform)`. The `EditorState.tool` constructor default becomes `Tool.Crop`.

- [ ] **Step 1: Write the failing tests** in `CropReducerTest`

```kotlin
@Test
fun aPhotoOpensOnCropWithTheFrameOnItsTransform() {
    val state = initialEditorState(document(), imageSize)
    assertEquals(Tool.Crop, state.tool)
    assertEquals(CropSession(state.document.transform), state.crop)
}

@Test
fun aRestoredCroppedEditOpensOnItsSavedCropAndIsNotDirty() {
    val restored = document(transform = cropped)
    val state = initialEditorState(restored, imageSize, cleanDocument = restored)
    assertEquals(CropSession(cropped), state.crop)
    assertFalse(state.isDirty)
    assertEquals(state, reduce(state, EditorIntent.SelectTool(Tool.Crop)))
}
```

Use the file's existing `document(...)`, `cropped` and `reduce` helpers; adapt the call shape to them.

- [ ] **Step 2: Run** `./gradlew :domain:test --tests '*CropReducerTest*'`. Expected: both new tests fail on `Tool.Pen`.
- [ ] **Step 3: Implement.** Change the `tool` default to `Tool.Crop` and set `tool` and `crop` in `initialEditorState`.
- [ ] **Step 4: Run** `./gradlew :domain:test :app:testDebugUnitTest`. Fix tests that relied on starting on the Pen by selecting the Pen explicitly; do not weaken what they assert. Then run `./gradlew :app:connectedDebugAndroidTest` for the same reason.
- [ ] **Step 5: Commit** `[editor] Changed the editor to open on Crop instead of the Pen`

---

### Task 2: Opacity in the reducer

**Files:**
- Modify: `domain/.../model/Values.kt`, `domain/.../editor/EditorState.kt`, `EditorIntent.kt`, `EditorReducer.kt`, `StyleReducer.kt`, `DrawingReducer.kt`
- Test: create `domain/src/test/kotlin/com/dgmltn/markit/domain/editor/OpacityReducerTest.kt` (extends `EditorTestBase`)

**Interfaces:**
- Produces, in `Values.kt`:
  - `val ArgbColor.opacity: Float` (alpha as 0..1)
  - `fun ArgbColor.withOpacity(opacity: Float): ArgbColor` (same RGB, alpha = `(opacity * 255).roundToInt()`)
- Produces, in `ToolStyle`: `val opacity: Float = 1f`, and companion `MIN_OPACITY = 0.1f`, `MAX_OPACITY = 1f`, `OPACITY_STEP = 0.1f`, `HIGHLIGHTER_OPACITY = 0.4f`. `ToolStyle.color` is always stored opaque.
- Produces, in `EditorIntent`: `data class SetOpacity(val opacity: Float)`, `data class PreviewOpacity(val opacity: Float)`, wired like `SetWidth` / `PreviewWidth` (`withoutStylePreview().setOpacity(...)` and `previewStyle { setOpacity(...) }`).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun aNewStrokeAndArrowCarryTheirToolsOpacity()
// SetOpacity(0.4f) on Pen, draw a stroke: mark.color.opacity == 0.4f (±1/255), RGB == Palette.Red.
// Arrow style is untouched: an arrow drawn after is fully opaque.

@Test fun opacityIsClampedToItsRange()
// SetOpacity(0f) -> style.opacity == 0.1f; SetOpacity(3f) -> 1f.

@Test fun opacityOnASelectedStrokeChangesThatStrokeInOneUndoStep()
// select `square`, PreviewOpacity(0.7f), PreviewOpacity(0.5f), SetOpacity(0.4f):
// history grew by exactly one; Undo restores the opaque square.

@Test fun opacityOnASelectedArrowChangesTheArrowStyleNotThePens()

@Test fun opacityDoesNothingToSelectedTextOrSticker()
// document unchanged, no history step.

@Test fun pickingAColourKeepsTheOpacity()
// Pen at 0.4, SetColor(Palette.Blue): style.color == Palette.Blue (opaque), style.opacity == 0.4f,
// next stroke is blue at 0.4. With a 0.4 stroke selected, SetColor(Blue) leaves its alpha at 0.4.

@Test fun aSeeThroughCustomColourIsStoredOpaque()
// SetColor(ArgbColor(0x80112233.toInt())) -> style.color == ArgbColor(0xFF112233.toInt()).
```

Write each with real assertions on those values.

- [ ] **Step 2: Run** `./gradlew :domain:test --tests '*OpacityReducerTest*'`. Expected: does not compile (`SetOpacity` unresolved).
- [ ] **Step 3: Implement.**
  - `setOpacity(opacity: Float)` in `StyleReducer.kt`, through `editStyleAndSelection`: clamp to the range, round to the nearest `OPACITY_STEP`, set `style.opacity`, and `copy(color = color.withOpacity(...))` on `StrokeMark` and `ArrowMark` only.
  - `setColor`: the style takes `color.withOpacity(1f)`; a selected stroke or arrow takes `color.withOpacity(it.color.opacity)`. Text keeps today's behaviour.
  - `strokeMark` and `arrowMark` in `DrawingReducer.kt` use `style.color.withOpacity(style.opacity)`.
- [ ] **Step 4: Run** `./gradlew :domain:test`. Expected: all pass.
- [ ] **Step 5: Commit** `[editor] Added an opacity to the Pen and Arrow styles`

---

### Task 3: Blur ink in the reducer

**Files:**
- Modify: `domain/.../model/Marks.kt`, `domain/.../editor/EditorState.kt`, `EditorIntent.kt`, `EditorReducer.kt`, `StyleReducer.kt`, `DrawingReducer.kt`
- Test: create `domain/src/test/kotlin/com/dgmltn/markit/domain/editor/BlurInkReducerTest.kt`; modify `data/src/test/kotlin/com/dgmltn/markit/data/persistence/FileDocumentStoreTest.kt`

**Interfaces:**
- Consumes: Task 2's `setOpacity`, `setColor`.
- Produces: `StrokeMark.blur: Boolean = false` (last parameter), `ToolStyle.blur: Boolean = false`, `EditorIntent.SetBlurInk` (`data object`).

- [ ] **Step 1: Write the failing tests**

```kotlin
@Test fun blurInkMakesTheNextStrokeABlurStroke()
// Pen, SetBlurInk, draw: mark.blur == true. styles[Pen].blur == true.

@Test fun pickingAColourGoesBackToPaint()
// SetBlurInk, SetColor(Red), draw: mark.blur == false.

@Test fun blurInkOnASelectedStrokeTurnsItIntoBlurAndAColourTurnsItBack()
// each is one history step; Undo restores the previous ink.

@Test fun blurInkDoesNothingForTheArrow()
// Arrow tool: state unchanged. Selected arrow: document unchanged.

@Test fun opacityLeavesABlurStrokeAlone()
// selected blur stroke, SetOpacity(0.4f): the mark is unchanged and no history step is added.

@Test fun aDuplicatedBlurStrokeIsStillBlur()

@Test fun fillStillTogglesOnABlurStroke()
```

In `FileDocumentStoreTest`, following `aDocumentStoredByAnEarlierBuildLoadsAsNotExported`:

```kotlin
@Test fun aStrokeStoredBeforeBlurInkLoadsAsPaint()
// write stored JSON for a StrokeMark with no "blur" key; load(): the stroke has blur == false.

@Test fun aBlurStrokeLoadsBackAsBlur()
// save a document holding StrokeMark(blur = true), load, assert equal. This fails if the store's
// Json drops default-valued fields in a way that loses `true`.
```

- [ ] **Step 2: Run** `./gradlew :domain:test --tests '*BlurInkReducerTest*' :data:testDebugUnitTest --tests '*FileDocumentStoreTest*'`. Expected: does not compile.
- [ ] **Step 3: Implement.**
  - `setBlurInk()`: acts only when the style tool (selected mark's tool, else the current tool) is `Tool.Pen`; sets `style.blur = true` and `blur = true` on a selected `StrokeMark`.
  - `setColor` sets `style.blur = false` and `blur = false` on a selected `StrokeMark`.
  - `setOpacity` leaves a selected blur stroke unchanged; with blur ink picked and nothing selected it is ignored.
  - `strokeMark` passes `blur = style.blur`.
- [ ] **Step 4: Run** `./gradlew :domain:test :data:testDebugUnitTest`. Expected: all pass.
- [ ] **Step 5: Commit** `[editor] Added a blur ink to the Pen`

---

### Task 4: An even tint for a see-through mark

**Files:**
- Modify: `data/src/main/kotlin/com/dgmltn/markit/data/render/MarkRenderer.kt`
- Test: `data/src/androidTest/kotlin/com/dgmltn/markit/data/MarkRendererTest.kt`

**Interfaces:**
- Consumes: mark colours whose alpha is below 255 (Task 2).
- Produces: no signature change.

- [ ] **Step 1: Write the failing tests**, drawing over an opaque white bitmap with the file's `render` helper

```kotlin
@Test fun aSeeThroughStrokeThatCrossesItselfIsOneTint()
// An X-shaped single stroke at alpha 0x66: the pixel at the crossing equals a pixel on one arm.

@Test fun aSeeThroughArrowIsOneTintWhereHeadMeetsShaft()
// Filled head, alpha 0x66: a pixel inside the head over the shaft's line equals a pixel mid-shaft.

@Test fun aSeeThroughFilledStrokeHasAnEvenOutline()
// fill = true, alpha 0x66: a pixel on the outline's inner half equals one on its outer half,
// and the inside is fainter than the outline.

@Test fun twoSeeThroughStrokesBuildUpWhereTheyCross()
// two separate marks: the crossing is darker than either arm.
```

- [ ] **Step 2: Run** `./gradlew :data:connectedDebugAndroidTest --tests '*MarkRendererTest*'`. Expected: the first three fail (the crossing or overlap is darker).
- [ ] **Step 3: Implement.** For a `StrokeMark` or `ArrowMark` whose colour alpha is below 255, draw it at full alpha inside `canvas.saveLayerAlpha(null, alpha)` and restore. Opaque marks keep today's path with no layer. The fill keeps `FILL_ALPHA_SHARE` inside the layer.
- [ ] **Step 4: Run** the same command. Expected: all pass, including the existing tests.
- [ ] **Step 5: Commit** `[render] Fixed a see-through mark darkening where it overlaps itself`

---

### Task 5: The blurred copy and blur strokes

**Files:**
- Create: `data/src/main/kotlin/com/dgmltn/markit/data/render/BlurredPhoto.kt`
- Modify: `data/.../render/MarkRenderer.kt`, `data/.../export/AndroidImageExporter.kt`
- Test: create `data/src/androidTest/kotlin/com/dgmltn/markit/data/BlurredPhotoTest.kt`; modify `MarkRendererTest.kt` and `data/src/androidTest/.../export/ExportOutOfMemoryTest.kt`

**Interfaces:**
- Produces:

```kotlin
/** A heavily blurred, small copy of the photo, stretched over [imageSize] when drawn. */
class BlurredPhoto(val bitmap: Bitmap, val imageSize: Size) {
    fun recycle()
    companion object {
        const val LONG_EDGE_PX = 48
        /** [photo] may be smaller than [imageSize], as the preview and a shrunk export source are. */
        fun of(photo: Bitmap, imageSize: Size): BlurredPhoto
    }
}
```

- Produces: `MarkRenderer.draw(canvas, document, imageToCanvas, hidden = null, mode = DrawMode.Exact, blurred: BlurredPhoto? = null)`.

- [ ] **Step 1: Write the failing tests**

`BlurredPhotoTest`:

```kotlin
@Test fun theLongerSideIsFortyEightPixels()
// 4000x3000 -> 48x36; 3000x4000 -> 36x48.

@Test fun fineDetailIsAveragedAway()
// a 1024x768 bitmap of alternating 1 px black and white columns:
// every channel of every blurred pixel is within 8 of 128.

@Test fun theSamePhotoAtTwoSizesBlursTheSame()
// one test image rendered at 2048x1536 and at 512x384, same imageSize:
// the two blurred bitmaps differ by at most 6 per channel at every pixel.

@Test fun aSmallOrThinPhotoIsNotUpscaled()
// 20x10 -> 20x10; 1x300 -> 1x48; neither throws.
```

`MarkRendererTest`:

```kotlin
@Test fun aBlurStrokeShowsTheBlurredCopyNotItsColour()
// photo: left half black, right half white. Blur stroke (colour red, alpha 0x66) across the seam.
// On the stroke at the seam the pixel is grey (each channel 64..192), fully opaque, and not red.

@Test fun aFilledBlurStrokeBlursItsWholeInside()
// closed loop, fill = true: the centre pixel equals the blurred copy there, at full strength.

@Test fun aBlurStrokeWithNoBlurredCopyIsOpaqueGrey()
// blurred = null: on-stroke pixel == 0xFF808080; never the photo's pixel.

@Test fun aBlurStrokeHidesTheSameSpotAfterACrop()
// same document with a cropped, quarter-turned transform: the pixel over the same image point
// matches the uncropped render within 6 per channel.
```

`ExportOutOfMemoryTest`, using its existing way of forcing the retry:

```kotlin
@Test fun aBlurStrokeIsAsBlurredInAnExportRetriedSmaller()
// striped photo with a blur stroke over the stripes: in the halved export, the pixels under the
// stroke are within 8 of 128 on every channel, as in the full-size export.
```

- [ ] **Step 2: Run** `./gradlew :data:connectedDebugAndroidTest --tests '*BlurredPhotoTest*' --tests '*MarkRendererTest*' --tests '*ExportOutOfMemoryTest*'`. Expected: does not compile.
- [ ] **Step 3: Implement `BlurredPhoto.of`.** Shrink by area averaging, never by point or plain bilinear sampling from full size: halve with filtering until the longer side is under `2 * LONG_EDGE_PX`, then scale to `LONG_EDGE_PX` (never up), then one 3x3 box pass. Keep the source's colour space and `ARGB_8888`. Do not recycle `photo`.
- [ ] **Step 4: Implement blur strokes in `MarkRenderer`.** A blur stroke is drawn with a `BitmapShader(blurred.bitmap, CLAMP, CLAMP)` whose local matrix scales the bitmap onto `imageSize`, with bitmap filtering on and alpha 255; the mark's colour is ignored. A filled blur stroke draws its closed path as fill-and-stroke with the same shader. With `blurred == null`, paint `0xFF808080` instead. Keep the shader's paint in `DrawScratch` and build the shader once per `BlurredPhoto`, not per stroke.
- [ ] **Step 5: Wire the export.** In `AndroidImageExporter.draw`, when `doc.marks` holds a blur stroke, build `BlurredPhoto.of(source.bitmap, source.fullSize)`, pass it to `renderer.draw`, and recycle it in a `finally`.
- [ ] **Step 6: Run** the Step 2 command, then `./gradlew :data:connectedDebugAndroidTest`. Expected: all pass.
- [ ] **Step 7: Check on a real photo.** Export a photo where a licence plate (or a line of text) spans a tenth of the width with a blur stroke over it. It must be unreadable. If it is not, lower `LONG_EDGE_PX` and update `theLongerSideIsFortyEightPixels`; report the value chosen.
- [ ] **Step 8: Commit** `[render] Added blur strokes, drawn from a blurred copy of the photo on screen and in the export`

---

### Task 6: The tray and the canvas

**Files:**
- Create: `app/src/main/kotlin/com/dgmltn/markit/app/tray/OpacitySlider.kt`, `app/.../tray/BlurSwatch.kt`
- Modify: `app/.../tray/ColorRow.kt`, `app/.../tray/DrawTray.kt`, `app/.../editor/EditorScreen.kt`, `app/.../editor/EditorCanvas.kt`, `app/.../icons/MarkItIcons.kt` (if the swatch needs an icon), `app/src/main/res/values/strings.xml`
- Check: `app/.../editor/Panel.kt` and `FloatingBarPlacement.kt` for a fixed tray height (the sticker placeholder uses `94.dp`, two rows)
- Test: create `app/src/androidTest/kotlin/com/dgmltn/markit/app/tray/OpacitySliderTest.kt`, `DrawTrayTest.kt`

**Interfaces:**
- Consumes: `EditorIntent.SetOpacity`, `PreviewOpacity`, `SetBlurInk`; `ToolStyle.opacity`, `ToolStyle.blur`, `HIGHLIGHTER_OPACITY`; `StrokeMark.blur`; `ArgbColor.opacity`, `withOpacity`; `BlurredPhoto.of`; `MarkRenderer.draw(..., blurred)`.
- Produces:

```kotlin
@Composable
fun OpacitySlider(
    opacity: Float,
    onOpacityChange: (Float) -> Unit,
    onOpacityCommit: (Float) -> Unit,
    color: Color,
    contentDescription: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
)

// ColorRow gains, after onCustomColor:
//   blurSelected: Boolean = false, onBlur: (() -> Unit)? = null   // null hides the blur swatch

// DrawTray gains: opacity: Float, opacityDescription: String, blur: Boolean,
//   onOpacityChange: (Float) -> Unit, onOpacityCommit: (Float) -> Unit, onBlur: (() -> Unit)?

// EditorCanvas builds remember(preview, imageSize) { BlurredPhoto.of(preview, imageSize) }
// and passes it to renderer.draw.
```

- Strings: `pen_opacity` "Pen opacity", `arrow_opacity` "Arrow opacity", `ink_blur` "Blur".

- [ ] **Step 1: Write the failing tests**, in the style of `ThicknessSliderTest` and `TextTrayTest`

`OpacitySliderTest`:

```kotlin
@Test fun itReportsTenPercentStepsFromTenToOneHundred()
@Test fun itAnnouncesItsValueAsAPercentage()            // stateDescription "40%"
@Test fun enteringAndLeavingTheHighlighterStopTicksOnceEach()
@Test fun changesFromOutsideDoNotTick()
@Test fun aDragCommitsOnceOnRelease()
@Test fun disabledItIgnoresDrags()
```

`DrawTrayTest`:

```kotlin
@Test fun thePenTrayShowsTheBlurSwatchAndTheArrowTrayDoesNot()   // onBlur = null hides it
@Test fun tappingBlurCallsOnBlur()
@Test fun withBlurPickedNoColourSwatchIsSelectedAndOpacityIsDisabled()
@Test fun aPaletteColourIsSelectedWhateverTheOpacity()
// color = Palette.Red, opacity = 0.4f: the Red swatch is selected, not the custom swatch.
```

- [ ] **Step 2: Run** `./gradlew :app:connectedDebugAndroidTest --tests '*OpacitySliderTest*' --tests '*DrawTrayTest*'`. Expected: does not compile.
- [ ] **Step 3: Implement `OpacitySlider`.** Same track, thumb and height as `ThicknessSlider`; share its private parts by extracting them rather than copying. A faint dot at the left, a solid dot at the right, a small mark on the track at 40%. Haptic tick on entering and leaving the 40% stop by hand, as the no-outline stop does.
- [ ] **Step 4: Implement the blur swatch and `ColorRow`.** The swatch sits after the custom swatch, is named by `ink_blur`, and reads as blurred (a soft checker or frosted fill; your call). With `blurSelected`, no colour swatch and not the custom swatch carries the ring. Add previews for both `ColorRow` states and check the row of eight still fits at 360 dp wide.
- [ ] **Step 5: Implement `DrawTray` and `DrawToolTray`.** `DrawTray` adds the opacity slider under thickness and passes blur through. In `EditorScreen.DrawToolTray`: colour is the selected mark's or style's colour made opaque, opacity is the mark's `color.opacity` or `style.opacity`, blur is the selected stroke's `blur` or `style.blur`, `onBlur` is non-null only for the Pen (or a selected stroke). Opacity is disabled while blur is true. The custom colour dialog opens on the opaque colour. Update the tray previews.
- [ ] **Step 6: Tray height.** If `Panel` or the floating bar assumes a two-row tray, make the Pen and Arrow tray's three rows fit without the canvas jumping when switching tools; report what you changed.
- [ ] **Step 7: Wire `EditorCanvas`** as in Interfaces, and add a preview with a blur stroke.
- [ ] **Step 8: Run** `./gradlew :app:connectedDebugAndroidTest :app:testDebugUnitTest`. Expected: all pass.
- [ ] **Step 9: Run the app** on a phone: open a photo (lands on Crop), highlight text with yellow at 40%, blur a region with a filled loop, crop, share, and confirm the saved file matches the screen.
- [ ] **Step 10: Commit** `[editor] Added an opacity slider to the Pen and Arrow trays and a blur ink to the Pen tray`

---

### Task 7: Docs and the full check

**Files:**
- Modify: `ARCHITECTURE.md` ("Editor state" and "One renderer"), `README.md` and module READMEs where they describe the tools or the starting tool, `resources/docs/KNOWN-ISSUES.md` if anything above was left unverified on a device

- [ ] **Step 1: Update the docs.** "One renderer" says a blur stroke is painted from a blurred copy of the photo that the caller supplies, built from the preview on screen and from the decoded source in the export. "Editor state" says the editor opens on Crop and that a mark's opacity is its colour's alpha.
- [ ] **Step 2: Run** `./gradlew build ktfmtCheck detekt`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 3: Commit** `[docs] Described opening on Crop, see-through ink and blur ink`
