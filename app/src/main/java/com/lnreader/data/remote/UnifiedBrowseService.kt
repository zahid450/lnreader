package com.lnreader.data.remote

import com.lnreader.data.local.NovelEntity
import com.lnreader.data.local.RepositoryEntity
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit

enum class TagFilterState {
    NONE,
    INCLUDE,
    EXCLUDE
}

enum class UnifiedSort(val label: String) {
    RELEVANCE("Relevance"),
    POPULAR("Most Popular"),
    UPDATED("Recently Updated"),
    TITLE_ASC("Title A–Z")
}

data class UnifiedBrowseFilter(
    val query: String = "",
    val enabledSources: Set<String> = setOf("local", GutendexService.PLUGIN_ID, "repositories"),
    val includedGenres: Set<String> = emptySet(),
    val tagStates: Map<String, TagFilterState> = emptyMap(),
    val status: String = "All",
    val sort: UnifiedSort = UnifiedSort.POPULAR
)

data class UnifiedBrowseItem(
    val key: String,
    val title: String,
    val author: String,
    val sourceId: String,
    val sourceName: String,
    val coverUrl: String? = null,
    val status: String = "Unknown",
    val genres: List<String> = emptyList(),
    val tags: List<String> = emptyList(),
    val summary: String = "",
    val popularity: Int = 0,
    val localNovelId: Long? = null,
    val gutendexBook: GutendexBook? = null,
    val externalUrl: String? = null
)

data class UnifiedBrowseResult(
    val items: List<UnifiedBrowseItem>,
    val sourceCounts: Map<String, Int>,
    val usedClientFallback: Boolean,
    val errors: List<String>
)

object UnifiedBrowseService {
    val normalizedGenres = listOf(
        "Fantasy",
        "Science Fiction",
        "Adventure",
        "Mystery",
        "Romance",
        "Horror",
        "Drama",
        "Classic",
        "History",
        "Philosophy"
    )

    val normalizedTags = listOf(
        "Magic",
        "War",
        "Love",
        "Quest",
        "Detective",
        "Gothic",
        "Space",
        "Royalty",
        "Mythology",
        "Survival",
        "Comedy",
        "Tragedy"
    )

    val statusOptions = listOf("All", "Ongoing", "Completed", "Hiatus", "Local")

    suspend fun queryAll(
        filter: UnifiedBrowseFilter,
        localNovels: List<NovelEntity>,
        repositories: List<RepositoryEntity>
    ): UnifiedBrowseResult = coroutineScope {
        val semaphore = Semaphore(3) // Bounded concurrency
        val errors = mutableListOf<String>()
        val sourceCounts = mutableMapOf<String, Int>()
        var usedClientFallback = false

        val tasks = mutableListOf<kotlinx.coroutines.Deferred<List<UnifiedBrowseItem>>>()

        if ("local" in filter.enabledSources) {
            tasks.add(async {
                semaphore.withPermit {
                    val items = localNovels.map { n ->
                        val gList = n.genres.orEmpty().split(",").map { it.trim() }.filter { it.isNotEmpty() }
                        UnifiedBrowseItem(
                            key = "local_${n.id}",
                            title = n.name,
                            author = n.author ?: "Local Author",
                            sourceId = "local",
                            sourceName = if (n.isLocal) "Local Library" else "Library",
                            coverUrl = n.cover,
                            status = if (n.isLocal) "Local" else n.status,
                            genres = gList,
                            tags = gList,
                            summary = n.summary.orEmpty(),
                            popularity = n.totalChapters,
                            localNovelId = n.id
                        )
                    }
                    sourceCounts["local"] = items.size
                    items
                }
            })
        }

        if (GutendexService.PLUGIN_ID in filter.enabledSources) {
            tasks.add(async {
                semaphore.withPermit {
                    runCatching {
                        val topic = filter.includedGenres.firstOrNull()
                        val resp = if (filter.query.isNotBlank()) {
                            GutendexService.search(filter.query, page = 1)
                        } else {
                            GutendexService.fetchPopular(page = 1, topic = topic)
                        }
                        if (filter.includedGenres.size > 1 || filter.tagStates.any { it.value != TagFilterState.NONE }) {
                            usedClientFallback = true
                        }
                        val items = resp.results.map { book ->
                            val g = book.cleanGenres.split(",").map { it.trim() }.filter { it.isNotEmpty() }
                            val t = (book.subjects + book.bookshelves)
                                .map { it.replace("Category: ", "").replace("Browsing: ", "").trim() }
                                .filter { it.isNotBlank() }
                                .distinct()
                            UnifiedBrowseItem(
                                key = "g_${book.id}",
                                title = book.title,
                                author = book.authorNames,
                                sourceId = GutendexService.PLUGIN_ID,
                                sourceName = GutendexService.PLUGIN_NAME,
                                coverUrl = book.coverUrl,
                                status = "Completed",
                                genres = g,
                                tags = t,
                                summary = book.summaries.firstOrNull().orEmpty(),
                                popularity = book.downloadCount,
                                gutendexBook = book
                            )
                        }
                        sourceCounts[GutendexService.PLUGIN_ID] = items.size
                        items
                    }.getOrElse { err ->
                        synchronized(errors) {
                            errors.add("Project Gutenberg: ${err.message ?: "Failed to load"}")
                        }
                        emptyList()
                    }
                }
            })
        }

        if ("repositories" in filter.enabledSources) {
            val enabledRepos = repositories.filter { it.enabled }.take(2)
            enabledRepos.forEach { repo ->
                tasks.add(async {
                    semaphore.withPermit {
                        runCatching {
                            usedClientFallback = true
                            val plugins = PluginRepoService.fetchPluginsFromRepo(repo.url)
                            val items = plugins.take(60).map { p ->
                                UnifiedBrowseItem(
                                    key = "repo_${p.id}",
                                    title = p.name,
                                    author = "${p.lang} source • v${p.version}",
                                    sourceId = "repositories",
                                    sourceName = "Plugin Index",
                                    coverUrl = p.iconUrl.ifBlank { null },
                                    status = "Ongoing",
                                    genres = listOf(p.lang),
                                    tags = listOf(p.lang, "Plugin", "Web Novel"),
                                    summary = "Source site: ${p.site}",
                                    popularity = 50,
                                    externalUrl = p.site.ifBlank { null }
                                )
                            }
                            synchronized(sourceCounts) {
                                sourceCounts["repositories"] = (sourceCounts["repositories"] ?: 0) + items.size
                            }
                            items
                        }.getOrElse { err ->
                            synchronized(errors) {
                                errors.add("Repository: ${err.message ?: "Failed to fetch"}")
                            }
                            emptyList()
                        }
                    }
                })
            }
        }

        val combined = tasks.awaitAll().flatten().distinctBy { it.key }
        val q = filter.query.trim().lowercase()
        val includedTags = filter.tagStates.filter { it.value == TagFilterState.INCLUDE }.keys.map { it.lowercase() }
        val excludedTags = filter.tagStates.filter { it.value == TagFilterState.EXCLUDE }.keys.map { it.lowercase() }

        val filtered = combined.filter { item ->
            val searchable = (item.title + " " + item.author + " " + item.summary + " " +
                item.genres.joinToString(" ") + " " + item.tags.joinToString(" ")).lowercase()

            if (q.isNotBlank() && q !in searchable) {
                return@filter false
            }
            if (filter.status != "All" && !item.status.equals(filter.status, ignoreCase = true)) {
                return@filter false
            }
            if (filter.includedGenres.isNotEmpty()) {
                val matchesAnyGenre = filter.includedGenres.any { g ->
                    g.lowercase() in searchable
                }
                if (!matchesAnyGenre) return@filter false
            }
            if (includedTags.isNotEmpty() && includedTags.any { t -> t !in searchable }) {
                return@filter false
            }
            if (excludedTags.isNotEmpty() && excludedTags.any { t -> t in searchable }) {
                return@filter false
            }
            true
        }

        val sorted = when (filter.sort) {
            UnifiedSort.RELEVANCE -> if (q.isNotBlank()) {
                filtered.sortedByDescending { item ->
                    var score = 0
                    if (item.title.lowercase().contains(q)) score += 10
                    if (item.author.lowercase().contains(q)) score += 4
                    score
                }
            } else filtered.sortedByDescending { it.popularity }
            UnifiedSort.POPULAR -> filtered.sortedByDescending { it.popularity }
            UnifiedSort.UPDATED -> filtered.sortedByDescending { it.localNovelId ?: 0L }
            UnifiedSort.TITLE_ASC -> filtered.sortedBy { it.title.lowercase() }
        }

        UnifiedBrowseResult(
            items = sorted,
            sourceCounts = sourceCounts,
            usedClientFallback = usedClientFallback,
            errors = errors
        )
    }
}
