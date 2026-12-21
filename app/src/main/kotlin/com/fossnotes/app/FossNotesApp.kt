package com.fossnotes.app

import android.app.Application
import com.fossnotes.engine.canvas.BundledFontRegistry
import com.fossnotes.engine.pdf.PdfDocumentEngine
import dagger.hilt.android.HiltAndroidApp
import timber.log.Timber

@HiltAndroidApp
class FossNotesApp : Application() {
    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        BundledFontRegistry.init(this)
        PdfDocumentEngine.ensureInitialized(this)
    }
}
