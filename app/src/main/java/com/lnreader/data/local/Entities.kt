package com.lnreader.data.local

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "Novel",
    indices = [
        Index(value = ["path", "pluginId"], unique = true),
        Index(value = ["pluginId", "path", "id", "inLibrary"])
    ]
)
data class NovelEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val path: String,
    val pluginId: String,
    val name: String,
    val cover: String? = null,
    val summary: String? = null,
    val author: String? = null,
    val artist: String? = null,
    val status: String = "Unknown",
    val genres: String? = null,
    val inLibrary: Boolean = false,
    val isLocal: Boolean = false,
    val totalPages: Int = 0,
    val chaptersDownloaded: Int = 0,
    val chaptersUnread: Int = 0,
    val totalChapters: Int = 0,
    val lastReadAt: String? = null,
    val lastUpdatedAt: String? = null,
    val fetchInterval: Int = 0,
    val nextUpdate: String? = null
)

@Entity(
    tableName = "Chapter",
    indices = [
        Index(value = ["novelId", "path"], unique = true),
        Index(value = ["novelId", "position", "page", "id"]),
        Index(value = ["novelId", "unread"]),
        Index(value = ["novelId", "readTime"]),
        Index(value = ["novelId", "updatedTime"])
    ]
)
data class ChapterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val novelId: Long,
    val path: String,
    val name: String,
    val releaseTime: String? = null,
    val bookmark: Boolean = false,
    val unread: Boolean = true,
    val readTime: String? = null,
    val isDownloaded: Boolean = false,
    val updatedTime: String? = null,
    val chapterNumber: Double? = null,
    val page: String = "1",
    val position: Int = 0,
    val progress: Int? = null,
    val scanlator: String? = null,
    val timeSpent: Long = 0,
    val content: String? = null
)

@Entity(
    tableName = "Category",
    indices = [
        Index(value = ["name"], unique = true),
        Index(value = ["sort"])
    ]
)
data class CategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val sort: Int = 0
)

@Entity(
    tableName = "NovelCategory",
    indices = [
        Index(value = ["novelId", "categoryId"], unique = true)
    ]
)
data class NovelCategoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val novelId: Long,
    val categoryId: Long,
    val pinned: Boolean = false
)

@Entity(
    tableName = "Repository",
    indices = [
        Index(value = ["url"], unique = true)
    ]
)
data class RepositoryEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val url: String,
    val enabled: Boolean = true
)

data class HistoryItem(
    val chapterId: Long,
    val novelId: Long,
    val novelName: String,
    val novelPath: String,
    val novelCover: String?,
    val pluginId: String,
    val chapterName: String,
    val chapterNumber: Double?,
    val readTime: String,
    val progress: Int?,
    val inLibrary: Boolean
)

data class UpdateItem(
    val chapterId: Long,
    val novelId: Long,
    val novelName: String,
    val novelPath: String,
    val novelCover: String?,
    val pluginId: String,
    val chapterName: String,
    val releaseTime: String?,
    val updatedTime: String,
    val isDownloaded: Boolean,
    val unread: Boolean,
    val bookmark: Boolean
)

data class DownloadedChapterItem(
    val chapterId: Long,
    val novelId: Long,
    val novelName: String,
    val novelCover: String?,
    val chapterName: String,
    val sizeBytes: Long
)

data class CategoryWithCount(
    val id: Long,
    val name: String,
    val sort: Int,
    val novelCount: Int
)

data class NovelTimeStat(
    val id: Long,
    val name: String,
    val cover: String?,
    val pluginId: String,
    val timeSpent: Long
)

@Entity(
    tableName = "ChapterTranslation",
    indices = [
        Index(value = ["chapterId", "targetLanguage"], unique = true),
        Index(value = ["novelId"])
    ]
)
data class ChapterTranslationEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val chapterId: Long,
    val novelId: Long,
    val targetLanguage: String,
    val translatedTitle: String,
    val translatedContent: String,
    val updatedAt: Long
)

@Entity(
    tableName = "PronunciationRule",
    indices = [
        Index(value = ["pattern"])
    ]
)
data class PronunciationRuleEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val pattern: String,
    val replacement: String,
    val wholeWord: Boolean = true,
    val caseSensitive: Boolean = false,
    val enabled: Boolean = true
)

@Entity(
    tableName = "DownloadQueue",
    indices = [
        Index(value = ["novelId"], unique = true)
    ]
)
data class DownloadQueueEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val novelId: Long,
    val novelName: String,
    val novelCover: String? = null,
    val status: String = "QUEUED",
    val completedChapters: Int = 0,
    val totalChapters: Int = 0,
    val skippedChapters: Int = 0,
    val errorMessage: String? = null,
    val challengedUrl: String? = null,
    val autoExportAfter: Boolean = false,
    val unreadOnly: Boolean = true,
    val updatedAt: Long = System.currentTimeMillis()
)

