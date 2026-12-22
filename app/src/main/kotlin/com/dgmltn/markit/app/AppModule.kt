package com.dgmltn.markit.app

import kotlin.time.Clock
import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val appModule: Module = module {
    single { DocumentWriter(get(), get()) }
    single<Clock> { Clock.System }
    viewModelOf(::EditorViewModel)
}
