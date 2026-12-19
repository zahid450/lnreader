package com.lnreader.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface NovelDao {
    @Query("SELECT * FROM Novel WHERE inLibrary = 1 ORDER BY name COLLATE NOCASE ASC")
    fun observeLibraryNovels(): Flow<List<NovelEntity>>

    @Query("SELECT * FROM Novel WHERE id = :id LIMIT 1")
    fun observeNovelById(id: Long): Flow<NovelEntity?>

    @Query("SELECT * FROM Novel WHERE id = :id LIMIT 1")
    suspend fun getNovelById(id: Long): NovelEntity?

    @Query("SELECT * FROM Novel WHERE pluginId = :pluginId AND path = :path LIMIT 1")
    suspend fun getNovelByPath(pluginId: String, path: String): NovelEntity?

    @Query("SELECT * FROM Novel WHERE inLibrary = 1 ORDER BY name COLLATE NOCASE ASC")
    suspend fun getLibraryNovelsList(): List<NovelEntity>

    @Query("SELECT * FROM Novel WHERE id IN (:ids)")
    suspend fun getNovelsByIds(ids: List<Long>): List<NovelEntity>

    @Query("SELECT * FROM Novel ORDER BY lastUpdatedAt DESC LIMIT 60")
    suspend fun getAllKnownNovels(): List<NovelEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertNovelIgnore(novel: NovelEntity): Long

    @Update
    suspend fun updateNovel(novel: NovelEntity)

    @Query("UPDATE Novel SET inLibrary = :inLibrary WHERE id = :novelId")
    suspend fun setInLibrary(novelId: Long, inLibrary: Boolean)

    @Query(
        """
        UPDATE Novel SET
            totalChapters = (SELECT COUNT(*) FROM Chapter WHERE novelId = :novelId),
            chaptersUnread = (SELECT COUNT(*) FROM Chapter WHERE novelId = :novelId AND unread = 1),
            chaptersDownloaded = (SELECT COUNT(*) FROM Chapter WHERE novelId = :novelId AND isDownloaded = 1),
            lastReadAt = (SELECT MAX(readTime) FROM Chapter WHERE novelId = :novelId)
        WHERE id = :novelId
        """
    )
    suspend fun refreshNovelStats(novelId: Long)

    @Query("DELETE FROM Novel WHERE id = :novelId")
    suspend fun deleteNovel(novelId: Long)

    @Query(
        """
        SELECT COUNT(*) FROM Novel WHERE inLibrary = 1
        """
    )
    fun observeLibraryCount(): Flow<Int>

    @Query(
        """
        SELECT COUNT(DISTINCT pluginId) FROM Novel WHERE inLibrary = 1
        """
    )
    fun observeSourcesCount(): Flow<Int>

    @Query(
        """
        SELECT n.id, n.name, n.cover, n.pluginId, SUM(c.timeSpent) AS timeSpent
        FROM Novel n
        INNER JOIN Chapter c ON c.novelId = n.id
        WHERE n.inLibrary = 1
        GROUP BY n.id
        HAVING SUM(c.timeSpent) > 0
        ORDER BY timeSpent DESC
        LIMIT 10
        """
    )
    fun observeTopNovelsByTime(): Flow<List<NovelTimeStat>>
}

@Dao
interface ChapterDao {
    @Query("SELECT * FROM Chapter WHERE novelId = :novelId ORDER BY position ASC, id ASC")
    fun observeChaptersForNovel(novelId: Long): Flow<List<ChapterEntity>>

    @Query("SELECT * FROM Chapter WHERE novelId = :novelId ORDER BY position ASC, id ASC")
    suspend fun getChaptersForNovel(novelId: Long): List<ChapterEntity>

    @Query("SELECT * FROM Chapter WHERE id = :chapterId LIMIT 1")
    fun observeChapterById(chapterId: Long): Flow<ChapterEntity?>

    @Query("SELECT * FROM Chapter WHERE id = :chapterId LIMIT 1")
    suspend fun getChapterById(chapterId: Long): ChapterEntity?

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertChaptersIgnore(chapters: List<ChapterEntity>): List<Long>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertChapter(chapter: ChapterEntity): Long

    @Query("UPDATE Chapter SET unread = :unread WHERE id IN (:chapterIds)")
    suspend fun setUnread(chapterIds: List<Long>, unread: Boolean)

    @Query("UPDATE Chapter SET bookmark = :bookmark WHERE id = :chapterId")
    suspend fun setBookmark(chapterId: Long, bookmark: Boolean)

    @Query("UPDATE Chapter SET content = :content, isDownloaded = :downloaded WHERE id = :chapterId")
    suspend fun saveChapterContent(chapterId: Long, content: String?, downloaded: Boolean)

    @Query("UPDATE Chapter SET content = NULL, isDownloaded = 0 WHERE id IN (:chapterIds)")
    suspend fun clearDownloadedContent(chapterIds: List<Long>)

    @Query(
        """
        UPDATE Chapter SET
            readTime = :readTime,
            progress = :progress,
            timeSpent = timeSpent + :deltaSeconds,
            unread = CASE WHEN :markRead = 1 THEN 0 ELSE unread END
        WHERE id = :chapterId
        """
    )
    suspend fun updateReadingProgress(
        chapterId: Long,
        readTime: String,
        progress: Int,
        deltaSeconds: Long,
        markRead: Boolean
    )

    @Query("UPDATE Chapter SET readTime = NULL WHERE id = :chapterId")
    suspend fun clearChapterHistory(chapterId: Long)

    @Query("UPDATE Chapter SET readTime = NULL WHERE readTime IS NOT NULL")
    suspend fun clearAllHistory()

    @Query("DELETE FROM Chapter WHERE novelId = :novelId")
    suspend fun deleteChaptersForNovel(novelId: Long)

    @Query(
        """
        SELECT
            c.id AS chapterId,
            n.id AS novelId,
            n.name AS novelName,
            n.path AS novelPath,
            n.cover AS novelCover,
            n.pluginId AS pluginId,
            c.name AS chapterName,
            c.chapterNumber AS chapterNumber,
            c.readTime AS readTime,
            c.progress AS progress,
            n.inLibrary AS inLibrary
        FROM Novel n
        INNER JOIN Chapter c ON c.id = (
            SELECT lr.id FROM Chapter lr
            WHERE lr.novelId = n.id AND lr.readTime IS NOT NULL
            ORDER BY lr.readTime DESC
            LIMIT 1
        )
        ORDER BY c.readTime DESC
        """
    )
    fun observeHistory(): Flow<List<HistoryItem>>

    @Query(
        """
        SELECT
            c.id AS chapterId,
            n.id AS novelId,
            n.name AS novelName,
            n.path AS novelPath,
            n.cover AS novelCover,
            n.pluginId AS pluginId,
            c.name AS chapterName,
            c.releaseTime AS releaseTime,
            COALESCE(c.updatedTime, n.lastUpdatedAt, '') AS updatedTime,
            c.isDownloaded AS isDownloaded,
            c.unread AS unread,
            c.bookmark AS bookmark
        FROM Chapter c
        INNER JOIN Novel n ON n.id = c.novelId
        WHERE n.inLibrary = 1 AND c.updatedTime IS NOT NULL AND c.updatedTime != ''
        ORDER BY c.updatedTime DESC
        LIMIT 200
        """
    )
    fun observeUpdates(): Flow<List<UpdateItem>>

    @Query(
        """
        SELECT
            c.id AS chapterId,
            n.id AS novelId,
            n.name AS novelName,
            n.cover AS novelCover,
            c.name AS chapterName,
            LENGTH(COALESCE(c.content, '')) AS sizeBytes
        FROM Chapter c
        INNER JOIN Novel n ON n.id = c.novelId
        WHERE c.isDownloaded = 1
        ORDER BY n.name COLLATE NOCASE ASC, c.position ASC
        """
    )
    fun observeDownloadedChapters(): Flow<List<DownloadedChapterItem>>
}

@Dao
interface CategoryDao {
    @Query(
        """
        SELECT c.id, c.name, c.sort, COUNT(nc.novelId) AS novelCount
        FROM Category c
        LEFT JOIN NovelCategory nc ON nc.categoryId = c.id
        GROUP BY c.id, c.name, c.sort
        ORDER BY c.sort ASC, c.id ASC
        """
    )
    fun observeCategoriesWithCount(): Flow<List<CategoryWithCount>>

    @Query("SELECT * FROM Category ORDER BY sort ASC, id ASC")
    suspend fun getAllCategories(): List<CategoryEntity>

    @Query("SELECT * FROM NovelCategory")
    fun observeAllNovelCategories(): Flow<List<NovelCategoryEntity>>

    @Query("SELECT categoryId FROM NovelCategory WHERE novelId = :novelId")
    fun observeCategoryIdsForNovel(novelId: Long): Flow<List<Long>>

    @Query("SELECT categoryId FROM NovelCategory WHERE novelId = :novelId")
    suspend fun getCategoryIdsForNovel(novelId: Long): List<Long>

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insertCategory(category: CategoryEntity): Long

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertCategoryIgnore(category: CategoryEntity): Long

    @Query("UPDATE Category SET name = :name WHERE id = :id")
    suspend fun renameCategory(id: Long, name: String)

    @Query("UPDATE Category SET sort = :sort WHERE id = :id")
    suspend fun updateCategorySort(id: Long, sort: Int)

    @Query("DELETE FROM Category WHERE id = :id")
    suspend fun deleteCategoryById(id: Long)

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun linkNovelCategory(link: NovelCategoryEntity)

    @Query("DELETE FROM NovelCategory WHERE novelId = :novelId")
    suspend fun clearNovelCategories(novelId: Long)

    @Query("DELETE FROM NovelCategory WHERE novelId = :novelId AND categoryId = :categoryId")
    suspend fun unlinkNovelCategory(novelId: Long, categoryId: Long)

    @Query("UPDATE NovelCategory SET pinned = :pinned WHERE novelId = :novelId AND categoryId = :categoryId")
    suspend fun setPinned(novelId: Long, categoryId: Long, pinned: Boolean)

    @Query(
        """
        SELECT novelId FROM NovelCategory
        GROUP BY novelId
        HAVING COUNT(categoryId) = 1
        """
    )
    suspend fun getNovelsWithSingleCategory(): List<Long>

    @Query("UPDATE NovelCategory SET categoryId = 1, pinned = 0 WHERE categoryId = :oldCategoryId AND novelId IN (:novelIds)")
    suspend fun reassignNovelsToDefault(oldCategoryId: Long, novelIds: List<Long>)

    @Query("DELETE FROM NovelCategory WHERE categoryId = :categoryId")
    suspend fun removeAllLinksForCategory(categoryId: Long)
}

@Dao
interface RepositoryDao {
    @Query("SELECT * FROM Repository ORDER BY id ASC")
    fun observeRepositories(): Flow<List<RepositoryEntity>>

    @Query("SELECT * FROM Repository WHERE enabled = 1 ORDER BY id ASC")
    suspend fun getEnabledRepositories(): List<RepositoryEntity>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insertRepository(repo: RepositoryEntity): Long

    @Query("UPDATE Repository SET url = :url WHERE id = :id")
    suspend fun updateRepositoryUrl(id: Long, url: String)

    @Query("UPDATE Repository SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM Repository WHERE id = :id")
    suspend fun deleteRepository(id: Long)
}

@Dao
interface TranslationDao {
    @Query("SELECT * FROM ChapterTranslation WHERE chapterId = :chapterId AND targetLanguage = :targetLanguage LIMIT 1")
    suspend fun getTranslation(chapterId: Long, targetLanguage: String): ChapterTranslationEntity?

    @Query("SELECT * FROM ChapterTranslation WHERE chapterId = :chapterId ORDER BY updatedAt DESC")
    fun observeTranslationsForChapter(chapterId: Long): Flow<List<ChapterTranslationEntity>>

    @Query("SELECT COUNT(*) FROM ChapterTranslation")
    fun observeTranslationCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertTranslation(entity: ChapterTranslationEntity): Long

    @Query("DELETE FROM ChapterTranslation WHERE chapterId = :chapterId AND targetLanguage = :targetLanguage")
    suspend fun deleteTranslation(chapterId: Long, targetLanguage: String)

    @Query("DELETE FROM ChapterTranslation")
    suspend fun clearAllTranslations()
}

@Dao
interface PronunciationDao {
    @Query("SELECT * FROM PronunciationRule ORDER BY id DESC")
    fun observeRules(): Flow<List<PronunciationRuleEntity>>

    @Query("SELECT * FROM PronunciationRule WHERE enabled = 1 ORDER BY LENGTH(pattern) DESC, id DESC")
    suspend fun getEnabledRules(): List<PronunciationRuleEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertRule(rule: PronunciationRuleEntity): Long

    @Query("UPDATE PronunciationRule SET enabled = :enabled WHERE id = :id")
    suspend fun setEnabled(id: Long, enabled: Boolean)

    @Query("DELETE FROM PronunciationRule WHERE id = :id")
    suspend fun deleteRule(id: Long)
}

@Dao
interface DownloadQueueDao {
    @Query("SELECT * FROM DownloadQueue ORDER BY id ASC")
    fun observeQueue(): Flow<List<DownloadQueueEntity>>

    @Query("SELECT * FROM DownloadQueue WHERE status IN ('QUEUED', 'RUNNING') ORDER BY id ASC LIMIT 1")
    suspend fun getNextPending(): DownloadQueueEntity?

    @Query("SELECT * FROM DownloadQueue WHERE novelId = :novelId LIMIT 1")
    suspend fun getByNovelId(novelId: Long): DownloadQueueEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(item: DownloadQueueEntity): Long

    @Query("DELETE FROM DownloadQueue WHERE status IN ('SUCCEEDED', 'SKIPPED')")
    suspend fun clearCompleted()

    @Query("DELETE FROM DownloadQueue WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM DownloadQueue")
    suspend fun clearAll()
}

