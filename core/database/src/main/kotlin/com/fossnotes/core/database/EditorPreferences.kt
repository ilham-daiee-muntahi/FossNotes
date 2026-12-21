package com.fossnotes.core.database

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.fossnotes.core.model.AddPageMode
import com.fossnotes.core.model.AppDisplayTheme
import com.fossnotes.core.model.EraserMode
import com.fossnotes.core.model.PageNumberPosition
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
    val darkCanvasInversion: Boolean = false,
    val eraserMode: EraserMode = EraserMode.PIXEL,
    val eraseHighlighterOnly: Boolean = false,
    val eraserRadiusPx: Float = 24f,
    val undoGestureEnabled: Boolean = true,
    // Page settings
    val addPageMode: AddPageMode = AddPageMode.SWIPE_UP,
    val pageNumberPosition: PageNumberPosition = PageNumberPosition.NORMAL,
    val textSelectionMode: TextSelectionMode = TextSelectionMode.FINGER_ONLY,
    val freeMovingPage: Boolean = false,
    val dragResistance: Float = 0.35f,
    val adaptiveStrokeWidth: Boolean = false,
    val showMiniMap: Boolean = true,
    val showTabsBar: Boolean = true,
    // Tools, guides, display & language
    val instantDictionaryEnabled: Boolean = true,
    val autoShapeSnap: Boolean = true,
    val showAlignmentGuides: Boolean = true,
    val displayTheme: AppDisplayTheme = AppDisplayTheme.SYSTEM,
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
    val cloudDriveAccount: String = "",
    val lastBackupTimestampMs: Long = 0L,
    val firstLaunchMs: Long = 0L,
)

@Singleton
class EditorPreferences @Inject constructor(
    @ApplicationContext private val context: Context,
) {
    private object Keys {
        val STYLUS_ONLY = booleanPreferencesKey("stylus_only_mode")
        val DARK_INVERSION = booleanPreferencesKey("dark_canvas_inversion")
        val ERASER_MODE = stringPreferencesKey("eraser_mode")
        val ERASE_HIGHLIGHTER_ONLY = booleanPreferencesKey("erase_highlighter_only")
        val ERASER_RADIUS_PX = floatPreferencesKey("eraser_radius_px")
        val UNDO_GESTURE = booleanPreferencesKey("undo_gesture_enabled")

        val ADD_PAGE_MODE = stringPreferencesKey("add_page_mode")
        val PAGE_NUMBER_POS = stringPreferencesKey("page_number_position")
        val TEXT_SELECTION_MODE = stringPreferencesKey("text_selection_mode")
        val FREE_MOVING_PAGE = booleanPreferencesKey("free_moving_page")
        val DRAG_RESISTANCE = floatPreferencesKey("drag_resistance")
        val ADAPTIVE_STROKE_WIDTH = booleanPreferencesKey("adaptive_stroke_width")
        val SHOW_MINI_MAP = booleanPreferencesKey("show_mini_map")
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
        val CLOUD_DRIVE_ACCOUNT = stringPreferencesKey("cloud_drive_account")
        val LAST_BACKUP_MS = longPreferencesKey("last_backup_ms")
        val FIRST_LAUNCH_MS = longPreferencesKey("first_launch_ms")
    }

    val settingsFlow: Flow<EditorSettings> = context.editorDataStore.data.map { prefs ->
        val rawToolbar = prefs[Keys.TOOLBAR_ITEMS]
        val parsedToolbar = if (rawToolbar.isNullOrBlank()) {
            ToolbarItemId.DEFAULT_ORDER
        } else {
            rawToolbar.split(",").mapNotNull { runCatching { ToolbarItemId.valueOf(it) }.getOrNull() }
                .ifEmpty { ToolbarItemId.DEFAULT_ORDER }
        }
        EditorSettings(
            stylusOnlyMode = prefs[Keys.STYLUS_ONLY] ?: false,
            darkCanvasInversion = prefs[Keys.DARK_INVERSION] ?: false,
            eraserMode = prefs[Keys.ERASER_MODE]?.let { runCatching { EraserMode.valueOf(it) }.getOrNull() }
                ?: EraserMode.PIXEL,
            eraseHighlighterOnly = prefs[Keys.ERASE_HIGHLIGHTER_ONLY] ?: false,
            eraserRadiusPx = prefs[Keys.ERASER_RADIUS_PX] ?: 24f,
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
            showTabsBar = prefs[Keys.SHOW_TABS_BAR] ?: true,
            instantDictionaryEnabled = prefs[Keys.INSTANT_DICTIONARY] ?: true,
            autoShapeSnap = prefs[Keys.AUTO_SHAPE_SNAP] ?: true,
            showAlignmentGuides = prefs[Keys.SHOW_ALIGNMENT_GUIDES] ?: true,
            displayTheme = prefs[Keys.DISPLAY_THEME]?.let { runCatching { AppDisplayTheme.valueOf(it) }.getOrNull() }
                ?: AppDisplayTheme.SYSTEM,
            appLanguageTag = prefs[Keys.APP_LANGUAGE] ?: "system",
            toolbarItems = parsedToolbar,
            translationTargetLang = prefs[Keys.TRANSLATION_TARGET_LANG] ?: "es",
            aiBaseUrl = prefs[Keys.AI_BASE_URL] ?: "https://api.openai.com/v1",
            aiApiKey = prefs[Keys.AI_API_KEY] ?: "",
            aiModel = prefs[Keys.AI_MODEL] ?: "gpt-4o-mini",
            cloudSyncEnabled = prefs[Keys.CLOUD_SYNC_ENABLED] ?: false,
            cloudBackupEnabled = prefs[Keys.CLOUD_BACKUP_ENABLED] ?: false,
            cloudDriveAccount = prefs[Keys.CLOUD_DRIVE_ACCOUNT] ?: "",
            lastBackupTimestampMs = prefs[Keys.LAST_BACKUP_MS] ?: 0L,
            firstLaunchMs = prefs[Keys.FIRST_LAUNCH_MS] ?: 0L,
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

    suspend fun setDarkCanvasInversion(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.DARK_INVERSION] = enabled }
    }

    suspend fun setEraserMode(mode: EraserMode) {
        context.editorDataStore.edit { it[Keys.ERASER_MODE] = mode.name }
    }

    suspend fun setEraseHighlighterOnly(enabled: Boolean) {
        context.editorDataStore.edit { it[Keys.ERASE_HIGHLIGHTER_ONLY] = enabled }
    }

    suspend fun setEraserRadius(radiusPx: Float) {
        context.editorDataStore.edit { it[Keys.ERASER_RADIUS_PX] = radiusPx.coerceIn(8f, 96f) }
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

    suspend fun recordBackupTimestamp(ts: Long = System.currentTimeMillis()) {
        context.editorDataStore.edit { it[Keys.LAST_BACKUP_MS] = ts }
    }
}
