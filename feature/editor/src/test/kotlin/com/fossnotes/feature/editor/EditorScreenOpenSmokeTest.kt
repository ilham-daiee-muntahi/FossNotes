package com.fossnotes.feature.editor

import android.content.Context
import android.content.res.Configuration
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.fragment.app.FragmentActivity
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.fossnotes.core.database.ContentDatabase
import com.fossnotes.core.database.EditorPreferences
import com.fossnotes.core.database.LibraryDatabase
import com.fossnotes.core.database.NoteRepository
import com.fossnotes.core.designsystem.FossNotesTheme
import com.fossnotes.core.designsystem.LucideIcons
import com.fossnotes.core.model.PaperSpec
import com.fossnotes.core.sync.CloudSyncManager
import com.fossnotes.core.sync.GoogleDriveOAuthManager
import com.fossnotes.core.sync.LocalBackupManager
import com.fossnotes.core.sync.NoteArchiveBuilder
import com.fossnotes.engine.canvas.FossNotesCanvasView
import com.fossnotes.engine.pdf.PdfDocumentEngine
import com.google.common.truth.Truth.assertThat
import com.tom_roush.pdfbox.pdmodel.PDDocument
import com.tom_roush.pdfbox.pdmodel.PDPage
import com.tom_roush.pdfbox.pdmodel.PDPageContentStream
import com.tom_roush.pdfbox.pdmodel.font.PDType1Font
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class EditorScreenOpenSmokeTest {

    private lateinit var context: Context
    private lateinit var libraryDb: LibraryDatabase
    private lateinit var contentDb: ContentDatabase
    private lateinit var repository: NoteRepository
    private lateinit var preferences: EditorPreferences
    private lateinit var viewModel: EditorViewModel

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        libraryDb = Room.inMemoryDatabaseBuilder(context, LibraryDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        contentDb = Room.inMemoryDatabaseBuilder(context, ContentDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        repository = NoteRepository(libraryDb, contentDb, context)
        preferences = EditorPreferences(context)
        val oauth = GoogleDriveOAuthManager(preferences)
        val builder = NoteArchiveBuilder(context, repository)
        val backupMgr = LocalBackupManager(context, repository, preferences, builder)
        val sync = CloudSyncManager(context, repository, preferences, builder, backupMgr, oauth)
        viewModel = EditorViewModel(context, repository, preferences, sync)
    }

    @After
    fun tearDown() {
        libraryDb.close()
        contentDb.close()
    }

    private fun pumpFrames(activity: FragmentActivity, w: Int = 1080, h: Int = 1920, count: Int = 15) {
        val root = activity.window.decorView
        repeat(count) {
            Thread.sleep(25)
            Shadows.shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(32))
            root.measure(
                View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY),
            )
            root.layout(0, 0, w, h)
        }
    }

    private fun findCanvasView(v: View): FossNotesCanvasView? {
        if (v is FossNotesCanvasView) return v
        if (v is ViewGroup) {
            for (i in 0 until v.childCount) {
                findCanvasView(v.getChildAt(i))?.let { return it }
            }
        }
        return null
    }

    @Test
    fun allNewLucideIcons_parseWithoutCrash() {
        assertThat(LucideIcons.ArrowUpDown.name).isNotEmpty()
        assertThat(LucideIcons.ArrowLeftRight.name).isNotEmpty()
        assertThat(LucideIcons.Languages.name).isNotEmpty()
        assertThat(LucideIcons.BookOpen.name).isNotEmpty()
        assertThat(LucideIcons.CornerUpLeft.name).isNotEmpty()
    }

    @Test
    fun openingRegularNoteInEditorScreen_portraitAndLandscapeAndNavHost_works() {
        val uncaught = java.util.concurrent.CopyOnWriteArrayList<Throwable>()
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught.add(e) }
        try {
            val note = runBlocking {
                repository.createNote("Smoke Test Note", paperSpec = PaperSpec.A4)
            }
            val controller = Robolectric.buildActivity(FragmentActivity::class.java).setup()
            val activity = controller.get()
            activity.enableEdgeToEdge(
                statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
                navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            )
            activity.setContent {
                FossNotesTheme(darkTheme = true, languageTag = "en") {
                    val navController = rememberNavController()
                    androidx.compose.runtime.LaunchedEffect(Unit) {
                        navController.navigate("editor/${note.id}")
                    }
                    NavHost(navController = navController, startDestination = "library") {
                        composable("library") {}
                        composable(
                            route = "editor/{noteId}",
                            arguments = listOf(navArgument("noteId") { type = NavType.StringType }),
                        ) { entry ->
                            EditorScreen(
                                noteId = entry.arguments?.getString("noteId").orEmpty(),
                                onBack = {},
                                onOpenSettings = {},
                                viewModel = viewModel,
                            )
                        }
                    }
                }
            }
            pumpFrames(activity, 1080, 1920, 30)
            if (uncaught.isNotEmpty()) throw AssertionError("Uncaught exception: ${uncaught.first()}", uncaught.first())
            assertThat(viewModel.uiState.value.isLoading).isFalse()
            assertThat(viewModel.uiState.value.noteMeta?.id).isEqualTo(note.id)
            val canvasView = findCanvasView(activity.window.decorView)
            assertThat(canvasView).isNotNull()

            // Draw FossNotesCanvasView directly onto a real Canvas
            val bmp = Bitmap.createBitmap(1080, 1920, Bitmap.Config.ARGB_8888)
            canvasView!!.draw(Canvas(bmp))
            bmp.recycle()

            // Dispatch single-tap + double-tap touch events onto canvasView
            val now = 1000L
            canvasView.dispatchTouchEvent(MotionEvent.obtain(now, now, MotionEvent.ACTION_DOWN, 540f, 960f, 0))
            canvasView.dispatchTouchEvent(MotionEvent.obtain(now, now + 40, MotionEvent.ACTION_UP, 540f, 960f, 0))
            canvasView.dispatchTouchEvent(MotionEvent.obtain(now + 100, now + 100, MotionEvent.ACTION_DOWN, 540f, 960f, 0))
            canvasView.dispatchTouchEvent(MotionEvent.obtain(now + 100, now + 140, MotionEvent.ACTION_UP, 540f, 960f, 0))

            // Expand vertical Pen Box + horizontal Pen Box + Focus + Split Screen
            runBlocking { preferences.setPenDockExpanded(true) }
            pumpFrames(activity, 1080, 1920, 10)
            runBlocking { preferences.setPenDockFreePosition(0.5f, 0.5f, true) }
            pumpFrames(activity, 2560, 1600, 10)
            viewModel.toggleFocusMode()
            pumpFrames(activity, 2560, 1600, 10)
            viewModel.toggleFocusMode()
            pumpFrames(activity, 2560, 1600, 10)
            viewModel.toggleSplitScreen()
            pumpFrames(activity, 2560, 1600, 15)
            if (uncaught.isNotEmpty()) throw AssertionError("Uncaught exception: ${uncaught.first()}", uncaught.first())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(prevHandler)
        }
    }

    @Test
    fun openingPdfNoteInEditorScreen_extractsGeometryAndRendersWithoutCrash() {
        val uncaught = java.util.concurrent.CopyOnWriteArrayList<Throwable>()
        val prevHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { _, e -> uncaught.add(e) }
        try {
            PdfDocumentEngine.ensureInitialized(context)
            val pdfFile = File(context.filesDir, "pdfs/test_smoke.pdf").apply { parentFile?.mkdirs() }
            PDDocument().use { doc ->
                val page = PDPage()
                doc.addPage(page)
                PDPageContentStream(doc, page).use { cs ->
                    cs.beginText()
                    cs.setFont(PDType1Font.HELVETICA, 14f)
                    cs.newLineAtOffset(72f, 700f)
                    cs.showText("Physiology Lab Manual Homeostasis Test")
                    cs.endText()
                }
                doc.save(pdfFile)
            }
            val meta = runBlocking {
                repository.createPdfNote(
                    title = "Smoke PDF",
                    pdfFilePath = pdfFile.absolutePath,
                    pageSizesPt = listOf(612f to 792f),
                )
            }
            val controller = Robolectric.buildActivity(FragmentActivity::class.java).setup()
            val activity = controller.get()
            activity.setContent {
                FossNotesTheme(darkTheme = true, languageTag = "en") {
                    EditorScreen(
                        noteId = meta.id,
                        onBack = {},
                        onOpenSettings = {},
                        viewModel = viewModel,
                    )
                }
            }
            pumpFrames(activity, 1080, 1920, 40)
            if (uncaught.isNotEmpty()) throw AssertionError("Uncaught exception: ${uncaught.first()}", uncaught.first())
            assertThat(viewModel.uiState.value.isLoading).isFalse()
            assertThat(viewModel.uiState.value.noteMeta?.id).isEqualTo(meta.id)

            // Trigger long-press word selection
            val pageId = viewModel.uiState.value.pages.first().id
            viewModel.trySelectPdfWordAt(pageId, 180f, 180f, isSecondaryPane = false) {}
            pumpFrames(activity, 1080, 1920, 15)
            if (uncaught.isNotEmpty()) throw AssertionError("Uncaught exception: ${uncaught.first()}", uncaught.first())
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(prevHandler)
        }
    }
}
