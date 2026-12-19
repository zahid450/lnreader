package com.lnreader.data.repository

import com.lnreader.data.local.AppDatabase
import com.lnreader.data.local.CategoryEntity
import com.lnreader.data.local.CategoryWithCount
import com.lnreader.data.local.ChapterEntity
import com.lnreader.data.local.ChapterTranslationEntity
import com.lnreader.data.local.DownloadQueueEntity
import com.lnreader.data.local.DownloadedChapterItem
import com.lnreader.data.local.HistoryItem
import com.lnreader.data.local.NovelCategoryEntity
import com.lnreader.data.local.NovelEntity
import com.lnreader.data.local.NovelTimeStat
import com.lnreader.data.local.PronunciationRuleEntity
import com.lnreader.data.local.RepositoryEntity
import com.lnreader.data.local.UpdateItem
import com.lnreader.data.remote.GutendexBook
import com.lnreader.data.remote.GutendexService
import com.lnreader.data.remote.ParsedSourceNovel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class LNReaderRepository(private val db: AppDatabase) {
    private val novelDao = db.novelDao()
    private val chapterDao = db.chapterDao()
    private val categoryDao = db.categoryDao()
    private val repositoryDao = db.repositoryDao()
    private val translationDao = db.translationDao()
    private val pronunciationDao = db.pronunciationDao()
    private val downloadQueueDao = db.downloadQueueDao()

    private fun nowIso(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date())

    // Streams
    val libraryNovels: Flow<List<NovelEntity>> = novelDao.observeLibraryNovels()
    val categoriesWithCount: Flow<List<CategoryWithCount>> = categoryDao.observeCategoriesWithCount()
    val allNovelCategories: Flow<List<NovelCategoryEntity>> = categoryDao.observeAllNovelCategories()
    val history: Flow<List<HistoryItem>> = chapterDao.observeHistory()
    val updates: Flow<List<UpdateItem>> = chapterDao.observeUpdates()
    val downloadedChapters: Flow<List<DownloadedChapterItem>> = chapterDao.observeDownloadedChapters()
    val repositories: Flow<List<RepositoryEntity>> = repositoryDao.observeRepositories()
    val libraryCount: Flow<Int> = novelDao.observeLibraryCount()
    val sourcesCount: Flow<Int> = novelDao.observeSourcesCount()
    val topNovelsByTime: Flow<List<NovelTimeStat>> = novelDao.observeTopNovelsByTime()
    val translationCount: Flow<Int> = translationDao.observeTranslationCount()
    val pronunciationRules: Flow<List<PronunciationRuleEntity>> = pronunciationDao.observeRules()
    val downloadQueue: Flow<List<DownloadQueueEntity>> = downloadQueueDao.observeQueue()

    fun observeNovel(novelId: Long): Flow<NovelEntity?> = novelDao.observeNovelById(novelId)
    fun observeChapters(novelId: Long): Flow<List<ChapterEntity>> = chapterDao.observeChaptersForNovel(novelId)
    fun observeChapter(chapterId: Long): Flow<ChapterEntity?> = chapterDao.observeChapterById(chapterId)
    fun observeNovelCategoryIds(novelId: Long): Flow<List<Long>> = categoryDao.observeCategoryIdsForNovel(novelId)

    suspend fun getNovelById(novelId: Long): NovelEntity? = novelDao.getNovelById(novelId)
    suspend fun getNovelsByIds(ids: List<Long>): List<NovelEntity> =
        if (ids.isEmpty()) emptyList() else novelDao.getNovelsByIds(ids)
    suspend fun getLibraryNovelsList(): List<NovelEntity> = novelDao.getLibraryNovelsList()
    suspend fun getAllKnownNovels(): List<NovelEntity> = novelDao.getAllKnownNovels()
    suspend fun getChaptersForNovel(novelId: Long): List<ChapterEntity> = chapterDao.getChaptersForNovel(novelId)

    suspend fun getNovelByPath(pluginId: String, path: String): NovelEntity? =
        novelDao.getNovelByPath(pluginId, path)

    suspend fun saveImportedNovel(parsed: ParsedSourceNovel): Long = withContext(Dispatchers.IO) {
        val now = nowIso()
        val novelEntity = NovelEntity(
            path = parsed.path,
            pluginId = parsed.pluginId,
            name = parsed.name,
            cover = parsed.cover,
            summary = parsed.summary,
            author = parsed.author,
            status = parsed.status,
            genres = parsed.genres,
            inLibrary = true,
            isLocal = true,
            totalChapters = parsed.chapters.size,
            chaptersUnread = parsed.chapters.size,
            chaptersDownloaded = parsed.chapters.size,
            lastUpdatedAt = now
        )
        val novelId = novelDao.insertNovelIgnore(novelEntity).takeIf { it > 0 }
            ?: novelDao.getNovelByPath(parsed.pluginId, parsed.path)!!.id

        val chapterEntities = parsed.chapters.mapIndexed { index, ch ->
            ChapterEntity(
                novelId = novelId,
                path = ch.path,
                name = ch.name,
                chapterNumber = ch.chapterNumber,
                position = index,
                isDownloaded = ch.content != null,
                content = ch.content,
                updatedTime = now,
                releaseTime = "Imported"
            )
        }
        chapterDao.insertChaptersIgnore(chapterEntities)
        categoryDao.linkNovelCategory(
            NovelCategoryEntity(novelId = novelId, categoryId = AppDatabase.LOCAL_CATEGORY_ID)
        )
        novelDao.refreshNovelStats(novelId)
        novelId
    }

    suspend fun openOrCreateGutenbergNovel(book: GutendexBook): Long = withContext(Dispatchers.IO) {
        val path = book.id.toString()
        val existing = novelDao.getNovelByPath(GutendexService.PLUGIN_ID, path)
        if (existing != null) return@withContext existing.id

        val novel = NovelEntity(
            path = path,
            pluginId = GutendexService.PLUGIN_ID,
            name = book.title,
            cover = book.coverUrl,
            summary = book.summaries.firstOrNull()
                ?: "Public domain work from Project Gutenberg by ${book.authorNames}.",
            author = book.authorNames,
            status = "Completed",
            genres = book.cleanGenres.ifBlank { "Classic, Literature" },
            inLibrary = false,
            isLocal = false,
            lastUpdatedAt = nowIso()
        )
        val insertedId = novelDao.insertNovelIgnore(novel)
        if (insertedId > 0) insertedId
        else novelDao.getNovelByPath(GutendexService.PLUGIN_ID, path)!!.id
    }

    suspend fun syncGutenbergChapters(novelId: Long, forceRefresh: Boolean = false): List<ChapterEntity> =
        withContext(Dispatchers.IO) {
            val novel = novelDao.getNovelById(novelId) ?: return@withContext emptyList()
            val current = chapterDao.getChaptersForNovel(novelId)
            if (current.isNotEmpty() && !forceRefresh) return@withContext current

            val book = GutendexService.fetchBookDetail(novel.path)
            val parsedChapters = GutendexService.fetchAndSplitChapters(book)
            val now = nowIso()
            val entities = parsedChapters.mapIndexed { idx, ch ->
                ChapterEntity(
                    novelId = novelId,
                    path = ch.path,
                    name = ch.name,
                    chapterNumber = ch.chapterNumber,
                    position = idx,
                    isDownloaded = ch.content != null,
                    content = ch.content,
                    updatedTime = if (novel.inLibrary) now else null,
                    releaseTime = "Public Domain"
                )
            }
            chapterDao.insertChaptersIgnore(entities)
            novelDao.updateNovel(
                novel.copy(
                    cover = novel.cover ?: book.coverUrl,
                    summary = book.summaries.firstOrNull() ?: novel.summary,
                    author = book.authorNames,
                    genres = book.cleanGenres.ifBlank { novel.genres },
                    lastUpdatedAt = now
                )
            )
            novelDao.refreshNovelStats(novelId)
            chapterDao.getChaptersForNovel(novelId)
        }

    suspend fun toggleNovelInLibrary(novelId: Long): Boolean = withContext(Dispatchers.IO) {
        val novel = novelDao.getNovelById(novelId) ?: return@withContext false
        val target = !novel.inLibrary
        novelDao.setInLibrary(novelId, target)
        if (target) {
            val existingCats = categoryDao.getCategoryIdsForNovel(novelId)
            if (existingCats.isEmpty()) {
                val catId = if (novel.isLocal) AppDatabase.LOCAL_CATEGORY_ID else AppDatabase.DEFAULT_CATEGORY_ID
                categoryDao.linkNovelCategory(NovelCategoryEntity(novelId = novelId, categoryId = catId))
            }
        }
        target
    }

    suspend fun setNovelCategories(novelId: Long, categoryIds: Set<Long>) = withContext(Dispatchers.IO) {
        val ids = categoryIds.ifEmpty { setOf(AppDatabase.DEFAULT_CATEGORY_ID) }
        categoryDao.clearNovelCategories(novelId)
        ids.forEach { catId ->
            categoryDao.linkNovelCategory(NovelCategoryEntity(novelId = novelId, categoryId = catId))
        }
    }

    suspend fun setNovelPinned(novelId: Long, categoryId: Long, pinned: Boolean) =
        categoryDao.setPinned(novelId, categoryId, pinned)

    suspend fun markChaptersRead(novelId: Long, chapterIds: List<Long>, read: Boolean) =
        withContext(Dispatchers.IO) {
            if (chapterIds.isEmpty()) return@withContext
            chapterDao.setUnread(chapterIds, unread = !read)
            novelDao.refreshNovelStats(novelId)
        }

    suspend fun toggleChapterBookmark(chapterId: Long, bookmarked: Boolean) {
        chapterDao.setBookmark(chapterId, bookmarked)
    }

    suspend fun deleteDownloadedChapters(chapterIds: List<Long>, novelIds: Set<Long>) =
        withContext(Dispatchers.IO) {
            if (chapterIds.isEmpty()) return@withContext
            chapterDao.clearDownloadedContent(chapterIds)
            novelIds.forEach { novelDao.refreshNovelStats(it) }
        }

    suspend fun deleteLocalNovel(novelId: Long) = withContext(Dispatchers.IO) {
        chapterDao.deleteChaptersForNovel(novelId)
        categoryDao.clearNovelCategories(novelId)
        novelDao.deleteNovel(novelId)
    }

    suspend fun recordChapterProgress(
        novelId: Long,
        chapterId: Long,
        progressPercent: Int,
        deltaSeconds: Long,
        markRead: Boolean
    ) = withContext(Dispatchers.IO) {
        chapterDao.updateReadingProgress(
            chapterId = chapterId,
            readTime = nowIso(),
            progress = progressPercent.coerceIn(0, 100),
            deltaSeconds = deltaSeconds.coerceAtLeast(0),
            markRead = markRead
        )
        novelDao.refreshNovelStats(novelId)
    }

    suspend fun removeHistoryItem(novelId: Long, chapterId: Long) = withContext(Dispatchers.IO) {
        chapterDao.clearChapterHistory(chapterId)
        novelDao.refreshNovelStats(novelId)
    }

    suspend fun clearAllHistory() = withContext(Dispatchers.IO) {
        val novels = novelDao.getNovelById(0) // trigger clear
        chapterDao.clearAllHistory()
        db.openHelper.writableDatabase.execSQL("UPDATE Novel SET lastReadAt = NULL")
        novels?.let { }
    }

    // Categories CRUD matching CategoryQueries.ts
    suspend fun createCategory(name: String) = withContext(Dispatchers.IO) {
        val trimmed = name.trim()
        require(trimmed.isNotEmpty()) { "Category name cannot be empty." }
        val existing = categoryDao.getAllCategories()
        val maxSort = existing.maxOfOrNull { it.sort } ?: 0
        categoryDao.insertCategory(CategoryEntity(name = trimmed, sort = maxSort + 1))
    }

    suspend fun renameCategory(id: Long, newName: String) = withContext(Dispatchers.IO) {
        val trimmed = newName.trim()
        if (id == AppDatabase.DEFAULT_CATEGORY_ID || trimmed.isEmpty()) return@withContext
        categoryDao.renameCategory(id, trimmed)
    }

    suspend fun deleteCategory(id: Long) = withContext(Dispatchers.IO) {
        if (id <= AppDatabase.LOCAL_CATEGORY_ID) return@withContext
        val singleCatNovels = categoryDao.getNovelsWithSingleCategory()
        if (singleCatNovels.isNotEmpty()) {
            categoryDao.reassignNovelsToDefault(id, singleCatNovels)
        }
        categoryDao.removeAllLinksForCategory(id)
        categoryDao.deleteCategoryById(id)
    }

    suspend fun reorderCategories(orderedIds: List<Long>) = withContext(Dispatchers.IO) {
        orderedIds.forEachIndexed { index, id ->
            categoryDao.updateCategorySort(id, index + 1)
        }
    }

    // Repositories CRUD matching RepositoryQueries.ts
    suspend fun addRepository(url: String) = withContext(Dispatchers.IO) {
        val trimmed = url.trim()
        require(trimmed.startsWith("http://") || trimmed.startsWith("https://")) {
            "Enter a valid http:// or https:// URL."
        }
        repositoryDao.insertRepository(RepositoryEntity(url = trimmed, enabled = true))
    }

    suspend fun updateRepositoryUrl(id: Long, url: String) = repositoryDao.updateRepositoryUrl(id, url.trim())
    suspend fun toggleRepository(id: Long, enabled: Boolean) = repositoryDao.setEnabled(id, enabled)
    suspend fun deleteRepository(id: Long) = repositoryDao.deleteRepository(id)

    // AI Translation cache
    suspend fun getChapterTranslation(chapterId: Long, targetLanguage: String): ChapterTranslationEntity? =
        translationDao.getTranslation(chapterId, targetLanguage)

    suspend fun saveChapterTranslation(
        chapterId: Long,
        novelId: Long,
        targetLanguage: String,
        translatedTitle: String,
        translatedContent: String
    ) {
        translationDao.upsertTranslation(
            ChapterTranslationEntity(
                chapterId = chapterId,
                novelId = novelId,
                targetLanguage = targetLanguage,
                translatedTitle = translatedTitle,
                translatedContent = translatedContent,
                updatedAt = System.currentTimeMillis()
            )
        )
    }

    suspend fun deleteChapterTranslation(chapterId: Long, targetLanguage: String) =
        translationDao.deleteTranslation(chapterId, targetLanguage)

    suspend fun clearAllTranslations() = translationDao.clearAllTranslations()

    // TTS Pronunciation Dictionary
    suspend fun getEnabledPronunciationRules(): List<PronunciationRuleEntity> =
        pronunciationDao.getEnabledRules()

    suspend fun savePronunciationRule(rule: PronunciationRuleEntity) =
        pronunciationDao.upsertRule(rule)

    suspend fun setPronunciationRuleEnabled(id: Long, enabled: Boolean) =
        pronunciationDao.setEnabled(id, enabled)

    suspend fun deletePronunciationRule(id: Long) =
        pronunciationDao.deleteRule(id)

    // Download Queue
    suspend fun upsertDownloadQueueItem(item: DownloadQueueEntity) =
        downloadQueueDao.upsert(item)

    suspend fun getNextPendingDownload(): DownloadQueueEntity? =
        downloadQueueDao.getNextPending()

    suspend fun deleteDownloadQueueItem(id: Long) =
        downloadQueueDao.deleteById(id)

    suspend fun clearCompletedDownloadQueue() =
        downloadQueueDao.clearCompleted()

    suspend fun clearAllDownloadQueue() =
        downloadQueueDao.clearAll()
}

