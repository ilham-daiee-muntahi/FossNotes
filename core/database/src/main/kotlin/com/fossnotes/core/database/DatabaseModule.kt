package com.fossnotes.core.database

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object DatabaseModule {

    @Provides
    @Singleton
    fun provideLibraryDatabase(@ApplicationContext context: Context): LibraryDatabase =
        Room.databaseBuilder(context, LibraryDatabase::class.java, "fossnotes_library.db")
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(LibraryDatabase.MIGRATION_2_3)
            .fallbackToDestructiveMigrationFrom(1)
            .build()

    @Provides
    @Singleton
    fun provideContentDatabase(@ApplicationContext context: Context): ContentDatabase =
        Room.databaseBuilder(context, ContentDatabase::class.java, "fossnotes_content.db")
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(
                ContentDatabase.MIGRATION_3_4,
                ContentDatabase.MIGRATION_4_5,
                ContentDatabase.MIGRATION_5_6,
            )
            .fallbackToDestructiveMigrationFrom(1, 2)
            .build()

    @Provides
    fun provideFolderDao(db: LibraryDatabase): FolderDao = db.folderDao()

    @Provides
    fun provideNoteMetaDao(db: LibraryDatabase): NoteMetaDao = db.noteMetaDao()

    @Provides
    fun provideLabelDao(db: LibraryDatabase): LabelDao = db.labelDao()

    @Provides
    fun providePenPresetDao(db: LibraryDatabase): PenPresetDao = db.penPresetDao()

    @Provides
    fun provideCustomStickerDao(db: LibraryDatabase): CustomStickerDao = db.customStickerDao()

    @Provides
    fun provideFavoriteBrushDao(db: LibraryDatabase): FavoriteBrushDao = db.favoriteBrushDao()

    @Provides
    fun provideNoteContentDao(db: ContentDatabase): NoteContentDao = db.noteContentDao()

    @Provides
    fun providePageDao(db: ContentDatabase): PageDao = db.pageDao()

    @Provides
    fun providePageLayerDao(db: ContentDatabase): PageLayerDao = db.pageLayerDao()

    @Provides
    fun provideStrokeDao(db: ContentDatabase): StrokeDao = db.strokeDao()

    @Provides
    fun provideRichElementDao(db: ContentDatabase): RichElementDao = db.richElementDao()

    @Provides
    fun provideOutlineDao(db: ContentDatabase): OutlineDao = db.outlineDao()

    @Provides
    fun provideAudioDao(db: ContentDatabase): AudioDao = db.audioDao()

    @Provides
    fun provideDocumentSummaryDao(db: ContentDatabase): DocumentSummaryDao = db.documentSummaryDao()

    @Provides
    fun provideAiChatDao(db: ContentDatabase): AiChatDao = db.aiChatDao()
}
