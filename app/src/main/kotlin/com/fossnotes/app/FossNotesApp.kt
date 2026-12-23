package com.fossnotes.app

import android.app.Application
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.sync.SyncWorkScheduler
import com.fossnotes.engine.canvas.BundledFontRegistry
import com.fossnotes.engine.pdf.PdfDocumentEngine
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltAndroidApp
class FossNotesApp : Application() {

    @Inject
    lateinit var editorPreferences: EditorPreferences

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        if (BuildConfig.DEBUG) {
            Timber.plant(Timber.DebugTree())
        }
        BundledFontRegistry.init(this)
        PdfDocumentEngine.ensureInitialized(this)
        appScope.launch {
            runCatching {
                val settings = editorPreferences.settingsFlow.first()
                SyncWorkScheduler.syncSchedules(this@FossNotesApp, settings)
            }.onFailure { Timber.w(it, "Failed to initialize periodic backup/sync schedule") }
        }
    }
}
