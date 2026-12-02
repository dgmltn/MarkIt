# :domain

Pure Kotlin/JVM with no Android types. Holds the document model (marks, geometry, image transform), the editor state and its pure reducer (drawing, selection, text and stickers, crop, and the share sheet's status), and the ports (`ImageSource`, `ImageExporter`, `ImageSaver`, `ImageSharer`, `Clipboard`, `DocumentStore`, `RecentEmoji`, `SwatchColors`, `TextMeasurer`) that `:data` implements. Uses kotlinx.serialization for the saved-document JSON and kotlinx.coroutines for async work.

Tests are plain JUnit with `kotlin.test` under `src/test/kotlin`; run with `./gradlew :domain:test`.
