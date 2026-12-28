package com.fossnotes.core.database

import androidx.room.ColumnInfo
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Entity
import androidx.room.Index
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.PrimaryKey
import androidx.room.Query
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "note_contents")
data class NoteContentEntity(
    @PrimaryKey val noteId: String,
    val orderedPageIdsJson: String,
    val orderedLayerIdsJson: String,
    val activeLayerId: String,
    val savedPageIndex: Int = 0,
    val zoom: Float = 1f,
    val offsetX: Float = 0f,
    val offsetY: Float = 0f,
    val unboundedNote: Boolean = false,
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
)

@Entity(
    tableName = "pages",
    indices = [Index(value = ["note_id"])],
)
data class PageEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "note_id") val noteId: String,
    val paperSpecJson: String,
    val orientation: String,
    val paperThemeJson: String,
    val rotationDeg: Int = 0,
    val unbounded: Boolean = false,
    val bookmarked: Boolean = false,
    val thumbnailPath: String = "",
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
    val pdfPageIndex: Int = -1,
    val marginLeftPx: Float = 0f,
    val marginTopPx: Float = 0f,
    val marginRightPx: Float = 0f,
    val marginBottomPx: Float = 0f,
    val sourcePdfPath: String = "",
    val isInTrashBin: Boolean = false,
    val trashedAt: Long = 0L,
    val deletedFromIndex: Int = -1,
)

@Entity(
    tableName = "page_layers",
    indices = [Index(value = ["note_id"])],
)
data class PageLayerEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "note_id") val noteId: String,
    val name: String,
    val visible: Boolean = true,
    val sortOrder: Int = 0,
)

@Entity(
    tableName = "strokes",
    indices = [
        Index(value = ["page_id", "layer_id"]),
        Index(value = ["page_id", "left", "right", "top", "bottom"]),
    ],
)
data class StrokeEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "page_id") val pageId: String,
    @ColumnInfo(name = "layer_id") val layerId: String,
    val creationTimeMs: Long,
    val inkStrokeBlob: ByteArray,
    val left: Float,
    val top: Float,
    val right: Float,
    val bottom: Float,
    val localTransform: String? = null,
) {
    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is StrokeEntity) return false
        return id == other.id &&
            pageId == other.pageId &&
            layerId == other.layerId &&
            creationTimeMs == other.creationTimeMs &&
            inkStrokeBlob.contentEquals(other.inkStrokeBlob) &&
            left == other.left &&
            top == other.top &&
            right == other.right &&
            bottom == other.bottom &&
            localTransform == other.localTransform
    }

    override fun hashCode(): Int {
        var result = id.hashCode()
        result = 31 * result + pageId.hashCode()
        result = 31 * result + layerId.hashCode()
        result = 31 * result + creationTimeMs.hashCode()
        result = 31 * result + inkStrokeBlob.contentHashCode()
        result = 31 * result + left.hashCode()
        result = 31 * result + top.hashCode()
        result = 31 * result + right.hashCode()
        result = 31 * result + bottom.hashCode()
        result = 31 * result + (localTransform?.hashCode() ?: 0)
        return result
    }
}

@Entity(tableName = "text_boxes", indices = [Index(value = ["page_id"])])
data class TextBoxEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "page_id") val pageId: String,
    @ColumnInfo(name = "layer_id") val layerId: String,
    val text: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val fontFamily: String,
    val fontSizeSp: Float,
    val lineSpacingMult: Float,
    val isBold: Boolean,
    val isItalic: Boolean,
    val isUnderline: Boolean,
    val alignment: String,
    val textColorArgb: Int,
    val backgroundColorArgb: Int,
    val createdAt: Long,
    val modifiedAt: Long,
    val isLocked: Boolean = false,
    val attachmentFilePath: String = "",
    val attachmentMimeType: String = "",
    val zOrder: Long = 0L,
    val drawnOnDark: Boolean = false,
)

@Entity(tableName = "images", indices = [Index(value = ["page_id"])])
data class ImageEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "page_id") val pageId: String,
    @ColumnInfo(name = "layer_id") val layerId: String,
    val filePath: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val rotationDeg: Float,
    val isSticker: Boolean,
    val stickerEmoji: String,
    val isLocked: Boolean,
    val createdAt: Long,
    val flipHorizontal: Boolean = false,
    val flipVertical: Boolean = false,
    val naturalWidth: Float = 0f,
    val naturalHeight: Float = 0f,
    val opacity: Float = 1f,
    val lockAspectRatio: Boolean = true,
    val zOrder: Long = 0L,
)

@Entity(tableName = "shapes", indices = [Index(value = ["page_id"])])
data class ShapeEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "page_id") val pageId: String,
    @ColumnInfo(name = "layer_id") val layerId: String,
    val kind: String,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float,
    val strokeColorArgb: Int,
    val fillColorArgb: Int,
    val strokeWidth: Float,
    val isDashed: Boolean,
    val tapeRevealed: Boolean,
    val createdAt: Long,
    val lineStyle: String = "SOLID",
    val zOrder: Long = 0L,
    val drawnOnDark: Boolean = false,
)

@Entity(tableName = "tables", indices = [Index(value = ["page_id"])])
data class TableEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "page_id") val pageId: String,
    @ColumnInfo(name = "layer_id") val layerId: String,
    val x: Float,
    val y: Float,
    val width: Float,
    val height: Float,
    val rows: Int,
    val cols: Int,
    val cellsJson: String,
    val headerColorArgb: Int,
    val borderColorArgb: Int,
    val createdAt: Long,
    val textColorArgb: Int = 0xFF1A1C1E.toInt(),
    val fontSizeSp: Float = 14f,
    val fontFamily: String = "sans-serif",
    val isLocked: Boolean = false,
    val zOrder: Long = 0L,
    val drawnOnDark: Boolean = false,
)

@Entity(tableName = "quote_markups", indices = [Index(value = ["page_id"])])
data class QuoteMarkupEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "page_id") val pageId: String,
    val kind: String,
    val colorArgb: Int,
    val rectsJson: String,
    val quotedText: String,
    val noteComment: String,
    val createdAt: Long,
)

@Entity(
    tableName = "dual_links",
    indices = [Index(value = ["source_note_id"]), Index(value = ["target_note_id"]), Index(value = ["target_page_id"])],
)
data class DualLinkEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "source_note_id") val sourceNoteId: String,
    @ColumnInfo(name = "source_page_id") val sourcePageId: String,
    val sourceRectJson: String,
    @ColumnInfo(name = "target_note_id") val targetNoteId: String,
    @ColumnInfo(name = "target_page_id") val targetPageId: String,
    val targetX: Float,
    val targetY: Float,
    val targetWidth: Float,
    val targetHeight: Float,
    val snippetPath: String,
    val label: String,
    val createdAt: Long,
    val zOrder: Long = 0L,
)

@Entity(tableName = "outlines", indices = [Index(value = ["note_id"])])
data class OutlineEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "note_id") val noteId: String,
    @ColumnInfo(name = "page_id") val pageId: String,
    val title: String,
    val level: Int,
    val sortOrder: Int,
    val isAiGenerated: Boolean = false,
)

@Entity(tableName = "audio_attachments", indices = [Index(value = ["note_id"])])
data class AudioAttachmentEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "note_id") val noteId: String,
    @ColumnInfo(name = "page_id") val pageId: String,
    val title: String,
    val filePath: String,
    val durationMs: Long,
    val createdAt: Long,
)

@Entity(tableName = "audio_stroke_syncs", indices = [Index(value = ["audio_id"])])
data class AudioStrokeSyncEntity(
    @PrimaryKey val strokeId: String,
    @ColumnInfo(name = "audio_id") val audioId: String,
    val offsetMs: Long,
)

@Entity(tableName = "document_summaries")
data class DocumentSummaryEntity(
    @PrimaryKey val noteId: String,
    val overview: String,
    val keyPointsJson: String,
    val highlightsJson: String,
    val keyTermsJson: String,
    val generatedAt: Long,
)

@Entity(tableName = "ai_chat_messages", indices = [Index(value = ["note_id"])])
data class AiChatMessageEntity(
    @PrimaryKey val id: String,
    @ColumnInfo(name = "note_id") val noteId: String,
    val role: String,
    val content: String,
    val contextLabel: String = "",
    val createdAt: Long,
)

@Dao
interface NoteContentDao {
    @Query("SELECT * FROM note_contents WHERE noteId = :noteId")
    suspend fun getByNoteId(noteId: String): NoteContentEntity?

    @Query("SELECT * FROM note_contents WHERE noteId = :noteId")
    fun observeByNoteId(noteId: String): Flow<NoteContentEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(content: NoteContentEntity)

    @Query("UPDATE note_contents SET savedPageIndex = :savedPageIndex, zoom = :zoom, offsetX = :offsetX, offsetY = :offsetY WHERE noteId = :noteId")
    suspend fun updateViewport(noteId: String, savedPageIndex: Int, zoom: Float, offsetX: Float, offsetY: Float)

    @Query("UPDATE note_contents SET activeLayerId = :activeLayerId, modifiedAt = :modifiedAt WHERE noteId = :noteId")
    suspend fun updateActiveLayer(noteId: String, activeLayerId: String, modifiedAt: Long)

    @Query("UPDATE note_contents SET orderedPageIdsJson = :orderedPageIdsJson, savedPageIndex = :savedPageIndex, modifiedAt = :modifiedAt WHERE noteId = :noteId")
    suspend fun updateOrderedPageIds(noteId: String, orderedPageIdsJson: String, savedPageIndex: Int, modifiedAt: Long)

    @Query("UPDATE note_contents SET orderedLayerIdsJson = :orderedLayerIdsJson, activeLayerId = :activeLayerId, modifiedAt = :modifiedAt WHERE noteId = :noteId")
    suspend fun updateOrderedLayerIds(noteId: String, orderedLayerIdsJson: String, activeLayerId: String, modifiedAt: Long)

    @Query("DELETE FROM note_contents WHERE noteId = :noteId")
    suspend fun deleteByNoteId(noteId: String)
}

@Dao
interface PageDao {
    @Query("SELECT * FROM pages WHERE note_id = :noteId")
    suspend fun getByNoteId(noteId: String): List<PageEntity>

    @Query("SELECT * FROM pages WHERE note_id = :noteId AND isInTrashBin = 1 ORDER BY trashedAt DESC")
    fun observeTrashedByNoteId(noteId: String): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE note_id = :noteId AND isInTrashBin = 1 ORDER BY trashedAt DESC")
    suspend fun getTrashedByNoteId(noteId: String): List<PageEntity>

    @Query("SELECT * FROM pages WHERE isInTrashBin = 1 ORDER BY trashedAt DESC")
    fun observeAllTrashed(): Flow<List<PageEntity>>

    @Query("SELECT * FROM pages WHERE isInTrashBin = 1 ORDER BY trashedAt DESC")
    suspend fun getAllTrashed(): List<PageEntity>

    @Query("SELECT * FROM pages WHERE id = :pageId")
    suspend fun getById(pageId: String): PageEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(page: PageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(pages: List<PageEntity>)

    @Query("UPDATE pages SET isInTrashBin = :inTrash, trashedAt = :trashedAt, deletedFromIndex = :deletedFromIndex, modifiedAt = :modifiedAt WHERE id = :pageId")
    suspend fun setTrash(pageId: String, inTrash: Boolean, trashedAt: Long, deletedFromIndex: Int, modifiedAt: Long)

    @Query("DELETE FROM pages WHERE id = :pageId")
    suspend fun deleteById(pageId: String)

    @Query("DELETE FROM pages WHERE note_id = :noteId")
    suspend fun deleteByNoteId(noteId: String)
}

@Dao
interface PageLayerDao {
    @Query("SELECT * FROM page_layers WHERE note_id = :noteId ORDER BY sortOrder ASC")
    suspend fun getByNoteId(noteId: String): List<PageLayerEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(layer: PageLayerEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(layers: List<PageLayerEntity>)

    @Query("DELETE FROM page_layers WHERE id = :layerId")
    suspend fun deleteById(layerId: String)

    @Query("DELETE FROM page_layers WHERE note_id = :noteId")
    suspend fun deleteByNoteId(noteId: String)
}

@Dao
interface StrokeDao {
    @Query("SELECT * FROM strokes WHERE page_id = :pageId ORDER BY creationTimeMs ASC")
    suspend fun getByPageId(pageId: String): List<StrokeEntity>

    @Query("SELECT * FROM strokes WHERE page_id IN (:pageIds) ORDER BY creationTimeMs ASC")
    suspend fun getByPageIds(pageIds: List<String>): List<StrokeEntity>

    @Query(
        "SELECT * FROM strokes WHERE page_id = :pageId " +
            "AND right >= :left AND left <= :right AND bottom >= :top AND top <= :bottom " +
            "ORDER BY creationTimeMs ASC",
    )
    suspend fun getStrokesInBounds(
        pageId: String,
        left: Float,
        top: Float,
        right: Float,
        bottom: Float,
    ): List<StrokeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(stroke: StrokeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(strokes: List<StrokeEntity>)

    @Query("DELETE FROM strokes WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<String>)

    @Query("DELETE FROM strokes WHERE page_id = :pageId")
    suspend fun deleteByPageId(pageId: String)

    @Query("DELETE FROM strokes WHERE page_id = :pageId AND layer_id = :layerId")
    suspend fun deleteByLayer(pageId: String, layerId: String)
}

@Dao
interface RichElementDao {
    @Query("SELECT * FROM text_boxes WHERE page_id = :pageId ORDER BY createdAt ASC")
    suspend fun getTextBoxes(pageId: String): List<TextBoxEntity>

    @Query("SELECT * FROM text_boxes WHERE page_id IN (:pageIds) ORDER BY createdAt ASC")
    suspend fun getTextBoxesByPages(pageIds: List<String>): List<TextBoxEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTextBox(item: TextBoxEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTextBoxes(items: List<TextBoxEntity>)

    @Query("DELETE FROM text_boxes WHERE id = :id")
    suspend fun deleteTextBox(id: String)

    @Query("DELETE FROM text_boxes WHERE page_id = :pageId")
    suspend fun deleteTextBoxesByPage(pageId: String)

    @Query("DELETE FROM text_boxes WHERE page_id = :pageId AND layer_id = :layerId")
    suspend fun deleteTextBoxesByLayer(pageId: String, layerId: String)

    @Query("SELECT * FROM images WHERE page_id = :pageId ORDER BY createdAt ASC")
    suspend fun getImages(pageId: String): List<ImageEntity>

    @Query("SELECT * FROM images WHERE page_id IN (:pageIds) ORDER BY createdAt ASC")
    suspend fun getImagesByPages(pageIds: List<String>): List<ImageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImage(item: ImageEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertImages(items: List<ImageEntity>)

    @Query("DELETE FROM images WHERE id = :id")
    suspend fun deleteImage(id: String)

    @Query("DELETE FROM images WHERE page_id = :pageId")
    suspend fun deleteImagesByPage(pageId: String)

    @Query("DELETE FROM images WHERE page_id = :pageId AND layer_id = :layerId")
    suspend fun deleteImagesByLayer(pageId: String, layerId: String)

    @Query("SELECT * FROM shapes WHERE page_id = :pageId ORDER BY createdAt ASC")
    suspend fun getShapes(pageId: String): List<ShapeEntity>

    @Query("SELECT * FROM shapes WHERE page_id IN (:pageIds) ORDER BY createdAt ASC")
    suspend fun getShapesByPages(pageIds: List<String>): List<ShapeEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShape(item: ShapeEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertShapes(items: List<ShapeEntity>)

    @Query("DELETE FROM shapes WHERE id = :id")
    suspend fun deleteShape(id: String)

    @Query("DELETE FROM shapes WHERE page_id = :pageId")
    suspend fun deleteShapesByPage(pageId: String)

    @Query("DELETE FROM shapes WHERE page_id = :pageId AND layer_id = :layerId")
    suspend fun deleteShapesByLayer(pageId: String, layerId: String)

    @Query("SELECT * FROM tables WHERE page_id = :pageId ORDER BY createdAt ASC")
    suspend fun getTables(pageId: String): List<TableEntity>

    @Query("SELECT * FROM tables WHERE page_id IN (:pageIds) ORDER BY createdAt ASC")
    suspend fun getTablesByPages(pageIds: List<String>): List<TableEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTable(item: TableEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTables(items: List<TableEntity>)

    @Query("DELETE FROM tables WHERE id = :id")
    suspend fun deleteTable(id: String)

    @Query("DELETE FROM tables WHERE page_id = :pageId")
    suspend fun deleteTablesByPage(pageId: String)

    @Query("DELETE FROM tables WHERE page_id = :pageId AND layer_id = :layerId")
    suspend fun deleteTablesByLayer(pageId: String, layerId: String)

    @Query("SELECT * FROM quote_markups WHERE page_id = :pageId ORDER BY createdAt ASC")
    suspend fun getQuotes(pageId: String): List<QuoteMarkupEntity>

    @Query("SELECT * FROM quote_markups WHERE page_id IN (:pageIds) ORDER BY createdAt ASC")
    suspend fun getQuotesByPages(pageIds: List<String>): List<QuoteMarkupEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQuote(item: QuoteMarkupEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertQuotes(items: List<QuoteMarkupEntity>)

    @Query("DELETE FROM quote_markups WHERE id = :id")
    suspend fun deleteQuote(id: String)

    @Query("DELETE FROM quote_markups WHERE page_id = :pageId")
    suspend fun deleteQuotesByPage(pageId: String)

    @Query("SELECT * FROM dual_links WHERE target_page_id = :pageId ORDER BY createdAt ASC")
    suspend fun getDualLinksByTargetPage(pageId: String): List<DualLinkEntity>

    @Query("SELECT * FROM dual_links WHERE target_page_id IN (:pageIds) ORDER BY createdAt ASC")
    suspend fun getDualLinksByTargetPages(pageIds: List<String>): List<DualLinkEntity>

    @Query("SELECT * FROM dual_links WHERE source_note_id = :noteId OR target_note_id = :noteId ORDER BY createdAt DESC")
    suspend fun getDualLinksForNote(noteId: String): List<DualLinkEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDualLink(item: DualLinkEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertDualLinks(items: List<DualLinkEntity>)

    @Query("DELETE FROM dual_links WHERE id = :id")
    suspend fun deleteDualLink(id: String)

    @Query("DELETE FROM dual_links WHERE target_page_id = :pageId OR source_page_id = :pageId")
    suspend fun deleteDualLinksByPage(pageId: String)

    @Query("DELETE FROM dual_links WHERE target_page_id = :pageId")
    suspend fun deleteDualLinksByTargetPage(pageId: String)

    @Query("DELETE FROM dual_links WHERE source_note_id = :noteId OR target_note_id = :noteId")
    suspend fun deleteDualLinksByNote(noteId: String)
}

@Dao
interface OutlineDao {
    @Query("SELECT * FROM outlines WHERE note_id = :noteId ORDER BY sortOrder ASC")
    suspend fun getByNoteId(noteId: String): List<OutlineEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: OutlineEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entries: List<OutlineEntity>)

    @Query("DELETE FROM outlines WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM outlines WHERE note_id = :noteId")
    suspend fun deleteByNoteId(noteId: String)

    @Query("DELETE FROM outlines WHERE page_id = :pageId")
    suspend fun deleteByPageId(pageId: String)
}

@Dao
interface AudioDao {
    @Query("SELECT * FROM audio_attachments WHERE note_id = :noteId ORDER BY createdAt DESC")
    suspend fun getByNoteId(noteId: String): List<AudioAttachmentEntity>

    @Query("SELECT * FROM audio_attachments WHERE page_id = :pageId")
    suspend fun getByPageId(pageId: String): List<AudioAttachmentEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(audio: AudioAttachmentEntity)

    @Query("UPDATE audio_attachments SET title = :title WHERE id = :id")
    suspend fun updateTitle(id: String, title: String)

    @Query("UPDATE audio_attachments SET durationMs = :durationMs WHERE id = :id")
    suspend fun updateDuration(id: String, durationMs: Long)

    @Query("DELETE FROM audio_attachments WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM audio_attachments WHERE page_id = :pageId")
    suspend fun deleteByPageId(pageId: String)

    @Query("DELETE FROM audio_attachments WHERE note_id = :noteId")
    suspend fun deleteByNoteId(noteId: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertSync(sync: AudioStrokeSyncEntity)

    @Query("SELECT * FROM audio_stroke_syncs WHERE strokeId = :strokeId")
    suspend fun getSyncForStroke(strokeId: String): AudioStrokeSyncEntity?

    @Query("SELECT * FROM audio_stroke_syncs WHERE audio_id = :audioId ORDER BY offsetMs ASC")
    suspend fun getSyncsForAudio(audioId: String): List<AudioStrokeSyncEntity>

    @Query("DELETE FROM audio_stroke_syncs WHERE audio_id = :audioId")
    suspend fun deleteSyncsForAudio(audioId: String)

    @Query("DELETE FROM audio_stroke_syncs WHERE audio_id IN (SELECT id FROM audio_attachments WHERE note_id = :noteId)")
    suspend fun deleteSyncsByNote(noteId: String)

    @Query("DELETE FROM audio_stroke_syncs WHERE audio_id IN (SELECT id FROM audio_attachments WHERE page_id = :pageId)")
    suspend fun deleteSyncsByPage(pageId: String)
}

@Dao
interface DocumentSummaryDao {
    @Query("SELECT * FROM document_summaries WHERE noteId = :noteId")
    suspend fun getByNoteId(noteId: String): DocumentSummaryEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(summary: DocumentSummaryEntity)

    @Query("DELETE FROM document_summaries WHERE noteId = :noteId")
    suspend fun deleteByNoteId(noteId: String)
}

@Dao
interface AiChatDao {
    @Query("SELECT * FROM ai_chat_messages WHERE note_id = :noteId ORDER BY createdAt ASC")
    fun observeByNoteId(noteId: String): Flow<List<AiChatMessageEntity>>

    @Query("SELECT * FROM ai_chat_messages WHERE note_id = :noteId ORDER BY createdAt ASC")
    suspend fun getByNoteId(noteId: String): List<AiChatMessageEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(message: AiChatMessageEntity)

    @Query("DELETE FROM ai_chat_messages WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM ai_chat_messages WHERE note_id = :noteId")
    suspend fun deleteByNoteId(noteId: String)
}

@Database(
    entities = [
        NoteContentEntity::class,
        PageEntity::class,
        PageLayerEntity::class,
        StrokeEntity::class,
        TextBoxEntity::class,
        ImageEntity::class,
        ShapeEntity::class,
        TableEntity::class,
        QuoteMarkupEntity::class,
        DualLinkEntity::class,
        OutlineEntity::class,
        AudioAttachmentEntity::class,
        AudioStrokeSyncEntity::class,
        DocumentSummaryEntity::class,
        AiChatMessageEntity::class,
    ],
    version = 6,
    exportSchema = false,
)
abstract class ContentDatabase : RoomDatabase() {
    abstract fun noteContentDao(): NoteContentDao
    abstract fun pageDao(): PageDao
    abstract fun pageLayerDao(): PageLayerDao
    abstract fun strokeDao(): StrokeDao
    abstract fun richElementDao(): RichElementDao
    abstract fun outlineDao(): OutlineDao
    abstract fun audioDao(): AudioDao
    abstract fun documentSummaryDao(): DocumentSummaryDao
    abstract fun aiChatDao(): AiChatDao

    companion object {
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `pages` ADD COLUMN `sourcePdfPath` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `pages` ADD COLUMN `isInTrashBin` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `pages` ADD COLUMN `trashedAt` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `pages` ADD COLUMN `deletedFromIndex` INTEGER NOT NULL DEFAULT -1")

                db.execSQL("ALTER TABLE `text_boxes` ADD COLUMN `attachmentFilePath` TEXT NOT NULL DEFAULT ''")
                db.execSQL("ALTER TABLE `text_boxes` ADD COLUMN `attachmentMimeType` TEXT NOT NULL DEFAULT ''")

                db.execSQL("ALTER TABLE `images` ADD COLUMN `flipHorizontal` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `images` ADD COLUMN `flipVertical` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `images` ADD COLUMN `naturalWidth` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `images` ADD COLUMN `naturalHeight` REAL NOT NULL DEFAULT 0.0")
                db.execSQL("ALTER TABLE `images` ADD COLUMN `opacity` REAL NOT NULL DEFAULT 1.0")
                db.execSQL("ALTER TABLE `images` ADD COLUMN `lockAspectRatio` INTEGER NOT NULL DEFAULT 1")

                db.execSQL("ALTER TABLE `outlines` ADD COLUMN `isAiGenerated` INTEGER NOT NULL DEFAULT 0")
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `tables` ADD COLUMN `fontFamily` TEXT NOT NULL DEFAULT 'sans-serif'")
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `ai_chat_messages` (" +
                        "`id` TEXT NOT NULL, " +
                        "`note_id` TEXT NOT NULL, " +
                        "`role` TEXT NOT NULL, " +
                        "`content` TEXT NOT NULL, " +
                        "`contextLabel` TEXT NOT NULL DEFAULT '', " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_ai_chat_messages_note_id` ON `ai_chat_messages` (`note_id`)")
            }
        }

        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL("ALTER TABLE `text_boxes` ADD COLUMN `zOrder` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `text_boxes` ADD COLUMN `drawnOnDark` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `images` ADD COLUMN `zOrder` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `shapes` ADD COLUMN `zOrder` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `shapes` ADD COLUMN `drawnOnDark` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `tables` ADD COLUMN `zOrder` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `tables` ADD COLUMN `drawnOnDark` INTEGER NOT NULL DEFAULT 0")
                db.execSQL("ALTER TABLE `dual_links` ADD COLUMN `zOrder` INTEGER NOT NULL DEFAULT 0")
            }
        }
    }
}
