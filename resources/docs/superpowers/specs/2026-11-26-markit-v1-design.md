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
- **Emoji search:** a bundled name list of the Unicode emoji set, searched by substring.
- **Orientation:** portrait-locked in v1.
- **Versions:** latest stable, pinned from live registry metadata. SDK levels and JDK version in
  `gradle.properties`.
- **Section 11 of the spec:** every default as written.

## Left to the builder

Everything else in the spec, following its build order (section 12).
