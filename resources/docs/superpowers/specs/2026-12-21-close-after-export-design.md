# Close after export, and a start screen with the last edit

Status: approved 2026-12-21, with `photopicker-compose` 1.0.0-alpha02 for layout A. Mockup: https://claude.ai/artifact/X9FSdgCvN1EFofDh4c9C4C (A and C)

## Intent

After a share, save or copy the person is finished, but Back still leads through MarkIt's share
sheet and editor. Exporting should end the visit. The start screen then offers the last edit, so
closing at once costs nothing: saving as well as sharing means reopening it.

## Goals

- A successful share, save or copy closes MarkIt.
- A fresh launch offers the last exported edit, with its marks still editable, beside the photos.

Non-goals: a history of edits, or a gallery of MarkIt's own.
Anti-goals: asking for access to all photos; losing an edit because an export failed or was
backed out of.

## Behaviour

**Closing**

- Share closes once a target is picked in the system share sheet. Backing out of it changes nothing.
- Save and Copy close once they succeed, with a brief "Saved to Photos" or "Copied" message that
  outlives the screen. Copy shows none where Android shows its own (13 and later).
- A failed export, save or copy stays on the share sheet with its error and Retry, as now.
- Back from the other app then goes to whatever was open before MarkIt.

**Fresh launch**

| Stored edit | Opens |
|---|---|
| None, or its photo cannot be read | The embedded photos of layout A, filling the screen; the system photo picker where they are not available or fail |
| Unfinished (never exported, or changed since) | The editor with that edit, as now |
| Exported | The start screen |

A photo handed over by "Edit with" or "Share to" skips the start screen, as now.

**Start screen**

- Layout A where the embedded photo picker is available (Android 14 with SDK extension 15): a
  "Last edit" card with its thumbnail, how and when it was exported and "Keep editing", above the
  embedded picker.
- Layout C elsewhere: a large preview, "Keep editing" and "Pick another photo", which opens the
  system picker. Backing out of that picker returns here.
- Back leaves MarkIt and keeps the last edit.
- The last edit is replaced only when another photo opens.

**Closing the editor by hand**

- An unfinished edit asks "Discard changes?" and is then forgotten, as now. That includes a
  reopened last edit that was changed: discarding it forgets the last edit altogether.
- A reopened last edit that was not changed stays the last edit. Today closing would forget it.

## Constraints

- Access given by "Share to" can end when MarkIt closes. The app therefore keeps its own copy of
  the open photo, in private storage that is never backed up. There is only ever one kept edit;
  its copy and thumbnail go when it is replaced or forgotten.
- The private copy is the original, including its location data. Exports are still stripped.
- If the copy cannot be made (such as a full disk), editing and exporting still work, and the edit
  is offered later only if its photo can still be read.

## Approaches

1. **Embedded picker under a last-edit card, prompt as fallback (chosen).** One tap to either
   choice and no photo permission. Costs two layouts, and the system draws the picker's look.
2. **Last edit as a tile in MarkIt's own grid.** Most unified, but needs access to all photos.
3. **Prompt everywhere.** One layout, but always an extra tap for a new photo.

Staying on a finished share sheet after exporting was also considered and turned down in favour of
closing.

## Left to the builder

When the photo copy is made, how the thumbnail is produced, file names, and how the start screen
fits into `ScreenState`. Reducer and view model behaviour is tested on the JVM; both layouts get
previews and UI tests. `ARCHITECTURE.md`, the READMEs and `KNOWN-ISSUES.md` are updated.
