# MarkIt v1: known issues and unverified areas

What the reviews of v1 found and left, as of the merge on 2026-11-27. Nothing here loses a photo
or an unexported edit; those findings were fixed before the merge.

## Never run on a device

No device older than Android 17 and no mid-range phone was available during the build.

- **Android 8–9 (API 26–28):** the `WRITE_EXTERNAL_STORAGE` request, grant and denial; the
  direct-file save and its MediaStore insert; the `BitmapFactory` decode path;
  `Typeface.DEFAULT_BOLD` standing in for weight 800.
- **Android 8.0–8.1 (API 26–27):** emoji typed into the sticker search. ICU 58 knows Unicode 9
  emoji only, so newer emoji the font can draw may not be recognised, and a skin-toned one may
  split in two. ZWJ sequences are re-joined in code, tested only against simulated old-ICU output.
  Also the Plain text shadow on a hardware canvas.
- **Android 9–11 (API 28–30):** `ImageDecoder` applying the camera's orientation.
- **Android 8–12 (API 26–32):** sticker outline thickness on the bitmap emoji font at large
  sizes; the fallback yellow accent (API 26–30); the launcher-icon tap while the older photo
  picker is open (API 26–29).
- **A 50 MP photo on a mid-range phone:** export time and memory. The out-of-memory retry
  (half, quarter, eighth scale) is tested only with simulated failures.
- **The minified release build** has been built but never installed; restoring a stored edit
  under R8 is unverified.
- **Large screens:** at targetSdk 37 Android ignores the portrait lock on tablets and unfolded
  foldables. The editor and the start screen have been shown in landscape on one tablet only.
- **Android 8–13, and 14 without SDK extension 15:** the start screen's prompt, shown there instead
  of the embedded photos, has run on an Android 15 emulator without the extension only.
- **By hand only:** two-finger pinch and twist of marks and of the picture under the crop frame
  (including a turned frame's corner pulled to an edge), the haptic tick on the no-outline stop,
  pasting a copied photo into another app, a TalkBack pass over the trays, sliders and sheets.
- **Text being typed when the app is killed in the background** survives only if the
  keyboard-hide callback arrives before the process dies.

## Known behaviour worth changing

- **Export after running out of memory:** the sticker cache is emptied before the smaller retry,
  so the next screen frame redraws every visible sticker on the main thread at once.
- **An out-of-memory error while a sticker is first drawn on screen** is not caught.
- **Copy, then the app dies within milliseconds:** the note of which file is on the clipboard has
  not reached disk, so the next start deletes it and the copied image will not paste.
- **A share target picked after the app was killed with the chooser open** is not counted, so MarkIt
  stays open behind the other app and the edit reopens on the next launch.
- **A save cancelled in the instant after its last MediaStore call** keeps the photo while the
  app reports the save as cancelled.
- **A photo handed to MarkIt during a restore and then replaced** keeps its persisted read
  access until the app is uninstalled.
- **A photo whose access was revoked but is still listed as granted** shows "This photo can't be
  opened" on every launch until another photo is picked.
- **A cold start with a handed-over photo** decodes the photo of an unfinished edit first, so a
  slow provider delays the new one.
- **A pick delivered after process death, once the restore has finished,** asks "Discard
  changes?" a second time.
- **A launcher-icon tap while "Pick another photo" is open** returns to the editor, not the picker.
- **"Discard changes? / Keep editing" also appears over "This photo can't be opened";** the
  wording fits less well there.
- **A crop side that fell behind the finger** catches up only while the finger keeps moving.
- **A pointer cancelled by the system** (for example a gesture stolen mid-stroke) commits the pen
  stroke as if the finger had lifted.
- **Dragging a mark** re-scans every mark on each move; no jank has been seen.
- **A failure thrown by the pre-Android-10 MediaStore insert** is not redacted before logging.

## Design choices left open

- A second finger landing while a pen stroke is being drawn discards the stroke.
- A pen drag shorter than touch slop becomes a tap, so a dot cannot be drawn.
- There is no launcher icon; Android shows its default.
- Related emoji are loose: shared broad keywords ("travel", "vehicle") pull in unrelated emoji.
  Weighting rare keywords would tighten it.
- The no-outline icon's lit and muted tints are hard to tell apart.
- The crop frame's side handles are just out of reach from the outermost pixels of the screen
  edge (frame inset about 23dp, grab radius 22dp).
- Text marks have a floating bar (Duplicate, Bring to front, Delete) that the spec does not show.

## Tests and tooling

- Running the instrumented tests on a phone uninstalls the debug app afterwards, which drops its
  stored edit, recent emoji and share cache. They touch nothing outside MarkIt's own data.
- `AndroidClipboard` has no test: a real copy would overwrite the clipboard of the phone under test.
- The text-style ripple test waits 300 ms of real time and can flake on a slow device.
- The stored document's `exported` key shares the JSON object with the document's own fields; a
  future document property of that name would collide.
- Versions are held to stable releases by convention only; nothing checks it. The one exception is
  `photopicker-compose` 1.0.0-alpha02, which has no stable release; its API may change.
- Seven colour dialog tests (`ColorPickerDialogTest`, `DrawTrayTest`, `StickerTrayTest`,
  `SwatchRowTest`) fail on a 2560 x 1600 tablet in landscape; they pass on phone-sized emulators.
- `aSettledMirroredStickerLooksAsItDidWhenTheMirrorWasBakedIn` fails on an Android 15 emulator,
  where a colour channel differs by up to 11; it passes on an Android 16 one.
- Gradle runs on JDK 17 because detekt 1.x cannot run on newer JDKs; compose-rules is held at
  0.4.28 for the same reason. The Compose BOM is 2026.09.00 with SDK 37.

## Not built

- Emoji Kitchen stickers. The planned route is to accept image content in the sticker search so
  Gboard offers its mashups, which needs an image sticker type; fetching them from Google's
  servers was ruled out because the app has no internet permission.
