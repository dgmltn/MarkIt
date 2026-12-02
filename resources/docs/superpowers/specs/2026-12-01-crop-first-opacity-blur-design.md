# Crop first, see-through ink, blur ink

> **Revised 2026-12-01 after trying it.** This replaces the opacity slider, the blur swatch beside
> six colours, and colour/blur swapping described below. The third tray row cost too much canvas.
>
> - The tray keeps two rows at its original 112dp: inks and colours, above thickness.
> - The inks are Solid, Highlight (always 40%) and Blur. The Arrow has no Blur, and keeps its place
>   empty. Solid and Highlight are squiggles in their colour, and Blur is a pixelated checkerboard.
> - The Pen and Arrow colours are red, yellow, black and blue. Text and Sticker show those four in
>   the same place and three more on their left: white, green and purple.
> - The seven dots of every tray are equally far apart. A faint line sets the Pen and Arrow inks apart
>   from the colours; the other trays have none.
> - The solid Pen starts in the first of the four, and the highlighter, Arrow and Text in the second.
>   Replacing a colour moves every tool using it to the new one.
> - Holding any of the seven opens the picker to replace it, picks the new colour and keeps it for
>   good. There is no rainbow dot. A tip says so once. Undo does not bring a replaced colour back.
> - Each ink remembers its own colour and width. For the Pen: red 8dp, yellow 20dp, blur 24dp. Both
>   Arrow inks start yellow at 8dp.
> - Colours are off while Blur is in use, so picking one never reveals what a blur stroke hides.
> - A closed blur loop is filled when drawn or when turned into blur. Fill turns that off.
> - A filled Solid stroke tints its inside at 40%, and a filled Highlight is an even 40% all over.
>   This replaces the quarter-strength fill described below.
> - The colour picker offers all seven default colours. Tapping one loads it; Done applies it.
> - A stroke that encloses something covers its line only, its inside, or all of the photo outside
>   it. One button cycles the three. A stroke encloses something when its ends roughly meet or it
>   crosses itself, so a lasso with a long tail counts. Inverted strokes keep all their insides
>   between them and never cover another mark. Nothing is erased to transparent.
> - While any stroke covers the outside, every filled stroke is a keyhole in that one cover, which
>   they share in one ink. Inverting a filled stroke inverts them all in its ink; tapping a keyhole
>   puts the rest back to filled and it to line only. A filled loop drawn meanwhile joins in.
> - Rejected: one button cycling the inks, which hides Blur and lets a stray tap undo a redaction.
> - The blurred copy is 16 px on its longer side and opaque; at 48 px a close-up plate was readable.

## Intent

Three changes to the editor:

1. A photo opens on the Crop tool instead of the Pen.
2. Pen and Arrow can paint see-through, mainly to highlight text in a screenshot.
3. The Pen can paint blur, to hide something in the photo such as a licence plate.

## Goals

- Every photo, new or restored, opens with the crop frame showing.
- Highlighting is one slider away, and a highlighter stroke is an even tint.
- A blurred licence plate cannot be read, on screen or in the exported file, on every supported
  Android version (API 26 and up).

## Non-goals

- Opacity for text or stickers.
- Blur on the Arrow tool.
- Blurring marks that sit under the stroke. Blur ink blurs the photo only.
- An adjustable blur strength.
- A soft or decorative blur.

## Anti-goals

- A blur that looks hidden in the editor but is readable in the export, or the reverse.
- A blur that can be made too weak to hide a plate, by a slider, by opacity or by a large photo.

## Decided with Doug

- Blur is for redaction, so its strength is fixed and heavy.
- Opacity is for highlighting.

## Approaches to blur

1. **Reveal a pre-blurred copy of the photo (chosen).** Make one heavily blurred copy of the photo
   and paint each blur stroke with it, using the stroke as the mask. Works on API 26, costs one
   small bitmap, and the screen and the export use the same code. It cannot blur other marks, which
   is a non-goal.
2. **Platform blur effect on each stroke.** Blurs anything under the stroke, marks included, but
   needs API 31, so API 26 to 30 would need a second implementation that would not match.
3. **Bake blurred pixels into the photo.** Simple to draw, but the stroke stops being a mark: it
   could not be selected, moved, deleted or undone like the others, and the stored edit would need
   to hold pixels.

Chosen: 1. It is the only one that looks identical everywhere the app runs and keeps a blur stroke
an ordinary mark.

## Design

### 1. Crop first

`EditorState` starts on `Tool.Crop` with a crop session open on the document's transform, the same
state `SelectTool(Tool.Crop)` produces. This holds for a newly opened photo and for a restored
edit.

### 2. Opacity

- `ToolStyle` gains an opacity in 0..1, default 1, kept per tool for Pen and Arrow.
- A mark carries its opacity in the alpha of its existing `ArgbColor`, so the stored document
  format does not change. Picking a swatch or a custom colour keeps the tool's opacity.
- The Pen and Arrow tray gains an opacity slider under thickness. It previews and commits like the
  thickness slider, and adjusts the selected stroke or arrow when one is selected.
- The slider runs from 10% to 100% and snaps to 40%, the highlighter stop, with a haptic tick.
- One mark is one even tint. A stroke that crosses itself does not darken there, and an arrow's
  shaft and head do not darken where they overlap. Separate marks do build up over each other.
- A filled stroke keeps its fill at a quarter of the stroke's alpha, as now.

### 3. Blur ink

- The Pen tray's colour row gains a blur swatch. Picking it makes the Pen paint blur; picking any
  colour goes back to paint. The Arrow tray does not show it.
- `StrokeMark` gains `blur: Boolean = false`. The default lets stored edits from before this
  change load.
- A blur stroke ignores colour and opacity and is always fully opaque. The opacity slider is
  disabled while blur ink is picked or a blur stroke is selected.
- Fill works: a filled blur stroke blurs its whole inside, fully, not at a quarter.
- Thickness, selection, move, delete and undo work as for any stroke. Picking a colour with a blur
  stroke selected turns it into a paint stroke, and the reverse.
- The blurred copy: scale the photo down so its longer side is about 48 pixels, soften it, and
  stretch it back over the image with filtering. Its strength is therefore a fixed share of the
  photo, whatever the photo's resolution. `MarkRenderer` takes it from the caller, which already
  supplies the photo: the canvas derives it from the preview bitmap and the export from the decoded
  source, including when the export retries at a smaller size.
- The blurred copy is taken from the unrotated, uncropped photo and drawn in image space, so
  cropping, rotating or flipping afterwards does not change what a blur stroke hides.

## Left to the builder

- The exact size and softening of the blurred copy. It must make a plate that fills a tenth of the
  photo's width unreadable; check on a real photo.
- How the blur swatch looks, and its strings and content descriptions.
- The slider's look. Reuse `ThicknessSlider`'s parts where that is natural.
- How one mark is kept an even tint (a layer per see-through mark is the plain way).
- Where the blurred copy is cached, and that it is released with the photo.
- Tests: reducer tests for the new intents and the initial tool, a renderer test that a blur
  stroke's pixels come from the blurred copy and match between screen and export paths, a stored
  edit from before this change still loading, and tray UI tests like the existing ones.
- Update `ARCHITECTURE.md` (the "One renderer" section) and the README if it describes the tools.
