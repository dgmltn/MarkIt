# Architecture

MarkIt is an Android-only photo markup app built with Jetpack Compose. The package root is `com.dgmltn.markit`.

## Modules

| Module | Kind | Depends on | Role |
| --- | --- | --- | --- |
| `:domain` | Kotlin/JVM | none | Document model, geometry, the editor reducer, ports |
| `:data` | Android library | `:domain` | Decoding, the mark renderer, export, save, share, clipboard, the stored document |
| `:app` | Android application | `:domain`, `:data` | Compose UI, the view model, theme, Koin wiring |

```mermaid
graph TD
    app[":app"] --> data[":data"]
    app --> domain[":domain"]
    data --> domain
```

`:domain` defines the ports (`ImageSource`, `ImageExporter`, `ImageSaver`, `ImageSharer`, `Clipboard`, `DocumentStore`, `PhotoAccess`, `RecentEmoji`, `SwatchColors`, `TextMeasurer`); `:data` implements them, and `:app` binds the two together with Koin.

The theme and design tokens live in `:app`; there is no separate design module for an app this small.

## Editor state

The editor is one immutable `EditorState` driven by `EditorIntent`s through the pure `reduce` function in `:domain`. Its reducers are split by concern (`DrawingReducer`, `SelectionReducer`, `TextStickerReducer`, `CropReducer`, `ShareReducer`). A touch in progress is a `Gesture` whose live document is shown but only enters the undo history when it ends; a slider being dragged over a selected mark is a `StyleGesture` that a tap, Deselect, undo or a new drag drops. Marks are stored in original image pixels; the viewport maps them to the screen. The editor opens on the Crop tool with a crop session on the document's transform. The Pen and the Arrow each have inks (`Ink`: solid, highlight and, for the Pen, blur) that remember their own colour and width. A highlight mark is one whose colour is see-through, so the stored document has no field for it. A stroke drawn with blur ink is a `StrokeMark` with `blur` set, which ignores its colour; picking a colour leaves it alone, so that never reveals what it hides.

`EditorViewModel` (in `:app`) holds the state and applies intents. It is the only place side effects run:

- Every committed document is handed to `DocumentWriter`, a Koin single that saves, clears and loads the stored edit one request at a time in a scope that outlives the screen, so an edit survives process death and a clear on close always lands. The stored edit (`StoredEdit`) also records whether the document was shared, saved or copied and not changed since. A finished save or copy sets it, and so does a target picked in the system share sheet (reported to the non-exported `ShareTargetChosenReceiver` through an immutable `PendingIntent` that carries nothing about the photo); a share sheet that is backed out of does not. The next committed edit clears it.
- Opening a photo cancels a restore or open still in progress, and forgets the stored edit it replaces, even when the new photo cannot be opened. `open()` itself replaces only an edit the person gave up (Discard in a prompt, recorded by `acceptIncoming()` or `discardForPick()`) or one with nothing unsaved; otherwise the photo waits to be asked about. A photo handed over at launch is held until the restore ends and is then taken as in `receive()`, and "Pick again" over a kept, unreadable edit asks "Discard changes?" before the picker opens. A discarded edit stays stored until the new photo opens, so backing out of the picker keeps it.
- A fresh launch (no saved instance state) does not restore an exported, unchanged edit: it forgets it and opens the picker. Any other stored edit is restored. After process death the stored edit is always restored, and an exported one starts clean, so Close does not ask to discard.
- A stored photo that is gone or no longer allowed (`ImageUnreadableException.permanent`) forgets the stored edit; a fresh launch then opens the picker and a restore after process death shows "This photo can't be opened". `:data` calls a failure permanent only once a check confirms it: a missing file must be absent, or its provider must answer a query with no row; a refused read must leave no kept access to the URI, which also covers a session-only "Share to" grant that has ended. Any other read failure, such as an offline provider or one that just crashed, keeps the edit and shows "This photo can't be opened" (`Unreadable.keepsEdit`), so the next launch tries again; a photo handed over meanwhile asks "Discard changes?" before replacing it.
- When an edit leaves the store (Close, another photo, a forgotten edit) or an incoming photo is dismissed or left waiting at Close, the app releases its kept read access to that photo through `PhotoAccess`, unless it is the photo still open.
- A photo waiting on "Discard changes?" is kept in the activity's saved state and asked about again after process death. A picker cancelled while the restore after process death is still running waits for the restore, so one Back leaves.
- `MainActivity` is `singleTask`, so there is one editor. A photo handed over while it runs arrives in `onNewIntent` and goes to `receive()`: it opens at once over a clean edit, and asks "Discard changes?" over unsaved edits. A launcher start only brings the editor forward.
- Share sheet actions go through `ShareActions`.

## One renderer

`MarkRenderer` in `:data` draws marks for both the canvas and the export, so the two look the same. A see-through arrow or filled stroke is drawn opaque into a layer that is then faded as a whole, so its parts do not darken where they overlap. A blur stroke is painted from a `BlurredPhoto`, a copy of the photo shrunk to 16 pixels on its longer side, softened and made opaque, which the caller supplies with the photo: the canvas makes it from the preview bitmap when the first blur stroke is drawn, and the export from the decoded source, so the blur is the same share of the photo at any resolution. Without one, such as when the canvas could not make it, a blur stroke is solid grey, never the photo. A stroke's inside is all its line encloses (`silhouette`), as a fill rule would leave holes where the line crosses or doubles back on itself. Inverted strokes are drawn before every other mark and cover the photo outside the outer edge of every one of their lines, which are not drawn. Stickers are die-cut layers (glyph, dilated outline, soft shadow) cached by `StickerBitmapFactory`. On screen a sticker whose exact layers are not cached yet is drawn from a cached stand-in while the exact layers render on a background thread, and the canvas redraws when they are ready. The export draws with `DrawMode.Exact`, which renders every sticker synchronously at full resolution.

## Export and share

Tapping Share opens the share sheet (`Sheet.Share`) and starts one export of the current document. `AndroidImageExporter` decodes the source afresh and encodes new pixels into `ShareCache`, so no EXIF, XMP or other source metadata reaches the file. `ShareActions` keeps that export for as long as the document stays the same: Share (system chooser through a `FileProvider` URI), Save to Photos (MediaStore `Pictures/MarkIt`) and Copy (clipboard URI) all use it, and a second Save of the same document reuses the first saved URI instead of writing again. Any change to the document drops the export and the saved URI. A successful share, save or copy marks the document clean, so Close no longer asks to discard. A share succeeds only when a target is picked in the system share sheet (`ShareTargetChosen`, which the view model takes in only for the unchanged document the sheet was opened for); backing out of the sheet leaves the document dirty. So the stored edit is marked exported exactly when the editor shows the document clean because of an export. An export that fails because the original photo is permanently unreadable says so and offers "Pick another photo", which asks "Discard changes?" first over unsaved edits; other export failures offer Retry. An export that runs out of memory lets go of the cached sticker bitmaps and is tried again with both the decoded photo and the output halved (down to an eighth), so a very large photo exports smaller rather than failing; the crop is mapped onto the rounded output size per axis so no edge is left uncovered, and the scale used is logged. Below API 29, Save asks for `WRITE_EXTERNAL_STORAGE` first and writes the file itself; on every API level a save returns a MediaStore `content://` URI and a save that fails or is cancelled part way leaves no file or pending row behind. `ShareCache` keeps at most two finished exports: an export is adopted only once it is fully written and still wanted, and that deletes the exports made before it except the one last copied to the clipboard (whose name it remembers outside the shared directory) and any still being written; a failed or cancelled export deletes its own file. App start (off the main thread, in the one application scope that Koin provides) clears every other file left by earlier runs. Failures the app logs carry class names and stack traces but not platform messages, which can hold a photo's URI or a file path.

## Build

- Versions of libraries and plugins live only in `gradle/libs.versions.toml`. SDK levels, the JDK version and the app's version name and code live in `gradle.properties` (`markit.*`).
- Release builds are signed only when the release workflow supplies a keystore through the environment; every other release build comes out unsigned. [RELEASES.md](RELEASES.md) describes the workflow.
- `scripts/latest-versions.sh` prints the newest stable release of every dependency from the live registries.
- Gradle runs on JDK 17 (pinned in `gradle/gradle-daemon-jvm.properties`) because detekt 1.23.8 does not run on JDK 25. Code compiles with the same JDK 17 toolchain.
- `:app`'s `check` runs `verifyReleaseManifestPermissions`, which fails unless the merged release manifest requests exactly `WRITE_EXTERNAL_STORAGE` (capped at API 28) and the app's own `DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION`.
- `compileSdk` is 37.0. The Compose BOM is held at 2026.09.00 because later releases require compileSdk 37.1, which is not yet installable.

## Quality checks

`./gradlew build ktfmtCheck detekt` must pass. ktfmt (`kotlinLangStyle`) is the only formatter. detekt runs with `config/detekt/detekt.yml` and the compose-rules ruleset in every module, since all modules share that one config. Claude Code hooks in `.claude/` format after edits and run detekt on stop.
