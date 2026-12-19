package com.lnreader.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

@Database(
    entities = [
        NovelEntity::class,
        ChapterEntity::class,
        CategoryEntity::class,
        NovelCategoryEntity::class,
        RepositoryEntity::class,
        ChapterTranslationEntity::class,
        PronunciationRuleEntity::class,
        DownloadQueueEntity::class
    ],
    version = 2,
    exportSchema = false
)
abstract class AppDatabase : RoomDatabase() {
    abstract fun novelDao(): NovelDao
    abstract fun chapterDao(): ChapterDao
    abstract fun categoryDao(): CategoryDao
    abstract fun repositoryDao(): RepositoryDao
    abstract fun translationDao(): TranslationDao
    abstract fun pronunciationDao(): PronunciationDao
    abstract fun downloadQueueDao(): DownloadQueueDao

    companion object {
        const val DEFAULT_CATEGORY_ID = 1L
        const val LOCAL_CATEGORY_ID = 2L
        const val DEFAULT_REPO_URL =
            "https://raw.githubusercontent.com/LNReader/lnreader-plugins/plugins/v3.0.0/.dist/plugins.min.json"

        private val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `ChapterTranslation` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `chapterId` INTEGER NOT NULL,
                        `novelId` INTEGER NOT NULL,
                        `targetLanguage` TEXT NOT NULL,
                        `translatedTitle` TEXT NOT NULL,
                        `translatedContent` TEXT NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_ChapterTranslation_chapterId_targetLanguage` ON `ChapterTranslation` (`chapterId`, `targetLanguage`)"
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_ChapterTranslation_novelId` ON `ChapterTranslation` (`novelId`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `PronunciationRule` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `pattern` TEXT NOT NULL,
                        `replacement` TEXT NOT NULL,
                        `wholeWord` INTEGER NOT NULL,
                        `caseSensitive` INTEGER NOT NULL,
                        `enabled` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE INDEX IF NOT EXISTS `index_PronunciationRule_pattern` ON `PronunciationRule` (`pattern`)"
                )
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `DownloadQueue` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `novelId` INTEGER NOT NULL,
                        `novelName` TEXT NOT NULL,
                        `novelCover` TEXT,
                        `status` TEXT NOT NULL,
                        `completedChapters` INTEGER NOT NULL,
                        `totalChapters` INTEGER NOT NULL,
                        `skippedChapters` INTEGER NOT NULL,
                        `errorMessage` TEXT,
                        `challengedUrl` TEXT,
                        `autoExportAfter` INTEGER NOT NULL,
                        `unreadOnly` INTEGER NOT NULL,
                        `updatedAt` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL(
                    "CREATE UNIQUE INDEX IF NOT EXISTS `index_DownloadQueue_novelId` ON `DownloadQueue` (`novelId`)"
                )
            }
        }

        @Volatile
        private var INSTANCE: AppDatabase? = null

        fun getInstance(context: Context): AppDatabase {
            return INSTANCE ?: synchronized(this) {
                val instance = Room.databaseBuilder(
                    context.applicationContext,
                    AppDatabase::class.java,
                    "lnreader.db"
                )
                    .addMigrations(MIGRATION_1_2)
                    .addCallback(object : Callback() {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            super.onCreate(db)
                            db.execSQL(
                                "INSERT OR IGNORE INTO Category (id, name, sort) VALUES (1, 'Default', 1), (2, 'Local', 2)"
                            )
                            db.execSQL(
                                "INSERT OR IGNORE INTO Repository (url, enabled) VALUES ('$DEFAULT_REPO_URL', 1)"
                            )
                        }

                        override fun onOpen(db: SupportSQLiteDatabase) {
                            super.onOpen(db)
                            CoroutineScope(Dispatchers.IO).launch {
                                db.execSQL(
                                    "INSERT OR IGNORE INTO Category (id, name, sort) VALUES (1, 'Default', 1), (2, 'Local', 2)"
                                )
                            }
                        }
                    })
                    .fallbackToDestructiveMigration(dropAllTables = true)
                    .build()
                INSTANCE = instance
                instance
            }
        }
    }
}

