package com.fossnotes.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.AppDisplayTheme
import com.fossnotes.core.model.CanvasInversionMode
import com.fossnotes.core.model.DebugTraceLogger
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.HighlighterTipStyle
import com.fossnotes.core.model.LaserMode
import com.fossnotes.core.model.LassoMode
import com.fossnotes.core.model.LibrarySortBy
import com.fossnotes.core.model.MiniMapPosition
import com.fossnotes.core.model.PageNumberPosition
import com.fossnotes.core.model.PdfInversionMode
import com.fossnotes.core.model.PencilMode
import com.fossnotes.core.model.StrokeLineStyle
import com.fossnotes.core.model.StylusButtonAction
import com.fossnotes.core.model.TextSelectionMode
import com.fossnotes.core.model.ToolbarItemId
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject
import javax.inject.Singleton

private val Context.editorDataStore: DataStore<Preferences> by preferencesDataStore(name = "fossnotes_editor_prefs")

data class EditorSettings(
    val stylusOnlyMode: Boolean = false,
    val stylusButtonAction: StylusButtonAction = StylusButtonAction.ERASER,
    val stylusSecondaryButtonAction: StylusButtonAction = StylusButtonAction.NONE,
    val darkCanvasInversion: Boolean = false,
    val canvasInversionMode: CanvasInversionMode = CanvasInversionMode.OFF,
    val pdfInversionMode: PdfInversionMode = PdfInversionMode.FOLLOW_CANVAS,
    // Eraser settings
    val eraserMode: EraserMode = EraserMode.STROKE,
    val eraseHighlighterOnly: Boolean = false,
    val eraseTapeOnly: Boolean = false,
    val eraserRadiusPx: Float = 28f,
    val holdToErase: Boolean = false,
    val holdToEraseSensitivity: Float = 0.5f,
    val scribbleToErase: Boolean = false,
    val eraserAutoReturn: Boolean = true,
    // Writing / Drawing / Highlighting settings
    val strokeLineStyle: StrokeLineStyle = StrokeLineStyle.SOLID,
    val fountainPressureSensitivity: Float = 1.0f,
    val fountainInkFlow: Float = 0.6f,
    val strokeStability: Float = 0.5f,
    val calligraphyNibAngleDeg: Float = -35f,
    val calligraphyNibWidthRatio: Float = 0.10f,
    val pencilMode: PencilMode = PencilMode.PENCIL,
    val highlighterTipStyle: HighlighterTipStyle = HighlighterTipStyle.FLAT,
    val highlighterStraightLine: Boolean = false,
    val autoShapeRecognition: Boolean = false,
    // Lasso settings
    val lassoMode: LassoMode = LassoMode.FREE,
    val lassoIncludeShapes: Boolean = true,
    val lassoIncludeTextBoxes: Boolean = true,
    val lassoIncludeImages: Boolean = true,
    // Shape settings
    val shapeLineStyle: StrokeLineStyle = StrokeLineStyle.SOLID,
    val shapeFillEnabled: Boolean = false,
    val shapeStrokeWidth: Float = 2.5f,
    // Study Tape settings (ARGB color with customizable opacity)
    val studyTapeColorArgb: Int = 0xF0FFCA28.toInt(),
    // Laser Pointer settings
    val laserMode: LaserMode = LaserMode.TRAIL,
    val laserColorArgb: Int = 0xFFFF1744.toInt(),
    val laserFadeSeconds: Float = 1.5f,
    // Movable Pen Toolbox dock state (free 2D floating placement anywhere + vertical/horizontal toggle)
    val penDockEdge: String = "LEFT",
    val penDockOffsetFraction: Float = 0.85f,
    val penDockFreeX: Float = 0.0f,
    val penDockFreeY: Float = 0.82f,
    val penDockHorizontal: Boolean = false,
    val penDockExpanded: Boolean = false,
    // Audio & Ink-Sync settings
    val audioPlaybackSpeed: Float = 1.0f,
    val audioInkSyncEnabled: Boolean = true,
    // Custom saved color swatches (ARGB ints) & editable 4 quick-color slots
    val customPaletteColors: List<Int> = emptyList(),
    val quickPenColors: List<Int> = emptyList(),
    val quickHighlighterColors: List<Int> = emptyList(),
    // Favorite tools set (names of ToolKind)
    val favoriteToolNames: Set<String> = emptySet(),
    // Gesture & Page settings
    val undoGestureEnabled: Boolean = true,
    val addPageMode: AddPageMode = AddPageMode.SWIPE_UP,
    val pageNumberPosition: PageNumberPosition = PageNumberPosition.NORMAL,
    val textSelectionMode: TextSelectionMode = TextSelectionMode.FINGER_ONLY,
    val freeMovingPage: Boolean = false,
    val dragResistance: Float = 0.35f,
    val adaptiveStrokeWidth: Boolean = false,
    val showMiniMap: Boolean = true,
    val miniMapPosition: MiniMapPosition = MiniMapPosition.BOTTOM_RIGHT,
    val showTabsBar: Boolean = false,
    // Tools, guides, display & language
    val instantDictionaryEnabled: Boolean = true,
    val autoShapeSnap: Boolean = true,
    val showAlignmentGuides: Boolean = true,
    val displayTheme: AppDisplayTheme = AppDisplayTheme.DARK,
    val appLanguageTag: String = "system",
    val toolbarItems: List<ToolbarItemId> = ToolbarItemId.DEFAULT_ORDER,
    val translationTargetLang: String = "es",
    // AI Assistant (BYOK)
    val aiBaseUrl: String = "https://api.openai.com/v1",
    val aiApiKey: String = "",
    val aiModel: String = "gpt-4o-mini",
    // Sync, backup & usage stats
    val cloudSyncEnabled: Boolean = false,
    val cloudBackupEnabled: Boolean = false,
    val cloudSyncProvider: String = "GOOGLE_DRIVE", // "GOOGLE_DRIVE" or "SYNC_FOLDER"
    val cloudDriveAccount: String = "",
    val googleOAuthClientId: String = "",
    val googleOAuthClientSecret: String = "",
    val googleOAuthRedirectMode: String = "LOOPBACK", // "LOOPBACK" or "ANDROID_URI"
    val googleAccessToken: String = "",
    val googleRefreshToken: String = "",
    val googleTokenExpiryMs: Long = 0L,
    val googleDriveFolderId: String = "",
    val cloudSyncFolderUri: String = "",
    val cloudSyncFolderLabel: String = "",
    val lastCloudSyncTimestampMs: Long = 0L,
    val lastCloudSyncSummary: String = "",
    // Periodic Local Backup (ON by default, Daily, overwrites previous backup to save space)
    val autoLocalBackupEnabled: Boolean = true,
    val autoLocalBackupIntervalDays: Int = 1,
    val autoLocalBackupTreeUri: String = "",
    val autoLocalBackupTreeLabel: String = "",
    val hasCompletedBackupSetup: Boolean = false,
    val lastAutoBackupTimestampMs: Long = 0L,
    val lastAutoBackupNoteCount: Int = 0,
    val lastAutoBackupSizeBytes: Long = 0L,
    val lastBackupTimestampMs: Long = 0L,
    val firstLaunchMs: Long = 0L,
    val libraryGridMode: Boolean = true,
    val librarySortBy: LibrarySortBy = LibrarySortBy.MODIFIED_DESC,
    val lastUsedFontFamily: String = "sans-serif",
    val debugOverlayEnabled: Boolean = false,
) {
    val isAiConfigured: Boolean
        get() {
            if (aiApiKey.isNotBlank()) return true
            val lower = aiBaseUrl.trim().lowercase()
            return lower.contains("://localhost") ||
                lower.contains("://127.0.0.1") ||
                lower.contains("://10.0.2.2") ||
                lower.contains("://[::1]")
        }

    val isGoogleDriveConnected: Boolean
        get() = googleAccessToken.isNotBlank() || googleRefreshToken.isNotBlank()

    val isSyncFolderConnected: Boolean
        get() = cloudSyncFolderUri.isNotBlank()

    val isCloudSyncReady: Boolean
        get() = when (cloudSyncProvider) {
            "SYNC_FOLDER" -> isSyncFolderConnected
            else -> isGoogleDriveConnected
        }

    fun effectiveCanvasInversionMode(): CanvasInversionMode =
        if (canvasInversionMode != CanvasInversionMode.OFF) canvasInversionMode
        else if (darkCanvasInversion) CanvasInversionMode.FULL_SMART
        else CanvasInversionMode.OFF

    fun effectivePdfInversionMode(): PdfInversionMode = when (pdfInversionMode) {
        PdfInversionMode.FOLLOW_CANVAS -> when (effectiveCanvasInversionMode()) {
            CanvasInversionMode.OFF -> PdfInversionMode.OFF
            CanvasInversionMode.BACKGROUND_ONLY -> PdfInversionMode.BACKGROUND_ONLY
            CanvasInversionMode.FULL_SMART -> PdfInversionMode.BACKGROUND_AND_ANNOTATIONS
        }
        else -> pdfInversionMode
    }
}

@Singleton
class EditorPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val STYLUS_ONLY = booleanPreferencesKey("stylus_only_mode")
        val STYLUS_BUTTON_ACTION = stringPreferencesKey("stylus_button_action")
        val STYLUS_SECONDARY_BUTTON_ACTION = stringPreferencesKey("stylus_secondary_button_action")
        val DARK_INVERSION = booleanPreferencesKey("dark_canvas_inversion")
        val CANVAS_INVERSION_MODE = stringPreferencesKey("canvas_inversion_mode")
        val PDF_INVERSION_MODE = stringPreferencesKey("pdf_inversion_mode")
        val ERASER_MODE = stringPreferencesKey("eraser_mode")
        val ERASE_HIGHLIGHTER_ONLY = booleanPreferencesKey("erase_highlighter_only")
        val ERASE_TAPE_ONLY = booleanPreferencesKey("erase_tape_only")
        val ERASER_RADIUS_PX = floatPreferencesKey("eraser_radius_px")
        val HOLD_TO_ERASE = booleanPreferencesKey("hold_to_erase")
        val HOLD_TO_ERASE_SENSITIVITY = floatPreferencesKey("hold_to_erase_sensitivity")
        val SCRIBBLE_TO_ERASE = booleanPreferencesKey("scribble_to_erase")
        val ERASER_AUTO_RETURN = booleanPreferencesKey("eraser_auto_return")

        val STROKE_LINE_STYLE = stringPreferencesKey("stroke_line_style")
        val FOUNTAIN_PRESSURE = floatPreferencesKey("fountain_pressure_sensitivity")
        val FOUNTAIN_INK_FLOW = floatPreferencesKey("fountain_ink_flow")
        val STROKE_STABILITY = floatPreferencesKey("stroke_stability")
        val CALLIGRAPHY_NIB_ANGLE = floatPreferencesKey("calligraphy_nib_angle")
        val CALLIGRAPHY_NIB_WIDTH = floatPreferencesKey("calligraphy_nib_width")
        val PENCIL_MODE = stringPreferencesKey("pencil_mode")
        val HIGHLIGHTER_TIP = stringPreferencesKey("highlighter_tip_style")
        val HIGHLIGHTER_STRAIGHT_LINE = booleanPreferencesKey("highlighter_straight_line")
        val AUTO_SHAPE_RECOGNITION = booleanPreferencesKey("auto_shape_recognition")

        val LASSO_MODE = stringPreferencesKey("lasso_mode")
        val LASSO_INC_SHAPES = booleanPreferencesKey("lasso_inc_shapes")
        val LASSO_INC_TEXT = booleanPreferencesKey("lasso_inc_text")
        val LASSO_INC_IMAGES = booleanPreferencesKey("lasso_inc_images")

        val SHAPE_LINE_STYLE = stringPreferencesKey("shape_line_style")
        val SHAPE_FILL_ENABLED = booleanPreferencesKey("shape_fill_enabled")
        val SHAPE_STROKE_WIDTH = floatPreferencesKey("shape_stroke_width")
        val STUDY_TAPE_COLOR_ARGB = intPreferencesKey("study_tape_color_argb")
        val LASER_MODE = stringPreferencesKey("laser_mode")
        val LASER_COLOR_ARGB = intPreferencesKey("laser_color_argb")
        val LASER_FADE_SECONDS = floatPreferencesKey("laser_fade_seconds")
        val AUDIO_PLAYBACK_SPEED = floatPreferencesKey("audio_playback_speed")
        val AUDIO_INK_SYNC_ENABLED = booleanPreferencesKey("audio_ink_sync_enabled")
        val CUSTOM_PALETTE_COLORS = stringPreferencesKey("custom_palette_colors")
        val QUICK_PEN_COLORS = stringPreferencesKey("quick_pen_colors")
        val QUICK_HIGHLIGHTER_COLORS = stringPreferencesKey("quick_highlighter_colors")
        val FAVORITE_TOOLS = stringPreferencesKey("favorite_tools")

        val UNDO_GESTURE = booleanPreferencesKey("undo_gesture_enabled")

        val ADD_PAGE_MODE = stringPreferencesKey("add_page_mode")
        val PAGE_NUMBER_POS = stringPreferencesKey("page_number_position")
        val TEXT_SELECTION_MODE = stringPreferencesKey("text_selection_mode")
        val FREE_MOVING_PAGE = booleanPreferencesKey("free_moving_page")
        val DRAG_RESISTANCE = floatPreferencesKey("drag_resistance")
        val ADAPTIVE_STROKE_WIDTH = booleanPreferencesKey("adaptive_stroke_width")
        val SHOW_MINI_MAP = booleanPreferencesKey("show_mini_map")
        val MINI_MAP_POSITION = stringPreferencesKey("mini_map_position")
        val SHOW_TABS_BAR = booleanPreferencesKey("show_tabs_bar")

        val INSTANT_DICTIONARY = booleanPreferencesKey("instant_dictionary_enabled")
        val AUTO_SHAPE_SNAP = booleanPreferencesKey("auto_shape_snap")
        val SHOW_ALIGNMENT_GUIDES = booleanPreferencesKey("show_alignment_guides")
        val DISPLAY_THEME = stringPreferencesKey("display_theme")
        val APP_LANGUAGE = stringPreferencesKey("app_language_tag")
        val TOOLBAR_ITEMS = stringPreferencesKey("toolbar_items")
        val TRANSLATION_TARGET_LANG = stringPreferencesKey("translation_target_lang")

        val AI_BASE_URL = stringPreferencesKey("ai_base_url")
        val AI_API_KEY = stringPreferencesKey("ai_api_key")
        val AI_MODEL = stringPreferencesKey("ai_model")

        val CLOUD_SYNC_ENABLED = booleanPreferencesKey("cloud_sync_enabled")
        val CLOUD_BACKUP_ENABLED = booleanPreferencesKey("cloud_backup_enabled")
        val CLOUD_SYNC_PROVIDER = stringPreferencesKey("cloud_sync_provider")
        val CLOUD_DRIVE_ACCOUNT = stringPreferencesKey("cloud_drive_account")
        val GOOGLE_OAUTH_CLIENT_ID = stringPreferencesKey("google_oauth_client_id")
        val GOOGLE_OAUTH_CLIENT_SECRET = stringPreferencesKey("google_oauth_client_secret")
        val GOOGLE_OAUTH_REDIRECT_MODE = stringPreferencesKey("google_oauth_redirect_mode")
        val GOOGLE_ACCESS_TOKEN = stringPreferencesKey("google_access_token")
        val GOOGLE_REFRESH_TOKEN = stringPreferencesKey("google_refresh_token")
        val GOOGLE_TOKEN_EXPIRY_MS = longPreferencesKey("google_token_expiry_ms")
        val GOOGLE_DRIVE_FOLDER_ID = stringPreferencesKey("google_drive_folder_id")
        val CLOUD_SYNC_FOLDER_URI = stringPreferencesKey("cloud_sync_folder_uri")
        val CLOUD_SYNC_FOLDER_LABEL = stringPreferencesKey("cloud_sync_folder_label")
        val LAST_CLOUD_SYNC_MS = longPreferencesKey("last_cloud_sync_ms")
        val LAST_CLOUD_SYNC_SUMMARY = stringPreferencesKey("last_cloud_sync_summary")

        val AUTO_LOCAL_BACKUP_ENABLED = booleanPreferencesKey("auto_local_backup_enabled")
        val AUTO_LOCAL_BACKUP_INTERVAL_DAYS = intPreferencesKey("auto_local_backup_interval_days")
        val AUTO_LOCAL_BACKUP_TREE_URI = stringPreferencesKey("auto_local_backup_tree_uri")
        val AUTO_LOCAL_BACKUP_TREE_LABEL = stringPreferencesKey("auto_local_backup_tree_label")
        val HAS_COMPLETED_BACKUP_SETUP = booleanPreferencesKey("has_completed_backup_setup")
        val LAST_AUTO_BACKUP_MS = longPreferencesKey("last_auto_backup_ms")
        val LAST_AUTO_BACKUP_NOTE_COUNT = intPreferencesKey("last_auto_backup_note_count")
        val LAST_AUTO_BACKUP_SIZE_BYTES = longPreferencesKey("last_auto_backup_size_bytes")

        val LAST_BACKUP_MS = longPreferencesKey("last_backup_ms")
        val FIRST_LAUNCH_MS = longPreferencesKey("first_launch_ms")
        val PEN_DOCK_EDGE = stringPreferencesKey("pen_dock_edge")
        val PEN_DOCK_OFFSET_FRACTION = floatPreferencesKey("pen_dock_offset_fraction")
        val PEN_DOCK_FREE_X = floatPreferencesKey("pen_dock_free_x")
        val PEN_DOCK_FREE_Y = floatPreferencesKey("pen_dock_free_y")
        val PEN_DOCK_HORIZONTAL = booleanPreferencesKey("pen_dock_horizontal")
        val PEN_DOCK_EXPANDED = booleanPreferencesKey("pen_dock_expanded")
        val LIBRARY_GRID_MODE = booleanPreferencesKey("library_grid_mode")
        val LIBRARY_SORT_BY = stringPreferencesKey("library_sort_by")
        val LAST_USED_FONT_FAMILY = stringPreferencesKey("last_used_font_family")
        val DEBUG_OVERLAY_ENABLED = booleanPreferencesKey("debug_overlay_enabled")
    }

    val settingsFlow: Flow<EditorSettings> = context.editorDataStore.data.map { prefs ->
        val rawToolbar = prefs[Keys.TOOLBAR_ITEMS]
        val parsedToolbar = if (rawToolbar.isNullOrBlank()) {
            ToolbarItemId.DEFAULT_ORDER
        } else {
            rawToolbar.split(",").mapNotNull { runCatching { ToolbarItemId.valueOf(it) }.getOrNull() }
                .ifEmpty { ToolbarItemId.DEFAULT_ORDER }
        }
        val favTools = prefs[Keys.FAVORITE_TOOLS]
            ?.split(",")
            ?.map { it.trim() }
            ?.filter { it.isNotEmpty() }
            ?.toSet()
            ?: emptySet()
        val customColors = prefs[Keys.CUSTOM_PALETTE_COLORS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            .orEmpty()
        val quickPenColors = prefs[Keys.QUICK_PEN_COLORS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.take(4)
            .orEmpty()
        val quickHighlighterColors = prefs[Keys.QUICK_HIGHLIGHTER_COLORS]
            ?.split(",")
            ?.mapNotNull { it.trim().toIntOrNull() }
            ?.take(4)
            .orEmpty()

        val legacyDark = prefs[Keys.DARK_INVERSION] ?: false
        val parsedCanvasInversion = prefs[Keys.CANVAS_INVERSION_MODE]
            ?.let { runCatching { CanvasInversionMode.valueOf(it) }.getOrNull() }
            ?: if (legacyDark) CanvasInversionMode.FULL_SMART else CanvasInversionMode.OFF
        val parsedPdfInversion = prefs[Keys.PDF_INVERSION_MODE]
            ?.let { runCatching { PdfInversionMode.valueOf(it) }.getOrNull() }
            ?: PdfInversionMode.FOLLOW_CANVAS
        val debugEnabled = prefs[Keys.DEBUG_OVERLAY_ENABLED] ?: false
        DebugTraceLogger.enabled = debugEnabled

        EditorSettings(
            stylusOnlyMode = prefs[Keys.STYLUS_ONLY] ?: false,
            stylusButtonAction = prefs[Keys.STYLUS_BUTTON_ACTION]
                ?.let { runCatching { StylusButtonAction.valueOf(it) }.getOrNull() }
                ?: StylusButtonAction.ERASER,
            stylusSecondaryButtonAction = prefs[Keys.STYLUS_SECONDARY_BUTTON_ACTION]
                ?.let { runCatching { StylusButtonAction.valueOf(it) }.getOrNull() }
                ?: StylusButtonAction.NONE,
            darkCanvasInversion = parsedCanvasInversion != CanvasInversionMode.OFF,
            canvasInversionMode = parsedCanvasInversion,
            pdfInversionMode = parsedPdfInversion,
            eraserMode = prefs[Keys.ERASER_MODE]?.let { runCatching { EraserMode.valueOf(it) }.getOrNull() }
                ?: EraserMode.STROKE,
            eraseHighlighterOnly = prefs[Keys.ERASE_HIGHLIGHTER_ONLY] ?: false,
            eraseTapeOnly = prefs[Keys.ERASE_TAPE_ONLY] ?: false,
            eraserRadiusPx = prefs[Keys.ERASER_RADIUS_PX] ?: 28f,
            holdToErase = prefs[Keys.HOLD_TO_ERASE] ?: false,
            holdToEraseSensitivity = prefs[Keys.HOLD_TO_ERASE_SENSITIVITY] ?: 0.5f,
            scribbleToErase = prefs[Keys.SCRIBBLE_TO_ERASE] ?: false,
            eraserAutoReturn = prefs[Keys.ERASER_AUTO_RETURN] ?: true,
            strokeLineStyle = prefs[Keys.STROKE_LINE_STYLE]?.let { runCatching { StrokeLineStyle.valueOf(it) }.getOrNull() }
                ?: StrokeLineStyle.SOLID,
            fountainPressureSensitivity = prefs[Keys.FOUNTAIN_PRESSURE] ?: 1.0f,
            fountainInkFlow = prefs[Keys.FOUNTAIN_INK_FLOW] ?: 0.6f,
            strokeStability = prefs[Keys.STROKE_STABILITY] ?: 0.5f,
            calligraphyNibAngleDeg = prefs[Keys.CALLIGRAPHY_NIB_ANGLE] ?: -35f,
            calligraphyNibWidthRatio = prefs[Keys.CALLIGRAPHY_NIB_WIDTH] ?: 0.10f,
            pencilMode = prefs[Keys.PENCIL_MODE]?.let { runCatching { PencilMode.valueOf(it) }.getOrNull() }
                ?: PencilMode.PENCIL,
            highlighterTipStyle = prefs[Keys.HIGHLIGHTER_TIP]?.let { runCatching { HighlighterTipStyle.valueOf(it) }.getOrNull() }
                ?: HighlighterTipStyle.FLAT,
            highlighterStraightLine = prefs[Keys.HIGHLIGHTER_STRAIGHT_LINE] ?: false,
            autoShapeRecognition = prefs[Keys.AUTO_SHAPE_RECOGNITION] ?: false,
            lassoMode = prefs[Keys.LASSO_MODE]?.let { runCatching { LassoMode.valueOf(it) }.getOrNull() }
                ?: LassoMode.FREE,
            lassoIncludeShapes = prefs[Keys.LASSO_INC_SHAPES] ?: true,
            lassoIncludeTextBoxes = prefs[Keys.LASSO_INC_TEXT] ?: true,
            lassoIncludeImages = prefs[Keys.LASSO_INC_IMAGES] ?: true,
            shapeLineStyle = prefs[Keys.SHAPE_LINE_STYLE]?.let { runCatching { StrokeLineStyle.valueOf(it) }.getOrNull() }
                ?: StrokeLineStyle.SOLID,
            shapeFillEnabled = prefs[Keys.SHAPE_FILL_ENABLED] ?: false,
            shapeStrokeWidth = prefs[Keys.SHAPE_STROKE_WIDTH] ?: 2.5f,
            studyTapeColorArgb = prefs[Keys.STUDY_TAPE_COLOR_ARGB] ?: 0xF0FFCA28.toInt(),
            laserMode = prefs[Keys.LASER_MODE]?.let { runCatching { LaserMode.valueOf(it) }.getOrNull() }
                ?: LaserMode.TRAIL,
            laserColorArgb = prefs[Keys.LASER_COLOR_ARGB] ?: 0xFFFF1744.toInt(),
            laserFadeSeconds = prefs[Keys.LASER_FADE_SECONDS] ?: 1.5f,
            penDockEdge = prefs[Keys.PEN_DOCK_EDGE] ?: "LEFT",
            penDockOffsetFraction = (prefs[Keys.PEN_DOCK_OFFSET_FRACTION] ?: 0.85f).coerceIn(0.05f, 0.95f),
            penDockFreeX = (prefs[Keys.PEN_DOCK_FREE_X] ?: when ((prefs[Keys.PEN_DOCK_EDGE] ?: "LEFT").uppercase()) {
                "RIGHT" -> 1.0f
                "TOP", "BOTTOM" -> (prefs[Keys.PEN_DOCK_OFFSET_FRACTION] ?: 0.5f)
                else -> 0.0f
            }).coerceIn(0f, 1f),
            penDockFreeY = (prefs[Keys.PEN_DOCK_FREE_Y] ?: when ((prefs[Keys.PEN_DOCK_EDGE] ?: "LEFT").uppercase()) {
                "TOP" -> 0.0f
                "BOTTOM" -> 1.0f
                else -> (prefs[Keys.PEN_DOCK_OFFSET_FRACTION] ?: 0.82f)
            }).coerceIn(0f, 1f),
            penDockHorizontal = prefs[Keys.PEN_DOCK_HORIZONTAL]
                ?: ((prefs[Keys.PEN_DOCK_EDGE] ?: "LEFT").uppercase() in setOf("TOP", "BOTTOM")),
            penDockExpanded = prefs[Keys.PEN_DOCK_EXPANDED] ?: false,
            audioPlaybackSpeed = prefs[Keys.AUDIO_PLAYBACK_SPEED] ?: 1.0f,
            audioInkSyncEnabled = prefs[Keys.AUDIO_INK_SYNC_ENABLED] ?: true,
            customPaletteColors = customColors,
            quickPenColors = quickPenColors,
            quickHighlighterColors = quickHighlighterColors,
            favoriteToolNames = favTools,
            undoGestureEnabled = prefs[Keys.UNDO_GESTURE] ?: true,
            addPageMode = prefs[Keys.ADD_PAGE_MODE]?.let { runCatching { AddPageMode.valueOf(it) }.getOrNull() }
                ?: AddPageMode.SWIPE_UP,
            pageNumberPosition = prefs[Keys.PAGE_NUMBER_POS]?.let { runCatching { PageNumberPosition.valueOf(it) }.getOrNull() }
                ?: PageNumberPosition.NORMAL,
            textSelectionMode = prefs[Keys.TEXT_SELECTION_MODE]?.let { runCatching { TextSelectionMode.valueOf(it) }.getOrNull() }
                ?: TextSelectionMode.FINGER_ONLY,
            freeMovingPage = prefs[Keys.FREE_MOVING_PAGE] ?: false,
            dragResistance = prefs[Keys.DRAG_RESISTANCE] ?: 0.35f,
            adaptiveStrokeWidth = prefs[Keys.ADAPTIVE_STROKE_WIDTH] ?: false,
            showMiniMap = prefs[Keys.SHOW_MINI_MAP] ?: true,
            miniMapPosition = prefs[Keys.MINI_MAP_POSITION]?.let { runCatching { MiniMapPosition.valueOf(it) }.getOrNull() }
                ?: MiniMapPosition.BOTTOM_RIGHT,
            showTabsBar = prefs[Keys.SHOW_TABS_BAR] ?: false,
            instantDictionaryEnabled = prefs[Keys.INSTANT_DICTIONARY] ?: true,
            autoShapeSnap = prefs[Keys.AUTO_SHAPE_SNAP] ?: true,
            showAlignmentGuides = prefs[Keys.SHOW_ALIGNMENT_GUIDES] ?: true,
            displayTheme = prefs[Keys.DISPLAY_THEME]?.let { runCatching { AppDisplayTheme.valueOf(it) }.getOrNull() }
                ?: AppDisplayTheme.DARK,
            appLanguageTag = prefs[Keys.APP_LANGUAGE] ?: "system",
            toolbarItems = parsedToolbar,
            translationTargetLang = prefs[Keys.TRANSLATION_TARGET_LANG] ?: "es",
            aiBaseUrl = prefs[Keys.AI_BASE_URL] ?: "https://api.openai.com/v1",
            aiApiKey = prefs[Keys.AI_API_KEY] ?: "",
            aiModel = prefs[Keys.AI_MODEL] ?: "gpt-4o-mini",
            cloudSyncEnabled = prefs[Keys.CLOUD_SYNC_ENABLED] ?: false,
            cloudBackupEnabled = prefs[Keys.CLOUD_BACKUP_ENABLED] ?: false,
            cloudSyncProvider = prefs[Keys.CLOUD_SYNC_PROVIDER] ?: "GOOGLE_DRIVE",
            cloudDriveAccount = prefs[Keys.CLOUD_DRIVE_ACCOUNT] ?: "",
            googleOAuthClientId = prefs[Keys.GOOGLE_OAUTH_CLIENT_ID] ?: "",
            googleOAuthClientSecret = prefs[Keys.GOOGLE_OAUTH_CLIENT_SECRET] ?: "",
            googleOAuthRedirectMode = prefs[Keys.GOOGLE_OAUTH_REDIRECT_MODE] ?: "LOOPBACK",
            googleAccessToken = prefs[Keys.GOOGLE_ACCESS_TOKEN] ?: "",
            googleRefreshToken = prefs[Keys.GOOGLE_REFRESH_TOKEN] ?: "",
            googleTokenExpiryMs = prefs[Keys.GOOGLE_TOKEN_EXPIRY_MS] ?: 0L,
            googleDriveFolderId = prefs[Keys.GOOGLE_DRIVE_FOLDER_ID] ?: "",
            cloudSyncFolderUri = prefs[Keys.CLOUD_SYNC_FOLDER_URI] ?: "",
            cloudSyncFolderLabel = prefs[Keys.CLOUD_SYNC_FOLDER_LABEL] ?: "",
            lastCloudSyncTimestampMs = prefs[Keys.LAST_CLOUD_SYNC_MS] ?: 0L,
            lastCloudSyncSummary = prefs[Keys.LAST_CLOUD_SYNC_SUMMARY] ?: "",
            autoLocalBackupEnabled = prefs[Keys.AUTO_LOCAL_BACKUP_ENABLED] ?: true,
            autoLocalBackupIntervalDays = (prefs[Keys.AUTO_LOCAL_BACKUP_INTERVAL_DAYS] ?: 1).coerceIn(1, 30),
            autoLocalBackupTreeUri = prefs[Keys.AUTO_LOCAL_BACKUP_TREE_URI] ?: "",
            autoLocalBackupTreeLabel = prefs[Keys.AUTO_LOCAL_BACKUP_TREE_LABEL] ?: "",
            hasCompletedBackupSetup = prefs[Keys.HAS_COMPLETED_BACKUP_SETUP] ?: false,
            lastAutoBackupTimestampMs = prefs[Keys.LAST_AUTO_BACKUP_MS] ?: 0L,
            lastAutoBackupNoteCount = prefs[Keys.LAST_AUTO_BACKUP_NOTE_COUNT] ?: 0,
            lastAutoBackupSizeBytes = prefs[Keys.LAST_AUTO_BACKUP_SIZE_BYTES] ?: 0L,
            lastBackupTimestampMs = prefs[Keys.LAST_BACKUP_MS] ?: 0L,
            firstLaunchMs = prefs[Keys.FIRST_LAUNCH_MS] ?: 0L,
            libraryGridMode = prefs[Keys.LIBRARY_GRID_MODE] ?: true,
            librarySortBy = prefs[Keys.LIBRARY_SORT_BY]?.let { runCatching { LibrarySortBy.valueOf(it) }.getOrNull() }
                ?: LibrarySortBy.MODIFIED_DESC,
            lastUsedFontFamily = prefs[Keys.LAST_USED_FONT_FAMILY] ?: "sans-serif",
            debugOverlayEnabled = debugEnabled,
        )
    }

    suspend fun ensureFirstLaunchRecorded() {
        context.editorDataStore.edit { prefs ->
            if ((prefs[Keys.FIRST_LAUNCH_MS] ?: 0L) == 0L) {
                prefs[Keys.FIRST_LAUNCH_MS] = System.currentTimeMillis()
            }
        }
    }

    suspend fun setStylusOnly(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.STYLUS_ONLY] = enabled }
    }

    suspend fun setStylusButtonAction(action: StylusButtonAction) {
        context.editorDataStore.edit { it[Keys.STYLUS_BUTTON_ACTION] = action.name }
    }

    suspend fun setStylusSecondaryButtonAction(action: StylusButtonAction) {
        context.editorDataStore.edit { it[Keys.STYLUS_SECONDARY_BUTTON_ACTION] = action.name }
    }

    suspend fun setStudyTapeColor(colorArgb: Int) {
        context.editorDataStore.edit { it[Keys.STUDY_TAPE_COLOR_ARGB] = colorArgb }
    }

    suspend fun setQuickPenColors(colors: List<Int>) {
        context.editorDataStore.edit {
            it[Keys.QUICK_PEN_COLORS] = colors.take(4).joinToString(",")
        }
    }

    suspend fun setQuickHighlighterColors(colors: List<Int>) {
        context.editorDataStore.edit {
            it[Keys.QUICK_HIGHLIGHTER_COLORS] = colors.take(4).joinToString(",")
        }
    }

    suspend fun setDarkCanvasInversion(enabled: Boolean) {
        val mode = if (enabled) CanvasInversionMode.FULL_SMART else CanvasInversionMode.OFF
        context.editorDataStore.edit {
            it[Keys.DARK_INVERSION] = enabled
            it[Keys.CANVAS_INVERSION_MODE] = mode.name
        }
    }

    suspend fun setCanvasInversionMode(mode: CanvasInversionMode) {
        context.editorDataStore.edit {
            it[Keys.CANVAS_INVERSION_MODE] = mode.name
            it[Keys.DARK_INVERSION] = mode != CanvasInversionMode.OFF
        }
    }

    suspend fun setPdfInversionMode(mode: PdfInversionMode) {
        context.editorDataStore.edit { it[Keys.PDF_INVERSION_MODE] = mode.name }
    }

    suspend fun setEraserMode(mode: EraserMode) {
        context.editorDataStore.edit { it[Keys.ERASER_MODE] = mode.name }
    }

    suspend fun setEraseHighlighterOnly(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.ERASE_HIGHLIGHTER_ONLY] = enabled }
    }

    suspend fun setEraseTapeOnly(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.ERASE_TAPE_ONLY] = enabled }
    }

    suspend fun setEraserRadius(radiusPx: Float) {
        context.editorDataStore.edit { it[Keys.ERASER_RADIUS_PX] = radiusPx.coerceIn(8f, 96f) }
    }

    suspend fun setHoldToErase(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.HOLD_TO_ERASE] = enabled }
    }

    suspend fun setHoldToEraseSensitivity(value: Float) {
        context.editorDataStore.edit { it[Keys.HOLD_TO_ERASE_SENSITIVITY] = value.coerceIn(0f, 1f) }
    }

    suspend fun setScribbleToErase(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.SCRIBBLE_TO_ERASE] = enabled }
    }

    suspend fun setEraserAutoReturn(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.ERASER_AUTO_RETURN] = enabled }
    }

    suspend fun setStrokeLineStyle(style: StrokeLineStyle) {
        context.editorDataStore.edit { it[Keys.STROKE_LINE_STYLE] = style.name }
    }

    suspend fun setFountainPressureSensitivity(value: Float) {
        context.editorDataStore.edit { it[Keys.FOUNTAIN_PRESSURE] = value.coerceIn(0f, 1f) }
    }

    suspend fun setFountainInkFlow(value: Float) {
        context.editorDataStore.edit { it[Keys.FOUNTAIN_INK_FLOW] = value.coerceIn(0f, 1f) }
    }

    suspend fun setStrokeStability(value: Float) {
        context.editorDataStore.edit { it[Keys.STROKE_STABILITY] = value.coerceIn(0f, 1f) }
    }

    suspend fun setCalligraphyNibAngle(deg: Float) {
        context.editorDataStore.edit { it[Keys.CALLIGRAPHY_NIB_ANGLE] = deg.coerceIn(-90f, 90f) }
    }

    suspend fun setCalligraphyNibWidthRatio(ratio: Float) {
        context.editorDataStore.edit { it[Keys.CALLIGRAPHY_NIB_WIDTH] = ratio.coerceIn(0.05f, 1f) }
    }

    suspend fun setPencilMode(mode: PencilMode) {
        context.editorDataStore.edit { it[Keys.PENCIL_MODE] = mode.name }
    }

    suspend fun setHighlighterTipStyle(style: HighlighterTipStyle) {
        context.editorDataStore.edit { it[Keys.HIGHLIGHTER_TIP] = style.name }
    }

    suspend fun setHighlighterStraightLine(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.HIGHLIGHTER_STRAIGHT_LINE] = enabled }
    }

    suspend fun setAutoShapeRecognition(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.AUTO_SHAPE_RECOGNITION] = enabled }
    }

    suspend fun setLassoMode(mode: LassoMode) {
        context.editorDataStore.edit { it[Keys.LASSO_MODE] = mode.name }
    }

    suspend fun setLassoIncludeShapes(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.LASSO_INC_SHAPES] = enabled }
    }

    suspend fun setLassoIncludeTextBoxes(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.LASSO_INC_TEXT] = enabled }
    }

    suspend fun setLassoIncludeImages(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.LASSO_INC_IMAGES] = enabled }
    }

    suspend fun setShapeLineStyle(style: StrokeLineStyle) {
        context.editorDataStore.edit { it[Keys.SHAPE_LINE_STYLE] = style.name }
    }

    suspend fun setShapeFillEnabled(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.SHAPE_FILL_ENABLED] = enabled }
    }

    suspend fun setShapeStrokeWidth(width: Float) {
        context.editorDataStore.edit { it[Keys.SHAPE_STROKE_WIDTH] = width.coerceIn(1f, 24f) }
    }

    suspend fun toggleFavoriteTool(toolName: String) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[Keys.FAVORITE_TOOLS]
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                ?.toMutableSet()
                ?: mutableSetOf()
            if (toolName in current) current.remove(toolName) else current.add(toolName)
            prefs[Keys.FAVORITE_TOOLS] = current.joinToString(",")
        }
    }

    suspend fun setUndoGestureEnabled(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.UNDO_GESTURE] = enabled }
    }

    suspend fun setAddPageMode(mode: AddPageMode) {
        context.editorDataStore.edit { it[Keys.ADD_PAGE_MODE] = mode.name }
    }

    suspend fun setPageNumberPosition(pos: PageNumberPosition) {
        context.editorDataStore.edit { it[Keys.PAGE_NUMBER_POS] = pos.name }
    }

    suspend fun setTextSelectionMode(mode: TextSelectionMode) {
        context.editorDataStore.edit { it[Keys.TEXT_SELECTION_MODE] = mode.name }
    }

    suspend fun setFreeMovingPage(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.FREE_MOVING_PAGE] = enabled }
    }

    suspend fun setDragResistance(value: Float) {
        context.editorDataStore.edit { it[Keys.DRAG_RESISTANCE] = value.coerceIn(0f, 1f) }
    }

    suspend fun setAdaptiveStrokeWidth(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.ADAPTIVE_STROKE_WIDTH] = enabled }
    }

    suspend fun setShowMiniMap(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.SHOW_MINI_MAP] = enabled }
    }

    suspend fun setShowTabsBar(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.SHOW_TABS_BAR] = enabled }
    }

    suspend fun setInstantDictionaryEnabled(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.INSTANT_DICTIONARY] = enabled }
    }

    suspend fun setAutoShapeSnap(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.AUTO_SHAPE_SNAP] = enabled }
    }

    suspend fun setShowAlignmentGuides(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.SHOW_ALIGNMENT_GUIDES] = enabled }
    }

    suspend fun setDisplayTheme(theme: AppDisplayTheme) {
        context.editorDataStore.edit { it[Keys.DISPLAY_THEME] = theme.name }
    }

    suspend fun setAppLanguageTag(tag: String) {
        context.editorDataStore.edit { it[Keys.APP_LANGUAGE] = tag }
    }

    suspend fun setToolbarItems(items: List<ToolbarItemId>) {
        val cleaned = items.ifEmpty { ToolbarItemId.DEFAULT_ORDER }
        context.editorDataStore.edit { it[Keys.TOOLBAR_ITEMS] = cleaned.joinToString(",") { item -> item.name } }
    }

    suspend fun setTranslationTargetLang(langCode: String) {
        context.editorDataStore.edit { it[Keys.TRANSLATION_TARGET_LANG] = langCode }
    }

    suspend fun setAiConfig(baseUrl: String, apiKey: String, model: String) {
        context.editorDataStore.edit {
            it[Keys.AI_BASE_URL] = baseUrl.trim().ifEmpty { "https://api.openai.com/v1" }
            it[Keys.AI_API_KEY] = apiKey.trim()
            it[Keys.AI_MODEL] = model.trim().ifEmpty { "gpt-4o-mini" }
        }
    }

    suspend fun setCloudSyncConfig(syncEnabled: Boolean, backupEnabled: Boolean, account: String) {
        context.editorDataStore.edit {
            it[Keys.CLOUD_SYNC_ENABLED] = syncEnabled
            it[Keys.CLOUD_BACKUP_ENABLED] = backupEnabled
            it[Keys.CLOUD_DRIVE_ACCOUNT] = account.trim()
        }
    }

    suspend fun setCloudSyncEnabled(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.CLOUD_SYNC_ENABLED] = enabled }
    }

    suspend fun setCloudBackupEnabled(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.CLOUD_BACKUP_ENABLED] = enabled }
    }

    suspend fun setCloudSyncProvider(provider: String) {
        context.editorDataStore.edit { it[Keys.CLOUD_SYNC_PROVIDER] = provider }
    }

    suspend fun setGoogleOAuthClientConfig(
        clientId: String,
        clientSecret: String,
        redirectMode: String,
    ) {
        context.editorDataStore.edit {
            it[Keys.GOOGLE_OAUTH_CLIENT_ID] = clientId.trim()
            it[Keys.GOOGLE_OAUTH_CLIENT_SECRET] = clientSecret.trim()
            it[Keys.GOOGLE_OAUTH_REDIRECT_MODE] = redirectMode
        }
    }

    suspend fun saveGoogleOAuthTokens(
        accessToken: String,
        refreshToken: String?,
        expiryMs: Long,
        accountEmail: String? = null,
    ) {
        context.editorDataStore.edit { prefs ->
            prefs[Keys.GOOGLE_ACCESS_TOKEN] = accessToken.trim()
            if (!refreshToken.isNullOrBlank()) {
                prefs[Keys.GOOGLE_REFRESH_TOKEN] = refreshToken.trim()
            }
            prefs[Keys.GOOGLE_TOKEN_EXPIRY_MS] = expiryMs
            if (!accountEmail.isNullOrBlank()) {
                prefs[Keys.CLOUD_DRIVE_ACCOUNT] = accountEmail.trim()
            }
            prefs[Keys.CLOUD_SYNC_ENABLED] = true
            prefs[Keys.CLOUD_SYNC_PROVIDER] = "GOOGLE_DRIVE"
        }
    }

    suspend fun setGoogleDriveFolderId(folderId: String) {
        context.editorDataStore.edit { it[Keys.GOOGLE_DRIVE_FOLDER_ID] = folderId.trim() }
    }

    suspend fun clearGoogleOAuthSession() {
        context.editorDataStore.edit { prefs ->
            prefs[Keys.GOOGLE_ACCESS_TOKEN] = ""
            prefs[Keys.GOOGLE_REFRESH_TOKEN] = ""
            prefs[Keys.GOOGLE_OAUTH_CLIENT_SECRET] = ""
            prefs[Keys.GOOGLE_TOKEN_EXPIRY_MS] = 0L
            prefs[Keys.GOOGLE_DRIVE_FOLDER_ID] = ""
            prefs[Keys.CLOUD_DRIVE_ACCOUNT] = ""
            prefs[Keys.CLOUD_SYNC_ENABLED] = false
        }
    }

    suspend fun setCloudSyncFolder(treeUri: String, label: String) {
        context.editorDataStore.edit { prefs ->
            prefs[Keys.CLOUD_SYNC_FOLDER_URI] = treeUri.trim()
            prefs[Keys.CLOUD_SYNC_FOLDER_LABEL] = label.trim()
            if (treeUri.isNotBlank()) {
                prefs[Keys.CLOUD_SYNC_ENABLED] = true
                prefs[Keys.CLOUD_SYNC_PROVIDER] = "SYNC_FOLDER"
            }
        }
    }

    suspend fun clearCloudSyncFolder() {
        context.editorDataStore.edit { prefs ->
            prefs[Keys.CLOUD_SYNC_FOLDER_URI] = ""
            prefs[Keys.CLOUD_SYNC_FOLDER_LABEL] = ""
            if (prefs[Keys.CLOUD_SYNC_PROVIDER] == "SYNC_FOLDER") {
                prefs[Keys.CLOUD_SYNC_ENABLED] = false
            }
        }
    }

    suspend fun recordCloudSyncResult(summary: String, ts: Long = System.currentTimeMillis()) {
        context.editorDataStore.edit {
            it[Keys.LAST_CLOUD_SYNC_MS] = ts
            it[Keys.LAST_CLOUD_SYNC_SUMMARY] = summary
        }
    }

    suspend fun setAutoLocalBackupEnabled(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.AUTO_LOCAL_BACKUP_ENABLED] = enabled }
    }

    suspend fun setAutoLocalBackupIntervalDays(days: Int) {
        context.editorDataStore.edit { it[Keys.AUTO_LOCAL_BACKUP_INTERVAL_DAYS] = days.coerceIn(1, 30) }
    }

    suspend fun setAutoLocalBackupFolder(treeUri: String, label: String) {
        context.editorDataStore.edit {
            it[Keys.AUTO_LOCAL_BACKUP_TREE_URI] = treeUri.trim()
            it[Keys.AUTO_LOCAL_BACKUP_TREE_LABEL] = label.trim()
            if (treeUri.isNotBlank()) {
                it[Keys.HAS_COMPLETED_BACKUP_SETUP] = true
            }
        }
    }

    suspend fun setBackupSetupCompleted(completed: Boolean) {
        context.editorDataStore.edit { it[Keys.HAS_COMPLETED_BACKUP_SETUP] = completed }
    }

    suspend fun recordAutoBackupResult(
        noteCount: Int,
        sizeBytes: Long,
        ts: Long = System.currentTimeMillis(),
    ) {
        context.editorDataStore.edit {
            it[Keys.LAST_AUTO_BACKUP_MS] = ts
            it[Keys.LAST_AUTO_BACKUP_NOTE_COUNT] = noteCount
            it[Keys.LAST_AUTO_BACKUP_SIZE_BYTES] = sizeBytes
            it[Keys.LAST_BACKUP_MS] = ts
        }
    }

    suspend fun setLaserMode(mode: LaserMode) {
        context.editorDataStore.edit { it[Keys.LASER_MODE] = mode.name }
    }

    suspend fun setLaserColor(colorArgb: Int) {
        context.editorDataStore.edit { it[Keys.LASER_COLOR_ARGB] = colorArgb }
    }

    suspend fun setLaserFadeSeconds(seconds: Float) {
        context.editorDataStore.edit { it[Keys.LASER_FADE_SECONDS] = seconds.coerceIn(0.8f, 4.5f) }
    }

    suspend fun setAudioPlaybackSpeed(speed: Float) {
        context.editorDataStore.edit { it[Keys.AUDIO_PLAYBACK_SPEED] = speed.coerceIn(0.5f, 2.5f) }
    }

    suspend fun setAudioInkSyncEnabled(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.AUDIO_INK_SYNC_ENABLED] = enabled }
    }

    suspend fun addCustomPaletteColor(colorArgb: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_PALETTE_COLORS]
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.filter { it != colorArgb }
                .orEmpty()
            val updated = (listOf(colorArgb) + current).take(12)
            prefs[Keys.CUSTOM_PALETTE_COLORS] = updated.joinToString(",")
        }
    }

    suspend fun removeCustomPaletteColor(colorArgb: Int) {
        context.editorDataStore.edit { prefs ->
            val current = prefs[Keys.CUSTOM_PALETTE_COLORS]
                ?.split(",")
                ?.mapNotNull { it.trim().toIntOrNull() }
                ?.filter { it != colorArgb }
                .orEmpty()
            prefs[Keys.CUSTOM_PALETTE_COLORS] = current.joinToString(",")
        }
    }

    suspend fun recordBackupTimestamp(ts: Long = System.currentTimeMillis()) {
        context.editorDataStore.edit { it[Keys.LAST_BACKUP_MS] = ts }
    }

    suspend fun setPenDockPosition(edge: String, offsetFraction: Float) {
        context.editorDataStore.edit {
            it[Keys.PEN_DOCK_EDGE] = edge
            it[Keys.PEN_DOCK_OFFSET_FRACTION] = offsetFraction.coerceIn(0.05f, 0.95f)
        }
    }

    suspend fun setPenDockFreePosition(xFraction: Float, yFraction: Float, horizontal: Boolean) {
        context.editorDataStore.edit {
            it[Keys.PEN_DOCK_FREE_X] = xFraction.coerceIn(0f, 1f)
            it[Keys.PEN_DOCK_FREE_Y] = yFraction.coerceIn(0f, 1f)
            it[Keys.PEN_DOCK_HORIZONTAL] = horizontal
        }
    }

    suspend fun setPenDockExpanded(expanded: Boolean) {
        context.editorDataStore.edit { it[Keys.PEN_DOCK_EXPANDED] = expanded }
    }

    suspend fun setLibraryGridMode(isGrid: Boolean) {
        context.editorDataStore.edit { it[Keys.LIBRARY_GRID_MODE] = isGrid }
    }

    suspend fun setLibrarySortBy(sortBy: LibrarySortBy) {
        context.editorDataStore.edit { it[Keys.LIBRARY_SORT_BY] = sortBy.name }
    }

    suspend fun setLastUsedFontFamily(fontFamily: String) {
        context.editorDataStore.edit { it[Keys.LAST_USED_FONT_FAMILY] = fontFamily.ifBlank { "sans-serif" } }
    }

    suspend fun setMiniMapPosition(position: MiniMapPosition) {
        context.editorDataStore.edit { it[Keys.MINI_MAP_POSITION] = position.name }
    }

    suspend fun setDebugOverlayEnabled(enabled: Boolean) {
        DebugTraceLogger.enabled = enabled
        context.editorDataStore.edit { it[Keys.DEBUG_OVERLAY_ENABLED] = enabled }
    }
}
