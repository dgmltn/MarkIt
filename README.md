# MarkIt

A small Android photo markup editor. Open a photo, crop it, draw on it, point at things, add a
label or an emoji sticker, then share, save or copy the result. The copy that leaves the app is
re-encoded from pixels, so it carries no location, camera or other metadata from the original.

<p>
  <img src="resources/screenshots/editor.png" width="240" alt="The editor with a pen stroke, an arrow, a text label and a selected emoji sticker">
  <img src="resources/screenshots/crop.png" width="240" alt="The crop tool with its frame, aspect chips and Rotate, Flip and Reset">
  <img src="resources/screenshots/share.png" width="240" alt="The share sheet with Share, Save to Photos and Copy">
</p>

## What it does

- **Crop** with a draggable frame, aspect presets, 90° rotate and flip. Two fingers on the
  picture zoom and turn it to any angle under the frame.
- **Pen and arrow** in any colour, with adjustable thickness, solid or as a see-through highlighter. Arrows can be curved. Hold any colour to
  replace it with your own.
- **Blur** with the pen, to hide a licence plate or other detail. The blur is heavy on
  purpose and comes out the same in the saved copy.
- **Fill or invert** a loop: tint, blur or blank out what is inside it, or all but what is inside it.
- **Text** in three styles: plain, boxed or outlined.
- **Emoji stickers** with a die-cut outline and shadow. Search by name or keyword, or type any
  emoji from your keyboard to use it; recently used ones are kept at the top.
- **Everything stays editable.** Tap a mark to move, resize, rotate, recolour, duplicate or
  delete it. Every action can be undone and redone.
- **Share, Save to Photos, or Copy** a finished image at the photo's full resolution.
- **Opens from other apps:** MarkIt appears under "Edit with" and "Share to" for images.
- **Closes when you are done.** Sharing, saving or copying leaves MarkIt, so Back does not lead
  through it again.
- **Picks up where you left off.** An unfinished edit is restored if Android closes the app, and
  the last one you exported is offered, marks still editable, the next time you open it.

## Privacy

- The app requests no internet permission and no location permission. A build check fails if
  the merged manifest ever gains an unexpected permission.
- The original photo is never modified.
- MarkIt keeps a private copy of the photo you are editing or edited last, so the edit still opens
  if the original is gone. The copy includes the original's location and camera details, never
  leaves the app, is never backed up, and is deleted when another photo replaces it.
- An export is always decoded and re-encoded into a new file, so EXIF, GPS, XMP and embedded
  thumbnails from the source do not reach it.
- Nothing is written to shared storage unless you tap Save to Photos, which writes to
  `Pictures/MarkIt`.

## Install

Download the APK from the [latest release](https://github.com/dgmltn/MarkIt/releases/latest) and
open it on a phone running Android 8.0 or newer. Android will ask you to allow installs from your
browser or file manager the first time.

## Building

Requirements:

- JDK 17 (the Gradle daemon is pinned to it)
- Android SDK Platform 37
- A device or emulator running Android 8.0 (API 26) or later

```sh
git clone https://github.com/dgmltn/MarkIt.git
cd MarkIt
./gradlew :app:installDebug
```

Or open the folder in Android Studio and run the `app` configuration.

## Development

```sh
./gradlew build ktfmtCheck detekt                                         # build, format check, lint
./gradlew :domain:test :app:testDebugUnitTest :data:testDebugUnitTest    # JVM tests
./gradlew :data:connectedDebugAndroidTest :app:connectedDebugAndroidTest # device tests
```

The device tests uninstall the debug app when they finish, which clears its stored edit and
recent stickers on that device.

The code is three Gradle modules:

| Module | What it holds |
| --- | --- |
| `:domain` | Pure Kotlin: the document model, geometry, and the editor's reducer |
| `:data` | Android implementations: decoding, the mark renderer, export, save, share |
| `:app` | The Jetpack Compose UI, the view model and dependency wiring |

The editor is one immutable state driven by intents through a pure reducer, and one renderer
draws marks for both the screen and the export, so the two always match.
[ARCHITECTURE.md](ARCHITECTURE.md) explains how the pieces fit; each module has its own README.

Other documents:

- [resources/docs/SPEC.md](resources/docs/SPEC.md): the original product spec
- [resources/docs/superpowers/specs/2026-11-26-markit-v1-design.md](resources/docs/superpowers/specs/2026-11-26-markit-v1-design.md):
  decisions that override parts of the spec
- [resources/docs/KNOWN-ISSUES.md](resources/docs/KNOWN-ISSUES.md): known issues and what has
  never been run on a device
- [RELEASES.md](RELEASES.md): how a release is made

## Status

Version 0.4.0. MarkIt has been run on Pixel phones with Android 17, one tablet, and Android 15 and
16 emulators. Android 14 and older and very large photos on mid-range phones are untested; see
[KNOWN-ISSUES.md](resources/docs/KNOWN-ISSUES.md).

## License

MarkIt is open source under the [Apache License 2.0](LICENSE). The bundled emoji names and
keywords come from Unicode's data files, under the
[Unicode License v3](https://www.unicode.org/license.txt).
