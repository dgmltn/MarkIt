package com.dgmltn.markit.data

import androidx.datastore.preferences.preferencesDataStoreFile
import com.dgmltn.markit.data.export.AndroidClipboard
import com.dgmltn.markit.data.export.AndroidImageExporter
import com.dgmltn.markit.data.export.AndroidImageSaver
import com.dgmltn.markit.data.export.AndroidImageSharer
import com.dgmltn.markit.data.export.ShareCache
import com.dgmltn.markit.data.image.AndroidImageSource
import com.dgmltn.markit.data.image.AndroidPhotoAccess
import com.dgmltn.markit.data.image.PhotoCopies
import com.dgmltn.markit.data.persistence.DataStoreRecentEmoji
import com.dgmltn.markit.data.persistence.DataStoreSwatchColors
import com.dgmltn.markit.data.persistence.FileDocumentStore
import com.dgmltn.markit.data.persistence.resettableDataStore
import com.dgmltn.markit.data.render.AndroidTextMeasurer
import com.dgmltn.markit.data.render.MarkRenderer
import com.dgmltn.markit.data.render.StickerBitmapFactory
import com.dgmltn.markit.domain.ports.Clipboard
import com.dgmltn.markit.domain.ports.DocumentStore
import com.dgmltn.markit.domain.ports.ImageExporter
import com.dgmltn.markit.domain.ports.ImageSaver
import com.dgmltn.markit.domain.ports.ImageSharer
import com.dgmltn.markit.domain.ports.ImageSource
import com.dgmltn.markit.domain.ports.PhotoAccess
import com.dgmltn.markit.domain.ports.RecentEmoji
import com.dgmltn.markit.domain.ports.SwatchColors
import com.dgmltn.markit.domain.ports.TextMeasurer
import java.io.File
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import org.koin.android.ext.koin.androidContext
import org.koin.core.module.Module
import org.koin.dsl.module

/** Also provides the one application-lifetime [CoroutineScope], on the IO dispatcher. */
val dataModule: Module = module {
    single<CoroutineScope> { CoroutineScope(SupervisorJob() + Dispatchers.IO) }
    single { StickerBitmapFactory() }
    single { MarkRenderer(get()) }
    single { PhotoCopies(androidContext()) }
    single { ShareCache(androidContext(), get()) }
    single<TextMeasurer> { AndroidTextMeasurer() }
    single<ImageSource> { AndroidImageSource(androidContext(), get()) }
    single<ImageExporter> { AndroidImageExporter(androidContext(), get(), get(), get()) }
    single<ImageSaver> { AndroidImageSaver(androidContext()) }
    single<ImageSharer> { AndroidImageSharer(androidContext(), get()) }
    single<PhotoAccess> { AndroidPhotoAccess(androidContext(), get()) }
    single<Clipboard> { AndroidClipboard(androidContext(), get()) }
    single<DocumentStore> { FileDocumentStore(File(androidContext().filesDir, "document.json")) }
    single<RecentEmoji> {
        DataStoreRecentEmoji(
            resettableDataStore(get()) {
                androidContext().preferencesDataStoreFile("recent_emoji")
            },
        )
    }
    single<SwatchColors> {
        DataStoreSwatchColors(
            resettableDataStore(get()) { androidContext().preferencesDataStoreFile("swatches") },
        )
    }
}
