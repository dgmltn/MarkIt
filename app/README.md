# :app

The application: Compose UI, Koin wiring, the dark Material You theme and the icon set. Depends on `:domain` and `:data`.

- `theme/` holds `Tokens` (fixed design colours), `Accent` and `MarkItTheme`. The accent comes from the system dynamic colour on API 31 and later, and falls back to `Tokens.FallbackAccent`.
- `EditorViewModel` applies `EditorIntent`s to the editor state and runs the side effects: storing the document through `DocumentWriter` and the share sheet's export, share, save and copy through `ShareActions`.
- `editor/` is the editor screen (top bar, canvas, selection overlay, floating bar, panel), `tray/` the tool trays, `sticker/` the sticker picker, `share/` the share sheet, and `start/` the start screens: the last edit beside the photos, or the photos alone.
- `icons/MarkItIcons.kt` has the icons from the design files as 24dp stroke `ImageVector`s. Tint them with the `Icon` composable.

Unit tests (coroutines-test) live under `src/test/kotlin`; run with `./gradlew :app:testDebugUnitTest`. Instrumented tests, including the Compose UI tests, live under `src/androidTest/kotlin`; run with `./gradlew :app:connectedDebugAndroidTest` on a device.
