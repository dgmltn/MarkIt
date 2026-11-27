# MarkIt: Product and Engineering Spec

> `resources/docs/superpowers/specs/2026-11-26-markit-v1-design.md` overrides this spec where they differ, including its crop (Cancel/Apply), callouts, Outline toggle and "no floating bar for text" sections.

A simple Android app for quickly marking up a photo you just shot and sharing it. It is an editor only. There is no gallery, grid, library or organizer.

Design reference (Claude Design canvas, 9 screens): https://claude.ai/artifact/E96Kr93GN2Lc4HfjNjQgN7

Treat the canvas as the source of truth for layout, spacing and visual detail. This document is the source of truth for behavior, architecture and anything the canvas cannot show.

---

## 1. Goals and non-goals

**Goals**
- From "I just took a photo" to "marked up and sent" in a few taps.
- Crop, pen, arrow, text, and emoji/sticker markup, all editable after they are placed.
- Automatically strip location (and all other) metadata on export. No setting, no prompt.
- Beautiful and beautifully simple. One screen, one persistent toolbar, no modes to learn.

**Non-goals**
- No photo library, albums, grid or search.
- No filters, color adjustments, blur/pixelate, or collage.
- No accounts, cloud sync or analytics.
- Android only. No iOS, no multiplatform targets.

---

## 2. Tech stack and preferences

- Kotlin and **Jetpack Compose for Android only**. This is not a Compose Multiplatform or KMP app, so use Android APIs directly (no `expect/actual`).
- Android: minSdk 26, targetSdk latest stable.
- Clean architecture: domain (pure Kotlin, no Android types), data, presentation.
- Use KMP-compatible libraries when they are an equal fit (Koin for DI, kotlinx.coroutines, kotlinx.serialization, Okio), but do not contort the design for portability.
- State: unidirectional data flow. One `EditorState` exposed as `StateFlow`, one `EditorIntent` sealed interface in, reducer-style updates, `ViewModel` as the holder.
- Material 3 with dynamic color (Material You). Edge-to-edge.
- Run ktfmt, detekt and compose-rules from the start (there is a `kotlin-code-quality-setup` skill for this).

Suggested module layout:

```
:domain      markup model, geometry, undo/redo, use cases (pure Kotlin/JVM module, fast unit tests)
:data        image decode/export, MediaStore, FileProvider, clipboard (Android library module)
:app         Compose UI, theme and tokens, Activity, intent filters, DI wiring
```

---

## 3. User flow

1. **Entry.** The app opens with a photo already loaded. Entry points, in priority order:
   - `ACTION_EDIT` and `ACTION_SEND` intent filters for `image/*` (so "Edit with MarkIt" from the camera/gallery and "Share to MarkIt" both work).
   - Launcher icon: opens the Android photo picker (`PickVisualMedia`) immediately. No custom landing screen. (Not designed; keep it to a plain system picker.)
2. **Edit.** Single editor screen (section 5). Tools along the bottom, Share top right.
3. **Share.** Tapping Share opens a bottom sheet with Share (system chooser), Save to Photos, and Copy (section 8).
4. **Done.** The original photo is never modified. Exports are new files.

---

## 4. Architecture

### 4.1 Coordinate system (important)

All marks are stored in **original image pixel space**, not screen space. Crop, rotate and flip are a separate `ImageTransform` applied at render and export time. This means:
- Cropping later never distorts or loses marks (marks outside the crop are simply clipped, and reappear if the crop is widened).
- Export renders at full source resolution regardless of the on-screen size.
- Handles and hit targets are sized in dp on screen and converted to image space for hit-testing.

### 4.2 Domain model (sketch)

```kotlin
data class EditorDocument(
    val source: ImageRef,          // opaque handle, original is never mutated
    val transform: ImageTransform, // crop rect (image space), rotation in 90 degree steps, flipH
    val marks: List<Mark>,         // z-ordered, last is on top
)

sealed interface Mark {
    val id: MarkId
    // Free-form marks (Stroke) carry points; transformable marks carry a Transform2D.
}

data class StrokeMark(
    val id: MarkId,
    val points: List<Point>,        // smoothed on commit, in image space
    val color: ArgbColor,
    val width: Float,               // image-space px
    val fill: Boolean,              // fills the closed path at ~25% alpha of color
    val transform: Transform2D,     // translate, scale (x and y independent), rotate
) : Mark

data class ArrowMark(
    val id: MarkId,
    val start: Point, val end: Point,
    val bend: Point?,               // null = straight, else quadratic control point
    val head: ArrowHead,            // Filled, Open, None
    val color: ArgbColor, val width: Float,
) : Mark

data class TextMark(
    val id: MarkId, val text: String, val style: TextStyleKind, // Plain, Box, Outline
    val color: ArgbColor, val transform: Transform2D, // scale drives font size
) : Mark

data class StickerMark(
    val id: MarkId, val content: StickerContent,  // Emoji(codepoints) or Callout(kind)
    val outline: StickerOutline,                  // enabled, color, width
    val transform: Transform2D, val flipped: Boolean,
) : Mark
```

### 4.3 Undo / redo

- Command-based history over `EditorDocument` (or immutable snapshots, since documents are small). Every committed gesture is one undo step: a finished stroke, a finished handle drag, a color change, a delete, a crop apply.
- Redo is cleared on any new edit.
- Undo and Redo buttons are disabled (dimmed) when their stack is empty.
- Live gestures (mid-drag) update a transient state and commit once on release.

### 4.4 Metadata stripping (hard requirement)

- Export always **re-encodes from decoded pixels** into a fresh file. Never copy bytes or EXIF from the source.
- Before decoding, read the EXIF orientation and bake it into the pixels so the image still looks right once EXIF is gone.
- The output must contain no GPS, no device make/model, no timestamps, no thumbnail, no maker notes, no XMP/IPTC. (Strip everything, not only location.)
- Do not request `ACCESS_MEDIA_LOCATION` or any location permission. The app has no location access at all.
- Output format: JPEG quality 95 for JPEG/HEIC sources, PNG for PNG sources. Preserve the source color space where the platform allows (Display P3 sources stay P3).
- Add an automated test that exports a fixture JPEG containing GPS EXIF and asserts the output has none (parse with an EXIF reader in the test and assert all tags are absent).

### 4.5 Data layer interfaces

```kotlin
interface ImageSource   { suspend fun load(ref: ImageRef): DecodedImage }   // applies EXIF orientation
interface ImageExporter { suspend fun render(doc: EditorDocument): ExportedImage } // renders full-res, strips metadata
interface ImageSaver    { suspend fun saveToGallery(img: ExportedImage): SavedUri }
interface ImageSharer   { fun share(img: ExportedImage) }
interface Clipboard     { fun copy(img: ExportedImage) }
```

Android implementations (in `:data`):
- **Save:** MediaStore, `Pictures/MarkIt`, using `IS_PENDING` then clear. No storage permission needed on API 29+; use `WRITE_EXTERNAL_STORAGE` only up to API 28.
- **Share:** write to app cache, expose with `FileProvider`, `ACTION_SEND` with `image/jpeg` (or png) and `FLAG_GRANT_READ_URI_PERMISSION`, wrapped in `Intent.createChooser`.
- **Copy:** `ClipData.newUri` with the same FileProvider URI. Show a brief confirmation (snackbar/toast).
- Clean the share cache on app start.

---

## 5. Editor screen

Fixed layout, top to bottom (390 x 844 reference; make it flexible):

| Region | Spec |
|---|---|
| Top bar | 44dp targets. Close (left), spacer, Undo, Redo, Share pill (right, accent filled, 44dp tall, share icon + "Share"). |
| Canvas | Photo fitted and centered (fit, not fill), pan/zoom not required in v1. Marks render on top. |
| Panel | Rounded top (24dp), surface color. Tray (112dp) above Toolbar (104dp including bottom inset). |
| Toolbar | 5 equal items: Crop, Pen, Arrow, Text, Sticker. Each 68 x 64dp, icon 24dp + 12sp label. Active item uses the tonal container + accent. |

Rules:
- Switching tools never discards anything. Marks persist across tool changes.
- The **tray** is contextual. It shows the controls for the active tool, or for the selected mark if one is selected.
- All interactive targets are at least 44dp.
- **Tap a mark to select it**, in any tool. Tapping empty canvas deselects. Selecting a mark does not change the active tool unless it belongs to a different one (selecting a text mark while on Pen switches to Text), and the tray then shows that mark's controls.

### 5.1 Crop (screen "1 Crop")

- Top bar changes to: Cancel (text button, left), "Crop" title (center), Apply (accent pill with check, right).
- Crop frame: 1.5dp white border, rule-of-thirds grid at 35% white, thick L-shaped corner handles and short edge handles, area outside dimmed to about 66% black.
- Tray row 1: aspect chips **Free** (default), **1:1**, **4:3**, **3:4**, **16:9**. Selected chip is inverted (light fill, dark text). Choosing a ratio snaps the frame to that ratio, keeping it centered.
- Tray row 2: **Rotate** (90 degrees counter-clockwise per tap), **Flip** (horizontal), **Reset**.
- Dragging corners/edges resizes, dragging inside moves. Frame stays within the image bounds.
- Apply commits `ImageTransform` as one undo step. Cancel discards.
- Existing marks stay in image space and are clipped or revealed accordingly.

### 5.2 Pen (screen "2 Pen")

- Freehand drawing with finger or stylus. Smooth the stroke on commit (e.g. Catmull-Rom or Chaikin) so a hand-drawn circle looks clean without becoming a perfect ellipse.
- Round caps and joins.
- Tray row 1: 6 color swatches plus a custom picker swatch (rainbow ring). Palette: red `#FF3B30` (default), yellow `#FFD60A`, white `#FFFFFF`, black `#000000`, blue `#0A84FF`, green `#30D158`. Selected swatch has a 2dp ring offset 3dp. Swatch visual 30dp, hit target 44dp.
- Tray row 2: thickness slider, small dot to large dot. Range 1 to 24 (screen-relative, scale to image space by image/screen ratio so a stroke looks the same on screen and in the export). Default about 8.
- Changing color or thickness with no selection sets the default for the next stroke. With a mark selected, it edits that mark.

### 5.3 Arrow (screen "3 Arrow")

- Drag from tail to head creates an arrow. Release commits.
- Arrowhead sized proportionally to stroke width (about 3.5x width length, 2x width half-spread).
- Same tray as Pen (color and thickness). Default color yellow in the design, but default is simply "last used color per tool".
- Straight by default.

### 5.4 Text (screen "4 Text")

- Tapping the canvas with the Text tool, or tapping an existing text mark, opens inline editing with the system keyboard. Placing text shows the cursor in a new mark centered on the tap point.
- Styles via segmented control: **Plain** (colored text with a soft shadow), **Box** (text on a filled rounded rect, box = chosen color, text auto-contrast), **Outline** (text with contrasting stroke).
- Color row as in Pen. Delete button (trash) at the end of the tray row 2.
- Default font: bold, heavy weight (Inter ExtraBold or system equivalent), letter spacing about -0.5sp.
- Resize and rotate: see section 6.

### 5.5 Sticker (screen "5 Stickers")

- Tapping the Sticker tool opens a picker bottom sheet over the lower part of the screen (photo stays visible above it).
- Sheet: grabber, search field ("Search emoji"), **Emoji** section (7-column grid, 30sp glyphs, 50dp cells), **Callouts** section (numbered badges 1 2 3 in red/yellow/blue, check badge, cross badge, speech bubble).
- Tapping an item places it centered in the visible canvas, selected, and closes the sheet.
- Emoji rendering: use the platform emoji font (Noto Color Emoji on Android). Render each emoji to a bitmap at placement so scaling stays crisp (re-render at final scale on export).
- Emoji set: provide a sensible default grid plus search over the full Unicode emoji set (use `androidx.emoji2` or a bundled CLDR name list for search).

### 5.6 Sticker outline (screen "9 Edit sticker")

Stickers get a die-cut edge, like a sticker on the photo.

- On by default: white, width 5 (range 1 to 12), with a soft drop shadow (about 4dp offset, 8dp blur, 40% black).
- Tray row 1: **Outline** toggle pill (accent when on) plus outline colors: white (default), black, red `#FF3B30`, yellow `#FFD60A`.
- Tray row 2: width slider.
- Implementation: render the sticker glyph to an ARGB bitmap, take its alpha channel, **dilate** by the outline radius (a circular structuring element, not a square, so corners are round), fill the dilated mask with the outline color, draw it first, then draw the glyph on top, then the shadow underneath. Do this once per change and cache the bitmap. Do not use text stroke APIs (they do not apply to color emoji).
- Outline width is expressed in image space so the look is identical in the export.

---

## 6. Editing marks after they are drawn

Screens "7 Edit shape", "8 Edit arrow", "9 Edit sticker".

**Selection chrome**
- Selected mark shows handles, a floating action bar near it, and its settings in the tray.
- Handles are 14 to 24dp visual, 44dp hit target. White fill with a 2dp near-black ring and a soft shadow for visibility on any photo.
- Floating action bar: a pill (about 52dp tall, dark surface at about 94% opacity, 26dp radius, elevation shadow) with 44dp icon buttons. Place it above the selection, or below if there is no room, always fully on screen. Never over the Share button or the panel.
- A short hint chip appears at the bottom of the canvas the first time each kind of mark is selected, and is dismissed on the next touch (screen shows: "Drag handles to resize, twist to rotate" and "Drag ends to move, drag the middle to bend").

**Shape (pen strokes), screen 7**
- Bounding box with 8 resize handles (corners, edge midpoints) and a rotate handle above top center connected by a thin line.
- Corner handles scale proportionally by default; edge handles stretch on one axis. Pinch and twist gestures on the mark also scale and rotate it. One finger drag on the body moves it.
- Floating bar: **Fill** (toggles translucent fill, only meaningful for roughly closed strokes, otherwise disabled), **Duplicate** (offset copy), **Bring to front**, **Delete**.

**Arrow, screen 8**
- Two end handles (move start or head independently), one midpoint handle (accent filled) that bends the arrow into a quadratic curve. Double tap the midpoint handle to straighten.
- The arrowhead orients to the curve tangent at the end.
- Floating bar: **Curve** toggle (shows the midpoint handle, active state tonal), **Head style** (cycles Filled, Open, None), **Duplicate**, **Delete**.

**Text and sticker**
- Same handle set as shape but corner handles always scale uniformly. Rotate handle above.
- Text: double tap to edit the string. Floating bar for stickers: **Flip**, **Duplicate**, **Delete**.
- Min and max scale clamps so a mark can never be made unselectable (min on-screen size 24dp, max about 4x the canvas).

**Common**
- Every completed gesture is one undo step.
- Dragging a selected mark partly off canvas is allowed, but its center must stay inside the image bounds.
- Hardware back: deselect, then close sheet, then confirm-discard if there are unsaved edits.

---

## 7. Design system and tokens

Dark UI so the photo is the star.

| Token | Value |
|---|---|
| Background | `#0D0E10` |
| Panel surface | `#17191C` |
| Neutral container (chips, inactive buttons) | `#2A2D33` |
| Text | `#F5F5F2` |
| Muted text and inactive icons | `#A7ABB2` |
| Disabled icon | `#5A5E66` |
| Success (location removed chip) | text `#5BE17F`, bg `rgba(48,209,88,.14)` |
| Scrim behind share sheet | `rgba(13,14,16,.55)` |

**Accent: Material You.** The UI accent (Share pill, Apply, active tool, Outline toggle, bend handle, toggle states) comes from dynamic color on Android 12+ (use the wallpaper-derived primary). Fall back to yellow `#FFD60A` on older devices or if dynamic color is unavailable.
- `onAccent` is chosen for contrast (dark `#0D0E10` on light accents, white on dark).
- The **active toolbar item container** is the accent mixed about 20% into the neutral container `#2A2D33`.
- The panel and background stay neutral dark regardless of accent (a later pass could tint surfaces).
- Markup colors are independent of the UI accent and never change with the wallpaper.

**Type:** Inter if bundled (500, 600, 700, 800), else the system sans. Sizes: toolbar labels 12sp, chips and buttons 14 to 15sp, primary button 17sp, share sheet title 19sp, text mark default 30sp bold.

**Shape and spacing:** panel top radius 24dp, pills fully rounded, floating bar radius 26dp. 44dp minimum touch targets. Minimum text contrast 4.5:1.

**Icons:** simple 24dp stroke icons, 1.8dp stroke, round caps and joins (Lucide-style, as used in the canvas). Use Material Symbols or Lucide equivalents.

**Motion:** keep it subtle. Tray content cross-fades (150ms) when the tool or selection changes. Sheets slide up with a standard decelerate curve. Handles do not animate.

**Accessibility:** every icon-only button gets a content description (the canvas aria-labels are the intended strings). Swatches announce their color name and selected state. Sliders expose value. Marks are not individually TalkBack-navigable in v1, but all tool controls are.

---

## 8. Save and share (screen "6 Save and share")

Tapping the top-right Share pill renders the export in the background and opens a bottom sheet over a scrim:

- Title "Ready to share" and a close X (returns to editing).
- Green chip with shield-check icon: "Location and camera info removed". This is shown always. It must be true (see 4.4).
- Primary full-width button **Share** (accent): opens the system chooser with the exported image.
- Secondary side-by-side buttons **Save to Photos** and **Copy**.
- Caption: "Your original photo stays untouched."
- After Save: button briefly shows a check and "Saved" and the sheet stays open. After Copy: "Copied". Failures show a clear inline error with Retry.
- Rendering the export is async. The sheet opens immediately, with buttons in a loading state until the export is ready (target under 1 second for a 12MP photo).
- Saving twice should not create duplicates (reuse the saved URI for the same edit state).

---

## 9. Edge cases

- **Large images** (up to about 50MP): decode a downsampled bitmap for on-screen editing, keep the original URI for full-res export. Render export in tiles if needed to avoid OOM.
- **EXIF-rotated photos:** orientation applied on load, never double-applied on export.
- **HEIC/HEIF and wide-gamut sources:** supported on API 28+ via the platform decoder; export to JPEG.
- **Process death:** persist the document (marks, transform, source URI) so a returning user lands back in the edit. Use `SavedStateHandle` or a small serialized file in app storage.
- **Permission loss:** if the source URI becomes unreadable, show a clear error and offer to pick again.
- **Keyboard and text:** the canvas must not resize under the keyboard in a way that moves the photo. Pan the canvas only if the text mark would be covered.
- **Landscape and tablets:** the layout may stay portrait-locked in v1. If rotated, the tray and toolbar move to a side rail (out of scope for v1, just do not crash).
- **Dark and light system themes:** the editor is always dark. System bars should match.

---

## 10. Testing and acceptance

**Unit tests (pure JVM, in `:domain`)**
- Geometry: image-space to screen-space round trips under all transforms (crop, rotate x4, flip).
- Hit testing of handles and marks under rotation and scale.
- Undo/redo: every mutating intent is undoable, redo clears on new edit.
- Stroke smoothing is deterministic and does not move endpoints.
- Arrowhead geometry for straight and curved arrows.

**Instrumented / integration**
- Export strips metadata: fixture JPEG with GPS, make/model and timestamp in, parse the output, assert zero EXIF tags and no XMP/IPTC.
- Orientation fixture (EXIF rotation 6 and 8) exports upright.
- Save lands in `Pictures/MarkIt` with correct MIME and no duplicate on repeat.
- Share intent carries a readable content URI with read grant.

**Acceptance criteria**
1. Open a camera photo via "Edit with" and reach Share in 3 taps or fewer after drawing.
2. Draw a circle, add an arrow, add text, add an emoji. Each can be selected afterward, moved, resized, rotated, and recolored (where applicable), and each action undone.
3. A circle can be moved and resized after drawing. An arrow can have either end moved and be bent. A sticker's outline can be toggled, recolored, and have its width changed.
4. Crop to a part of the photo with a chosen aspect ratio, then continue marking up. Marks outside the crop do not appear in the export.
5. The exported file has no location or other EXIF metadata, the original file is byte-identical to before, and the export looks the same as the on-screen preview.
6. All controls are 44dp or larger, text contrast is 4.5:1 or better, and every icon button has a content description.
7. The accent follows the device's Material You color on Android 12+ and falls back to yellow elsewhere.

---

## 11. Open decisions and assumptions

These were not fully settled in design. The agent should implement the default and keep each easy to change.

- **Arrow head styles** (Filled, Open, None) and the cycle order: assumed, only the icon exists in the design.
- **Fill toggle on shapes:** assumed to be a 25% alpha fill of the stroke color, only for roughly closed strokes.
- **Pinch to zoom and pan the canvas:** not in v1.
- **Hold-to-snap shapes** (perfect circle/line after holding at the end of a stroke): not designed, not in v1, but a good follow-up.
- **Custom color picker:** the rainbow swatch opens the system or a simple HSV picker, not designed.
- **Launch with no photo:** goes straight to the system photo picker, no custom empty state.
- **Surface tinting with the Material You color:** not in v1.
- **Multiple pages or batch editing:** out of scope.
- **App icon and name styling:** not designed. Name is "MarkIt".

---

## 12. Suggested build order

1. Project scaffold, modules, DI, ktfmt/detekt/compose-rules, theme and tokens (with Material You accent).
2. Domain: `EditorDocument`, marks, transforms, undo/redo, with unit tests.
3. Image load (EXIF orientation), canvas rendering of the base photo, `ImageTransform` rendering.
4. Editor shell: top bar, panel, toolbar, tray switching.
5. Crop tool and its tests.
6. Pen, then Arrow, with color and thickness.
7. Selection system: hit testing, handles, floating bar, move/resize/rotate gestures (one implementation shared by all mark types).
8. Shape and arrow editing (bend handle, end handles, fill).
9. Text tool and styles.
10. Sticker picker, emoji rendering, outline pipeline.
11. Export pipeline with metadata stripping, plus its tests.
12. Share sheet: Share, Save, Copy.
13. Entry points (intent filters, picker), process-death restore, edge cases, accessibility pass.
