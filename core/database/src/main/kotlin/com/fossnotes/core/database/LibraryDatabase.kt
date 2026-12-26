package com.fossnotes.core.database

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

@Entity(tableName = "folders")
data class FolderEntity(
    @PrimaryKey val id: String,
    val title: String,
    val parentId: String? = null,
    val isFavorite: Boolean = false,
    val isInTrashBin: Boolean = false,
    val coverColorArgb: Int = 0xFF4A78C2.toInt(),
    val sortKey: Long = 0L,
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
)

@Entity(tableName = "note_metas")
data class NoteMetaEntity(
    @PrimaryKey val id: String,
    val title: String,
    val parentFolderId: String? = null,
    val isFavorite: Boolean = false,
    val isInTrashBin: Boolean = false,
    val thumbnailPath: String = "",
    val totalPagesCount: Int = 1,
    val unboundedNote: Boolean = false,
    val createdAt: Long = 0L,
    val modifiedAt: Long = 0L,
    val lastOpenedAt: Long = 0L,
    val isPdfDocument: Boolean = false,
    val pdfFilePath: String = "",
    val isLocked: Boolean = false,
)

@Entity(tableName = "labels")
data class LabelEntity(
    @PrimaryKey val id: String,
    val name: String,
    val colorArgb: Int = 0xFF4A78C2.toInt(),
    val createdAt: Long = 0L,
)

@Entity(
    tableName = "note_label_cross_ref",
    primaryKeys = ["noteId", "labelId"],
    indices = [Index(value = ["labelId"])],
)
data class NoteLabelCrossRef(
    val noteId: String,
    val labelId: String,
)

@Entity(tableName = "pen_presets")
data class PenPresetEntity(
    @PrimaryKey val id: String,
    val toolKind: String,
    val colorIndex: Int = 0,
    val widthIndex: Int = 1,
    val colorsJson: String,
    val widthsJson: String,
    val customColorArgb: Int? = null,
    val isSelected: Boolean = false,
    val sortOrder: Int = 0,
)

@Entity(tableName = "custom_stickers")
data class CustomStickerEntity(
    @PrimaryKey val id: String,
    val name: String,
    val filePath: String,
    val createdAt: Long = 0L,
)

@Entity(tableName = "favorite_brushes")
data class FavoriteBrushEntity(
    @PrimaryKey val id: String,
    val toolKind: String,
    val colorArgb: Int,
    val strokeWidth: Float,
    val lineStyle: String = "SOLID",
    val label: String = "",
    val createdAt: Long = 0L,
)

@Dao
interface FolderDao {
    @Query("SELECT * FROM folders WHERE isInTrashBin = 0 AND ((:parentId IS NULL AND parentId IS NULL) OR parentId = :parentId) ORDER BY sortKey ASC, title COLLATE NOCASE ASC")
    fun observeChildren(parentId: String?): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE parentId = :parentId")
    suspend fun getChildrenOnce(parentId: String): List<FolderEntity>

    @Query("SELECT * FROM folders WHERE isInTrashBin = 0 ORDER BY title COLLATE NOCASE ASC")
    fun observeAllActive(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE isInTrashBin = 1 ORDER BY modifiedAt DESC")
    fun observeTrash(): Flow<List<FolderEntity>>

    @Query("SELECT * FROM folders WHERE id = :id")
    suspend fun getById(id: String): FolderEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(folder: FolderEntity)

    @Query("UPDATE folders SET title = :title, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun rename(id: String, title: String, modifiedAt: Long)

    @Query("UPDATE folders SET isFavorite = :favorite, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean, modifiedAt: Long)

    @Query("UPDATE folders SET isInTrashBin = :inTrash, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun setTrash(id: String, inTrash: Boolean, modifiedAt: Long)

    @Query("DELETE FROM folders WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("SELECT id FROM folders WHERE isInTrashBin = 1")
    suspend fun getTrashIds(): List<String>

    @Query("UPDATE folders SET parentId = :newParentId, modifiedAt = :modifiedAt WHERE parentId = :oldParentId")
    suspend fun reparentChildren(oldParentId: String, newParentId: String?, modifiedAt: Long)

    @Query("DELETE FROM folders WHERE isInTrashBin = 1")
    suspend fun emptyTrash()
}

@Dao
interface NoteMetaDao {
    @Query("SELECT * FROM note_metas WHERE isInTrashBin = 0 AND ((:parentFolderId IS NULL AND parentFolderId IS NULL) OR parentFolderId = :parentFolderId) ORDER BY modifiedAt DESC")
    fun observeInFolder(parentFolderId: String?): Flow<List<NoteMetaEntity>>

    @Query("SELECT * FROM note_metas WHERE parentFolderId = :parentFolderId")
    suspend fun getInFolderOnce(parentFolderId: String): List<NoteMetaEntity>

    @Query("SELECT * FROM note_metas WHERE isInTrashBin = 0 ORDER BY modifiedAt DESC")
    fun observeAllActive(): Flow<List<NoteMetaEntity>>

    @Query("SELECT * FROM note_metas WHERE isInTrashBin = 0 ORDER BY modifiedAt DESC")
    suspend fun getAllActive(): List<NoteMetaEntity>

    @Query("SELECT * FROM note_metas WHERE isInTrashBin = 0 AND isFavorite = 1 ORDER BY modifiedAt DESC")
    fun observeFavorites(): Flow<List<NoteMetaEntity>>

    @Query("SELECT * FROM note_metas WHERE isInTrashBin = 0 ORDER BY lastOpenedAt DESC, modifiedAt DESC LIMIT 50")
    fun observeRecent(): Flow<List<NoteMetaEntity>>

    @Query("SELECT * FROM note_metas WHERE isInTrashBin = 1 ORDER BY modifiedAt DESC")
    fun observeTrash(): Flow<List<NoteMetaEntity>>

    @Query("SELECT * FROM note_metas WHERE isInTrashBin = 0 AND title LIKE '%' || :query || '%' ESCAPE '\\' ORDER BY modifiedAt DESC")
    fun searchByTitle(query: String): Flow<List<NoteMetaEntity>>

    @Query(
        "SELECT DISTINCT n.* FROM note_metas n " +
            "INNER JOIN note_label_cross_ref r ON n.id = r.noteId " +
            "WHERE n.isInTrashBin = 0 ORDER BY n.modifiedAt DESC",
    )
    fun observeAllLabeled(): Flow<List<NoteMetaEntity>>

    @Query(
        "SELECT n.* FROM note_metas n " +
            "INNER JOIN note_label_cross_ref r ON n.id = r.noteId " +
            "WHERE n.isInTrashBin = 0 AND r.labelId = :labelId ORDER BY n.modifiedAt DESC",
    )
    fun observeByLabel(labelId: String): Flow<List<NoteMetaEntity>>

    @Query("SELECT COUNT(*) FROM note_metas WHERE isInTrashBin = 0")
    fun observeActiveCount(): Flow<Int>

    @Query("SELECT * FROM note_metas WHERE id = :id")
    suspend fun getById(id: String): NoteMetaEntity?

    @Query("SELECT * FROM note_metas WHERE id = :id")
    fun observeById(id: String): Flow<NoteMetaEntity?>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(note: NoteMetaEntity)

    @Query("UPDATE note_metas SET title = :title, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun rename(id: String, title: String, modifiedAt: Long)

    @Query("UPDATE note_metas SET parentFolderId = :folderId, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun moveToFolder(id: String, folderId: String?, modifiedAt: Long)

    @Query("UPDATE note_metas SET isFavorite = :favorite, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun setFavorite(id: String, favorite: Boolean, modifiedAt: Long)

    @Query("UPDATE note_metas SET isLocked = :locked, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun setLocked(id: String, locked: Boolean, modifiedAt: Long)

    @Query("UPDATE note_metas SET isInTrashBin = :inTrash, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun setTrash(id: String, inTrash: Boolean, modifiedAt: Long)

    @Query("UPDATE note_metas SET totalPagesCount = :count, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun updatePageCount(id: String, count: Int, modifiedAt: Long)

    @Query("UPDATE note_metas SET thumbnailPath = :path, modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun updateThumbnail(id: String, path: String, modifiedAt: Long)

    @Query("UPDATE note_metas SET lastOpenedAt = :ts WHERE id = :id")
    suspend fun markOpened(id: String, ts: Long)

    @Query("UPDATE note_metas SET modifiedAt = :modifiedAt WHERE id = :id")
    suspend fun touchModified(id: String, modifiedAt: Long)

    @Query("DELETE FROM note_metas WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM note_metas WHERE isInTrashBin = 1")
    suspend fun emptyTrash()

    @Query("SELECT id FROM note_metas WHERE isInTrashBin = 1")
    suspend fun getTrashIds(): List<String>

    @Query("UPDATE note_metas SET parentFolderId = :newFolderId, modifiedAt = :modifiedAt WHERE parentFolderId = :oldFolderId")
    suspend fun reparentNotesFromFolder(oldFolderId: String, newFolderId: String?, modifiedAt: Long)
}

@Dao
interface LabelDao {
    @Query("SELECT * FROM labels ORDER BY name COLLATE NOCASE ASC")
    fun observeAll(): Flow<List<LabelEntity>>

    @Query("SELECT * FROM labels ORDER BY name COLLATE NOCASE ASC")
    suspend fun getAll(): List<LabelEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(label: LabelEntity)

    @Query("DELETE FROM labels WHERE id = :id")
    suspend fun deleteById(id: String)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun attachLabel(ref: NoteLabelCrossRef)

    @Query("DELETE FROM note_label_cross_ref WHERE noteId = :noteId AND labelId = :labelId")
    suspend fun detachLabel(noteId: String, labelId: String)

    @Query("DELETE FROM note_label_cross_ref WHERE noteId = :noteId")
    suspend fun clearLabelsForNote(noteId: String)

    @Query("DELETE FROM note_label_cross_ref WHERE labelId = :labelId")
    suspend fun clearRefsForLabel(labelId: String)

    @Query("SELECT labelId FROM note_label_cross_ref WHERE noteId = :noteId")
    suspend fun getLabelIdsForNote(noteId: String): List<String>

    @Query("SELECT * FROM note_label_cross_ref")
    fun observeAllCrossRefs(): Flow<List<NoteLabelCrossRef>>
}

@Dao
interface PenPresetDao {
    @Query("SELECT * FROM pen_presets ORDER BY sortOrder ASC")
    fun observeAll(): Flow<List<PenPresetEntity>>

    @Query("SELECT * FROM pen_presets ORDER BY sortOrder ASC")
    suspend fun getAll(): List<PenPresetEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(presets: List<PenPresetEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(preset: PenPresetEntity)
}

@Dao
interface CustomStickerDao {
    @Query("SELECT * FROM custom_stickers ORDER BY createdAt DESC")
    fun observeAll(): Flow<List<CustomStickerEntity>>

    @Query("SELECT * FROM custom_stickers ORDER BY createdAt DESC")
    suspend fun getAll(): List<CustomStickerEntity>

    @Query("SELECT * FROM custom_stickers WHERE id = :id")
    suspend fun getById(id: String): CustomStickerEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(sticker: CustomStickerEntity)

    @Query("UPDATE custom_stickers SET name = :name WHERE id = :id")
    suspend fun rename(id: String, name: String)

    @Query("DELETE FROM custom_stickers WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface FavoriteBrushDao {
    @Query("SELECT * FROM favorite_brushes ORDER BY createdAt ASC")
    fun observeAll(): Flow<List<FavoriteBrushEntity>>

    @Query("SELECT * FROM favorite_brushes ORDER BY createdAt ASC")
    suspend fun getAll(): List<FavoriteBrushEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(brush: FavoriteBrushEntity)

    @Query("DELETE FROM favorite_brushes WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Database(
    entities = [
        FolderEntity::class,
        NoteMetaEntity::class,
        LabelEntity::class,
        NoteLabelCrossRef::class,
        PenPresetEntity::class,
        CustomStickerEntity::class,
        FavoriteBrushEntity::class,
    ],
    version = 3,
    exportSchema = false,
)
abstract class LibraryDatabase : RoomDatabase() {
    abstract fun folderDao(): FolderDao
    abstract fun noteMetaDao(): NoteMetaDao
    abstract fun labelDao(): LabelDao
    abstract fun penPresetDao(): PenPresetDao
    abstract fun customStickerDao(): CustomStickerDao
    abstract fun favoriteBrushDao(): FavoriteBrushDao

    companion object {
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `custom_stickers` (" +
                        "`id` TEXT NOT NULL, " +
                        "`name` TEXT NOT NULL, " +
                        "`filePath` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `favorite_brushes` (" +
                        "`id` TEXT NOT NULL, " +
                        "`toolKind` TEXT NOT NULL, " +
                        "`colorArgb` INTEGER NOT NULL, " +
                        "`strokeWidth` REAL NOT NULL, " +
                        "`lineStyle` TEXT NOT NULL, " +
                        "`label` TEXT NOT NULL, " +
                        "`createdAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`id`))",
                )
            }
        }
    }
}
