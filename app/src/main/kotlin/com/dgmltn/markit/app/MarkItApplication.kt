package com.dgmltn.markit.app

import android.app.Application
import com.dgmltn.markit.data.dataModule
import com.dgmltn.markit.data.export.ShareCache
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.koin.android.ext.koin.androidContext
import org.koin.core.context.startKoin

class MarkItApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        val koin = startKoin {
            androidContext(this@MarkItApplication)
            modules(dataModule, appModule)
        }
            .koin
        val shareCache = koin.get<ShareCache>()
        koin.get<CoroutineScope>().launch { shareCache.clearLeftovers() }
    }
}
