# Close After Export Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** A successful share, save or copy closes MarkIt, and a fresh launch offers the last exported edit beside the photos.

**Architecture:** `EditorViewModel` reports a finished export through a `StateFlow` that `MainActivity` answers with `finish()`. A fresh launch over an exported edit yields a new `ScreenState.LastEdit`, which already holds the decoded photo, so its preview is drawn live by `MarkRenderer` and no thumbnail is stored. `PhotoAccess` gains `keep`, which copies the open photo into private storage; decoding prefers that copy, and the existing `release` calls delete it.

**Tech Stack:** Kotlin, Jetpack Compose, Koin, kotlinx-serialization, `androidx.photopicker:photopicker-compose:1.0.0-alpha02` (new).

**Spec:** `resources/docs/superpowers/specs/2026-12-21-close-after-export-design.md`

## Global Constraints

- `minSdk` 26, `compileSdk` 37. The embedded picker needs API 34 with SDK extension 15 of `UPSIDE_DOWN_CAKE`; everything else shows layout C.
- No new permission. `verifyReleaseManifestPermissions` must pass with its allow-list unchanged.
- One kept edit, one kept photo copy. The copy lives in `filesDir`, never the cache or shared storage.
- Exports stay stripped of metadata. Logs carry class names only, never URIs or paths.
- Documents stored by earlier builds still load: every new JSON key is optional.
- ktfmt and detekt run from hooks; do not hand-format. `./gradlew build ktfmtCheck detekt` passes at the end of every task.
- Use the `kotlin-preferences`, `jetpack-compose-preferences`, `comment-preferences` and `git-preferences` skills. Commits: `[area] Past-tense sentence`, no AI attribution. Work on `feat/close-after-export`; never push.
- Device tests run on a phone on adb. They uninstall the debug app afterwards.

## Review Focus

1. **MarkIt's process is killed after closing, and the receiving app reads the photo later:** the shared file is still there, not cleared at start-up. Task 2.
2. **The share sheet is dismissed while a save still runs:** the save counts as an export, but the editor does not close under the person. Task 5.
3. **MarkIt itself is a share target:** it is left out of the chooser, so a share cannot close the editor it just opened. Task 5.
4. **An exported edit stored by 0.3.0, with no export time and no photo copy:** it is offered as "Last edit" if its photo can be read. Tasks 4 and 6.
5. **The embedded picker fails after the start screen is shown:** the screen changes to layout C instead of leaving an empty area. Task 7.

---

### Task 1: Prove the embedded picker

A gate: if this cannot be made to work on the phones attached, stop and report. The rest then ships with layout C only, and this task is reverted.

**Files:**
- Modify: `gradle/libs.versions.toml`, `app/build.gradle.kts`
- Create: `app/src/main/kotlin/com/dgmltn/markit/app/start/EmbeddedPhotos.kt`
- Test: `app/src/androidTest/kotlin/com/dgmltn/markit/app/start/EmbeddedPhotosTest.kt`

**Interfaces:**
- Produces: `internal fun embeddedPickerAvailable(): Boolean`, annotated `@ChecksSdkIntAtLeast(api = 34)`-style so callers pass lint: SDK 34 or later and `SdkExtensions.getExtensionVersion(Build.VERSION_CODES.UPSIDE_DOWN_CAKE) >= 15`.
- Produces: `@Composable internal fun EmbeddedPhotos(onPick: (Uri) -> Unit, onFail: () -> Unit, modifier: Modifier = Modifier)`

- [ ] **Step 1:** Add `photopicker = "1.0.0-alpha02"` and library `androidx-photopicker-compose` to the catalog, and `implementation` it in `:app`.
- [ ] **Step 2: Write the failing tests**, skipped with `assumeTrue(embeddedPickerAvailable())`
  - `theEmbeddedPickerOpensASession`: compose `EmbeddedPhotos` full size and wait 10 s at most for a window node from a package other than MarkIt's; assert `onFail` was not called.
  - `itAsksForNoPermission`: assert the package's `requestedPermissions` contains no `READ_MEDIA_IMAGES` or `READ_EXTERNAL_STORAGE`.
- [ ] **Step 3: Implement.** Feature info: `setMaxSelectionLimit(1)`, `setMimeTypes(listOf("image/*"))`, `setThemeNightMode(Configuration.UI_MODE_NIGHT_YES)`, `setAccentColor(LocalAccent.current.accent.toArgb().toLong())`. Set `state.isExpanded = true` so it scrolls and shows its tabs. The first granted URI goes to `onPick`; a session error goes to `onFail`. The surface draws above the window, so nothing may overlap it.
- [ ] **Step 4:** Run `./gradlew :app:connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.class=com.dgmltn.markit.app.start.EmbeddedPhotosTest`. Expected: PASS on an available phone. Run `./gradlew :app:verifyReleaseManifestPermissions :app:assembleRelease`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 5: Commit** `[start] Added the photo picker that sits inside a screen`

### Task 2: Keep the shared file until the next export

**Files:**
- Modify: `data/src/main/kotlin/com/dgmltn/markit/data/export/ShareCache.kt`, `AndroidImageSharer.kt`, `DataModule.kt`
- Test: `data/src/androidTest/kotlin/com/dgmltn/markit/data/export/ShareCacheTest.kt`, `ShareTest.kt`

**Interfaces:**
- Produces: `ShareCache.putOnShare(file: File)`, the counterpart of `putOnClipboard`, remembered in `cacheDir/share-sent`. `AndroidImageSharer(context: Context, cache: ShareCache)` calls it in `share`.

- [ ] **Step 1: Write the failing tests**
  - `theNextRunKeepsTheFileLastShared`: export, `putOnShare`, `newCache().clearLeftovers()`; the file still exists and an unshared one is gone.
  - `anAdoptedExportKeepsTheOneLastShared`
  - `theFileSharedBeforeTheLastIsDeleted`: share A, adopt and share B, adopt C; A is gone, B and C exist.
  - `theSharedAndCopiedFilesAreKeptTogether`
  - Change `atMostTwoFinishedExportsAreEverKept` to `atMostThreeFinishedExportsAreEverKept`: the current one, the last copied and the last shared.
- [ ] **Step 2:** Run `ShareCacheTest` on a phone. Expected: compile failure on `putOnShare`.
- [ ] **Step 3: Implement.** Move the clipboard name's lazy read and guarded write into one private class used for both names. `clear()` drops both. Write the shared name synchronously before the chooser opens: MarkIt can be gone moments later.
- [ ] **Step 4:** Run `:data:connectedDebugAndroidTest`. Expected: PASS.
- [ ] **Step 5: Commit** `[share] Fixed a shared photo disappearing if MarkIt was closed before the other app read it`

### Task 3: Keep a private copy of the open photo

**Files:**
- Modify: `domain/.../ports/PhotoAccess.kt`, `data/.../image/AndroidPhotoAccess.kt`, `AndroidImageSource.kt`, `data/.../export/AndroidImageExporter.kt`, `data/.../DataModule.kt`, `app/.../EditorViewModel.kt`
- Create: `data/src/main/kotlin/com/dgmltn/markit/data/image/PhotoCopies.kt`
- Test: `data/src/androidTest/.../PhotoCopiesTest.kt`, `app/src/test/.../EditorViewModelTest.kt`, `EditorViewModelTestBase.kt`

**Interfaces:**
- Produces: `suspend fun PhotoAccess.keep(ref: ImageRef)`. Never throws except on cancellation; a failed copy is logged.
- Produces: `class PhotoCopies(context: Context)` with `suspend fun make(ref: ImageRef)`, `fun delete(ref: ImageRef)` and `fun uriFor(ref: ImageRef): Uri`, which is the copy's `file://` URI when there is one and otherwise the original's. Files are `filesDir/photos/<sha-256 of the uri>`.
- `AndroidPhotoAccess`, `AndroidImageSource` and `AndroidImageExporter` take a `PhotoCopies`; the latter two decode `uriFor(ref)`. `EditorDocument.source` stays the original URI, so identity checks are unchanged.

- [ ] **Step 1: Write the failing tests**
  - `aCopiedPhotoOpensOnceItsOriginalIsGone` (using `TestPhotoProvider`): make, remove the original, `AndroidImageSource.load(ref)` succeeds at the same `fullSize`.
  - `anExportOfACopiedPhotoWorksOnceItsOriginalIsGone`
  - `copyingAgainTakesTheChangedOriginal`
  - `aCopyThatFailsLeavesNoFileAndTheOriginalStillOpens`
  - `aCancelledCopyLeavesNoFile`
  - `releasingAPhotoDeletesItsCopy`
  - JVM: `openingAPhotoKeepsItBeforeLoadingIt`, with a `kept` list on `FakePhotoAccess`; and `anOpenReplacedDuringItsCopyReleasesThatPhoto`.
- [ ] **Step 2:** Run them. Expected: compile failure on `keep` and `PhotoCopies`.
- [ ] **Step 3: Implement.** Copy to a `.pending` sibling and rename. Under one lock shared with `delete`, check for cancellation just before the rename. A failure deletes any older copy too, so a stale photo is never shown. In `EditorViewModel.open`, call `access.keep(ref)` before `source.load(ref)`, and move `loadJob?.cancel()` ahead of releasing the photo it was loading.
- [ ] **Step 4:** Run `./gradlew test :data:connectedDebugAndroidTest`. Expected: PASS.
- [ ] **Step 5: Commit** `[editor] Fixed an edit being lost when the app that shared the photo took it back`

### Task 4: Remember how and when an edit was exported

**Files:**
- Modify: `domain/.../ports/DocumentStore.kt`, `data/.../persistence/FileDocumentStore.kt`, `app/.../DocumentWriter.kt`, `EditorViewModel.kt`, `StoredEditRestorer.kt`, `AppModule.kt`
- Test: `data/src/test/.../FileDocumentStoreTest.kt`, `app/src/test/.../EditorViewModelRestoreTest.kt`, `DocumentWriterTest.kt`

**Interfaces:**
- Produces, in `DocumentStore.kt`:

```kotlin
enum class ExportKind { Shared, Saved, Copied }

data class ExportStamp(val kind: ExportKind, val at: Instant)

data class StoredEdit(
    val document: EditorDocument,
    val exported: Boolean = false,
    val stamp: ExportStamp? = null,
)
```

- `DocumentWriter.save(doc: EditorDocument, exported: Boolean = false, stamp: ExportStamp? = null)`
- `EditorViewModel` takes `clock: Clock` (`kotlin.time`), bound to `Clock.System` in Koin. The test base passes one fixed at `Instant.parse("2026-12-21T12:00:00Z")`.

- [ ] **Step 1: Write the failing tests**
  - `anExportStampSurvivesAReload`
  - `anExportedEditFromAnEarlierBuildLoadsWithNoStamp`: JSON with `"exported": true` only gives `exported == true`, `stamp == null`.
  - `anUnknownExportKindLoadsWithNoStamp`: the edit is kept, not deleted.
  - `sharingSavingAndCopyingEachStoreTheirKindAndTime`
  - `anEditUndoneBackToItsSaveKeepsItsStamp`
- [ ] **Step 2:** Run `./gradlew :data:testDebugUnitTest :app:testDebugUnitTest`. Expected: compile failure.
- [ ] **Step 3: Implement.** JSON keys beside the document's: `exportedAs` (`shared`, `saved`, `copied`) and `exportedAt` (epoch milliseconds). A stamp missing either is null. The view model's `exported` field holds the document with its stamp.
- [ ] **Step 4:** Run the same command. Expected: PASS.
- [ ] **Step 5: Commit** `[editor] Added how and when an edit was exported to the stored edit`

### Task 5: Close after a successful export

**Files:**
- Modify: `app/.../EditorViewModel.kt`, `ShareActions.kt`, `MainActivity.kt`, `share/ShareSheet.kt`, `res/values/strings.xml`; `domain/.../editor/EditorIntent.kt`, `ShareReducer.kt`; `data/.../export/AndroidImageSharer.kt`
- Test: `app/src/test/.../EditorViewModelShareTest.kt`, `domain/src/test/.../ShareReducerTest.kt`, `data/src/androidTest/.../ShareTest.kt`, `app/src/androidTest/.../ShareSheetContentTest.kt`

**Interfaces:**
- Consumes: `ExportKind` (Task 4).
- Produces: `EditorViewModel.finished: StateFlow<ExportKind?>`, null until an export ends the visit.
- Removes: `SaveFeedbackEnded`, `CopyFeedbackEnded`, `FeedbackDuration` and `endLater`; the sheet's "Saved" and "Copied" button states, whose time on screen is now nil.

- [ ] **Step 1: Write the failing tests**
  - `aPickedShareTargetFinishes` (`Shared`), `aSaveFinishes` (`Saved`), `aCopyFinishes` (`Copied`)
  - `backingOutOfTheSystemShareSheetDoesNotFinish`, `aFailedSaveDoesNotFinish`, `aFailedCopyDoesNotFinish`
  - `aSaveThatEndsAfterTheSheetWasDismissedStoresTheExportButDoesNotFinish`: assert `store.stored()?.exported == true` and `finished.value == null`.
  - `finishingLeavesTheExportedEditStored`
  - `ShareTest.theChooserLeavesMarkItOut`: `EXTRA_EXCLUDE_COMPONENTS` holds only `MainActivity`'s component.
- [ ] **Step 2:** Run `./gradlew test`. Expected: compile failure on `finished`.
- [ ] **Step 3: Implement in the view model.** Set `finished` after the exported edit is handed to `DocumentWriter`, and only while `editor.sheet == Sheet.Share`.
- [ ] **Step 4: Implement in the activity.** Collect `finished` in `lifecycleScope` without `repeatOnLifecycle`, since the activity is stopped behind the other app when a target is picked. Show the toast from the application context, then `finish()`; never call `viewModel.close()`. Toasts: `Saved` shows "Saved to Photos"; `Copied` shows "Copied" below API 33 only; `Shared` shows none. The sharer finds `MainActivity`'s component through the package's launch intent, as `:data` cannot name it.
- [ ] **Step 5:** Run `./gradlew test` and `ShareTest` and `ShareSheetContentTest` on a phone. Expected: PASS.
- [ ] **Step 6: Commit** `[share] Changed sharing, saving and copying to close MarkIt`

### Task 6: Offer the last edit on a fresh launch

**Files:**
- Modify: `app/.../EditorViewModel.kt`, `StoredEditRestorer.kt`, `MainActivity.kt`
- Test: `app/src/test/.../EditorViewModelRestoreTest.kt`, `EditorViewModelIncomingTest.kt`, `EditorViewModelLeftoverTest.kt`

**Interfaces:**
- Consumes: `ExportStamp` (Task 4).
- Produces: `ScreenState.LastEdit(val edit: ScreenState.Editing, val stamp: ExportStamp?)` and `EditorViewModel.keepEditing()`, which moves `LastEdit` to its `edit`.

- [ ] **Step 1: Write the failing tests.** The three `aFreshLaunchAfter…PicksAPhotoAndForgetsTheEdit` tests become `aFreshLaunchAfter…OffersTheLastEdit`, asserting `LastEdit` with the edit's document, its stamp, and the edit still stored.
  - `keepEditingOpensTheLastEditClean`
  - `anExportedEditFromAnEarlierBuildIsOfferedWithNoStamp`
  - `aFreshLaunchWhoseLastEditIsGonePicksAPhotoAndForgetsIt`
  - `aLastEditUnreadableForNowPicksAPhotoAndStaysStored`
  - `aPhotoPickedOverTheLastEditOpensWithoutAskingAndReplacesIt`
  - `aPhotoHandedOverAtLaunchSkipsTheLastEdit`, `aPhotoHandedOverOverTheLastEditOpensAtOnce`
  - `aPickBackedOutOfLeavesTheLastEditOffered`
  - `closingAReopenedLastEditUnchangedKeepsItStored`: nothing is released.
  - `discardingAChangedLastEditForgetsIt`
- [ ] **Step 2:** Run `./gradlew :app:testDebugUnitTest`. Expected: compile failure on `LastEdit`.
- [ ] **Step 3: Implement.** `LastEdit` counts as holding no unsaved edit, and its `photo` is the edit's source. `close()` clears and releases only when the committed document is not the exported one; a waiting incoming photo is still released.
- [ ] **Step 4: Restore the start screen after process death.** `MainActivity` saves `lastEditOffered` in its instance state while the state is `LastEdit`, and passes `freshLaunch = true` to `start` when it is set. Until Task 7, render `LastEdit` as the plain background.
- [ ] **Step 5:** Run `./gradlew test`. Expected: PASS.
- [ ] **Step 6: Commit** `[start] Added the last edit to what a fresh launch can open`

### Task 7: The start screen

**Files:**
- Create in `app/src/main/kotlin/com/dgmltn/markit/app/start/`: `StartScreen.kt` (chooses the layout), `LastEditCard.kt` (A's card), `LastEditPrompt.kt` (C), `LastEditPreview.kt`, `ExportLabel.kt`
- Modify: `MainActivity.kt`, `icons/MarkItIcons.kt` (pencil and picture icons if missing), `res/values/strings.xml`
- Test: `app/src/androidTest/.../start/StartScreenTest.kt`

**Interfaces:**
- Consumes: `EmbeddedPhotos`, `embeddedPickerAvailable()` (Task 1); `ScreenState.LastEdit`, `keepEditing()` (Task 6).
- Produces:

```kotlin
@Composable
fun StartScreen(
    state: ScreenState.LastEdit,
    onKeepEditing: () -> Unit,
    onPickPhoto: (Uri) -> Unit,
    onOpenPicker: () -> Unit,
    modifier: Modifier = Modifier,
    photos: (@Composable (onFail: () -> Unit, modifier: Modifier) -> Unit)? = …,
)
```

`photos` defaults to `EmbeddedPhotos` when available and null otherwise; null, or a call to its `onFail`, shows layout C. The failure is remembered with `rememberSaveable`.

- [ ] **Step 1: Write the failing tests**
  - `withPhotosTheLastEditIsACardAboveThem`, `withoutPhotosTheLastEditIsAPrompt`
  - `photosThatFailGiveWayToThePrompt`
  - `keepEditingReportsOnce` in both layouts; `pickAnotherPhotoOpensThePicker` in C
  - `aLastEditWithNoStampShowsNoExportLine`
- [ ] **Step 2:** Run `StartScreenTest` on a phone. Expected: compile failure.
- [ ] **Step 3: Implement** to the mockup's A and C, with `Tokens` and `MarkItTypography`. System bar insets are padded. Copy:
  - A: heading "Last edit"; "Shared · Today" (or "Saved", "Copied"; the day from `DateUtils.getRelativeTimeSpanString` at `DAY_IN_MILLIS`); "Your marks are still editable."; button "Keep editing". Thumbnail 108 × 150 dp, radius 14.
  - C: heading "Pick up where you left off?"; the preview fitted whole, radius 24; the same export line; "Keep editing" (56 dp, accent) and "Pick another photo" (52 dp, neutral; the existing string).
  - `LastEditPreview` draws the decoded preview and marks through a `Viewport`, reusing `drawPhotoAndMarks` made internal, with `BlurredPhoto` when a stroke blurs. It crops to fill in A and fits in C. Content description: "Your last edit".
- [ ] **Step 4: Wire `MainActivity`.** `onPickPhoto = ::openPhoto`, `onOpenPicker = ::pickPhoto`, `onKeepEditing = viewModel::keepEditing`. Back needs no handler: it leaves with the edit still stored.
- [ ] **Step 5:** Add previews: A with a fake `photos` slot, C, and C with no stamp. Run `:app:connectedDebugAndroidTest`. Expected: PASS.
- [ ] **Step 6: Commit** `[start] Added a start screen that offers the last edit beside the photos`

### Task 8: Documents and a check by hand

**Files:** `ARCHITECTURE.md`, `README.md`, `app/README.md`, `data/README.md`, `resources/docs/KNOWN-ISSUES.md`

- [ ] **Step 1:** Update every statement the change makes untrue, including ARCHITECTURE's fresh-launch, Close, `ShareCache` and stored-edit paragraphs, and README's privacy list (the private copy keeps the original's metadata and is never backed up). Add to KNOWN-ISSUES: the alpha dependency; layout C never run on an older phone, if so; a target picked after MarkIt was killed with the chooser open still does not count.
- [ ] **Step 2:** Run `./gradlew build ktfmtCheck detekt`. Expected: BUILD SUCCESSFUL.
- [ ] **Step 3: Check on a phone,** noting each result:
  - Share to a messaging app, then Back: MarkIt does not reappear.
  - Share, `adb shell am kill com.dgmltn.markit`, then send: the photo arrives.
  - Back out of the share sheet: still in the editor.
  - Save, and Copy: each closes; the copied photo pastes.
  - Reopen: the last edit is offered, and "Keep editing" can still move a mark.
  - Pick from the embedded photos: it opens; relaunching after an unfinished edit returns to that edit.
  - Share a photo into MarkIt from another app, export it, force-stop that app, reopen: "Keep editing" works.
- [ ] **Step 4: Commit** `[docs] Described closing after an export and the start screen`
