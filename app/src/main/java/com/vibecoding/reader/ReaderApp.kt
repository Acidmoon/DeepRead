package com.vibecoding.reader

import android.app.Application
import com.vibecoding.reader.di.AppContainer
import com.vibecoding.reader.ui.reader.text.ReaderFontManager

class ReaderApp : Application() {
    lateinit var container: AppContainer
        private set

    override fun onCreate() {
        super.onCreate()
        container = AppContainer(this)
        ReaderFontManager.init(this)
    }
}
