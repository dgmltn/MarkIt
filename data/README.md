# :data

Android library that implements the `:domain` interfaces against the platform. Depends on `:domain` only.

- `image/` decodes photos upright, downsampled for the screen, tells a photo that is gone or no longer allowed from a read failure that may pass, keeps a private copy of the photo being edited (`PhotoCopies`), and gives up photos the app no longer needs.
- `render/` holds `MarkRenderer`, which draws marks for both the canvas and the export, and `StickerBitmapFactory`, which caches stickers as layers and renders them in the background for the screen.
- `export/` re-encodes exports from decoded pixels into `ShareCache` (no source metadata survives), saves them to `Pictures/MarkIt`, shares them through a `FileProvider` and copies them to the clipboard.
- `persistence/` stores the document being edited as JSON in app storage (with an `exported` key when it was shared, saved or copied unchanged, and `exportedAs` and `exportedAt` for how and when; files without them load as not exported), and the sticker picker's recent emoji in a DataStore; both stay on the device.

Tests are instrumented (androidx.test and ExifInterface) under `src/androidTest/kotlin`; run with `./gradlew :data:connectedDebugAndroidTest` on a device.
