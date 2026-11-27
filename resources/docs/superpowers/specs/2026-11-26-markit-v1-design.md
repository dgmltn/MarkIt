# MarkIt v1: design decisions

`resources/docs/SPEC.md` is the design. This records the decisions made on top of it before
building. Where the two disagree, this document wins.

Design reference: `resources/design/claude-design-canvas/` (a copy of the nine Claude Design
screens, 390 x 844 px each, 1 px = 1 dp).

## Intent

A single-screen Android editor: open on a photo, crop it, add pen, arrow, text and sticker marks
that stay editable, then share, save or copy a re-encoded copy with all metadata stripped.

## Approaches

**Rendering marks**

1. One renderer on `android.graphics.Canvas`, used by the screen (through Compose's native canvas)
   and by the full-resolution export. **Chosen.** Acceptance criterion 5 requires the export to
   look the same as the preview, and one code path makes that true by construction.
2. Compose `DrawScope` on screen and a separate bitmap renderer for export. Rejected: two
   implementations of text layout, sticker outlines and arrowheads would drift.

**Undo history**

1. Immutable `EditorDocument` snapshots. **Chosen.** Documents are small and the model is already
   immutable, so undo and redo are two stacks.
2. Command objects with inverses. Rejected: more code for no benefit at this size.

## Decisions

Decided by Doug:

- **UI font:** the system font. Inter is not bundled.
- **Crop gestures:** in the Crop tool, two fingers on the picture pinch-zoom and rotate it (any angle)
  beneath the crop frame. The spec's `ImageTransform` (crop rect plus 90 degree steps) therefore
  becomes a crop box with a centre, size and free rotation angle. The crop box always stays inside
  the picture, so an export never has empty corners.
- **Crop commits:** the Crop tool has no Apply or Cancel. It keeps the standard top bar (close,
  undo, redo, Share), and each finished crop action (a frame drag, a two-finger gesture, Rotate,
  Flip, Reset, an aspect chip that changes the box) is one undo step. Leaving the tool keeps the
  crop. This overrides the spec's Crop top bar (Cancel / "Crop" / Apply).
- **No callouts:** stickers are emoji only. The spec's and the Stickers screen's Callouts section
  (numbered, check, cross and speech badges) is removed. A stored edit from an earlier build that
  holds a callout cannot be read, so it is deleted and the app starts fresh.
- **Sticker panel:** below the search field, a Recent row (the last 7 distinct emoji placed from
  the panel, most recent first, kept across launches on the device) shows while the search is
  blank, then the Emoji grid.
- **Typed emoji and related search:** any emoji typed or pasted into the search field shows first
  under "From your keyboard" and can be placed, even when it is not in the bundled list. Search
  matches emoji names and their English CLDR keywords; a search of only emoji shows a Related
  section of emoji sharing keywords with them.
- **Sticker outline tray:** the outline colours are the standard colour row of the other trays
  (the full palette plus the custom swatch). The Outline toggle is gone: the left end of the width
  slider is a "no outline" stop, shown by a slashed-circle icon, with a haptic tick on entering
  and leaving it. The colour row is dimmed and disabled while there is no outline. This overrides
  the spec's Outline toggle and four outline colours (section 5.6).
- **Cold start after a finished edit:** a launcher start of a new task (not a recreation after
  process death) does not reopen the stored edit when it was shared, saved to Photos or copied and
  has not changed since: the stored edit is forgotten and the picker opens. An edit with changes
  since its last export, or never exported, is restored as before. A share counts as an export
  for this rule only once a target is picked in the share sheet; backing out of it does not. The
  same holds in the editor: a share marks the edit clean, so Close no longer asks "Discard
  changes?", only once a target is picked; Save and Copy mark it clean when they succeed. A
  restore after process death always brings the edit back, and an exported, unchanged one starts
  with nothing to discard.
- **Curve straightens:** Curve, in the floating bar of a selected arrow, is lit exactly when the
  bend handle shows. On a bent arrow it is lit, and tapping it straightens the arrow as one undo
  step; on a straight arrow it shows or hides the bend handle without an undo step. Undoing a bend
  made after Curve showed the handle leaves the arrow straight with the handle still shown and
  Curve lit. Double-tapping the bend handle straightens the arrow and hides the handle; on a
  straight arrow that is no undo step. Each arrow
  selected shows its own state: a newly selected straight arrow is unlit with no bend handle. With
  no arrow selected there is no Curve control (the Arrow screen shows none), so there is no
  tool-level Curve setting and new arrows are always straight.
- **Milestones:** work stops for Doug to try the app at three points: drawing works, editing works,
  export and share work. Debug builds may be installed on the connected device.

Claude's calls (not yet contradicted):

- **Package:** `com.dgmltn.markit`.
- **Modules:** `:domain`, `:data`, `:app` as the spec lays out. The theme and tokens live in `:app`
  rather than a separate `:design` module; this is the tiny-app exception.
- **Text mark font:** the system sans at weight 800, since Inter is not bundled.
- **Text mark handles:** four corner handles plus rotate, as the canvas draws them. The spec's
  "same handle set as shape" is overridden by the canvas for this visual detail.
- **Process death:** the document is saved as a small kotlinx.serialization JSON file in app
  storage on every committed edit, and restored on launch when the source URI is still readable.
- **Custom colour:** a simple HSV picker in a dialog.
- **Close button:** behaves like hardware back at the root: asks to discard if there are unsaved
  edits, then finishes the activity.
- **Emoji search:** a bundled list of the Unicode emoji set with names and CLDR keywords,
  searched by substring.
- **Orientation:** portrait-locked in v1.
- **Versions:** latest stable, pinned from live registry metadata. SDK levels and JDK version in
  `gradle.properties`.
- **Section 11 of the spec:** every default as written.

## Left to the builder

Everything else in the spec, following its build order (section 12).
