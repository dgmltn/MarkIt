package com.dgmltn.markit.app

import org.koin.core.module.Module
import org.koin.core.module.dsl.viewModelOf
import org.koin.dsl.module

val appModule: Module = module {
    single { DocumentWriter(get(), get()) }
    viewModelOf(::EditorViewModel)
}
