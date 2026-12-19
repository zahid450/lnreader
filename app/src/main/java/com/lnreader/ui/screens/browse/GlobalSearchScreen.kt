package com.lnreader.ui.screens.browse

import android.util.Log
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnreader.data.ai.AiSearchCandidate
import com.lnreader.data.ai.AiSearchMatch
import com.lnreader.data.ai.LNReaderAiService
import com.lnreader.data.remote.CloudflareDetector
import com.lnreader.data.remote.GutendexBook
import com.lnreader.data.remote.GutendexService
import com.lnreader.data.remote.PluginRepoService
import com.lnreader.data.repository.LNReaderRepository
import com.lnreader.ui.components.CloudflareAlertBanner
import com.lnreader.ui.components.EmptyStatePanel
import com.lnreader.ui.components.NovelCoverImage
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

private const val TAG = "GlobalSearchScreen"

private val AI_STARTER_PROMPTS = listOf(
    "Slow-burn mystery with a clever detective",
    "Dark gothic horror & supernatural curse",
    "Epic adventure in unknown lands",
    "Strong-willed romance with social drama",
    "Sci-fi voyage exploring human nature"
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchScreen(
    initialQuery: String,
    repository: LNReaderRepository,
    onBack: () -> Unit,
    onOpenNovel: (Long) -> Unit,
    onOpenWebView: (title: String, url: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val libraryNovels by repository.libraryNovels.collectAsStateWithLifecycle(initialValue = emptyList())
    val repositories by repository.repositories.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeChallenge by CloudflareDetector.activeChallenge.collectAsStateWithLifecycle()

    // 0 = Title Search, 1 = AI Theme Search
    var searchMode by rememberSaveable { mutableIntStateOf(0) }
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var hasResultsOnly by rememberSaveable { mutableStateOf(false) }

    // Title search state
    var isSearching by remember { mutableStateOf(false) }
    var remoteBooks by remember { mutableStateOf<List<GutendexBook>>(emptyList()) }
    var searchedOnce by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    // AI theme search state
    var aiLoading by remember { mutableStateOf(false) }
    var aiStatusText by remember { mutableStateOf("") }
    var aiError by remember { mutableStateOf<String?>(null) }
    var aiMatches by remember { mutableStateOf<List<AiSearchMatch>>(emptyList()) }
    var aiSearchedOnce by remember { mutableStateOf(false) }
    var aiBookLookup by remember { mutableStateOf<Map<Int, GutendexBook>>(emptyMap()) }

    val matchingLocal = remember(libraryNovels, query) {
        if (query.isBlank()) emptyList()
        else libraryNovels.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.author?.contains(query, ignoreCase = true) == true ||
                it.genres?.contains(query, ignoreCase = true) == true
        }
    }

    fun runTitleSearch() {
        val term = query.trim()
        if (term.isEmpty()) return
        scope.launch {
            isSearching = true
            searchedOnce = true
            errorMsg = null
            runCatching {
                remoteBooks = GutendexService.search(term, page = 1).results
            }.onFailure { err ->
                errorMsg = err.message ?: "Search failed"
                remoteBooks = emptyList()
            }
            isSearching = false
        }
    }

    fun runAiThemeSearch(overrideIdea: String? = null) {
        val idea = (overrideIdea ?: query).trim()
        if (idea.isEmpty()) return
        if (overrideIdea != null) query = idea
        scope.launch {
            aiLoading = true
            aiSearchedOnce = true
            aiError = null
            aiMatches = emptyList()
            aiStatusText = "Extracting theme keywords…"
            try {
                // Step 1: Collect candidates from Local Library
                val candidates = mutableListOf<AiSearchCandidate>()
                val allLocal = repository.getAllKnownNovels()
                allLocal.forEach { n ->
                    candidates.add(
                        AiSearchCandidate(
                            key = "local_${n.id}",
                            title = n.name,
                            author = n.author ?: "Unknown",
                            source = if (n.isLocal) "Local Library" else "Library",
                            tags = n.genres.orEmpty(),
                            summary = n.summary.orEmpty(),
                            coverUrl = n.cover,
                            localNovelId = n.id
                        )
                    )
                }

                // Step 2: Expand theme into catalog keywords and query Gutenberg
                val keywords = LNReaderAiService.generateSearchKeywords(idea)
                aiStatusText = if (keywords.isNotEmpty()) {
                    "Gathering novels (${keywords.joinToString(", ")})…"
                } else {
                    "Gathering novels across sources…"
                }

                val gatheredBooks = mutableListOf<GutendexBook>()
                if (keywords.isNotEmpty()) {
                    keywords.take(2).forEach { kw ->
                        runCatching {
                            gatheredBooks.addAll(GutendexService.search(kw, page = 1).results.take(10))
                        }
                    }
                }
                if (gatheredBooks.size < 10) {
                    runCatching {
                        gatheredBooks.addAll(GutendexService.fetchPopular(page = 1).results.take(16))
                    }
                }
                val uniqueBooks = gatheredBooks.distinctBy { it.id }.take(24)
                aiBookLookup = uniqueBooks.associateBy { it.id }

                uniqueBooks.forEach { book ->
                    candidates.add(
                        AiSearchCandidate(
                            key = "g_${book.id}",
                            title = book.title,
                            author = book.authorNames,
                            source = GutendexService.PLUGIN_NAME,
                            tags = (book.cleanGenres + ", " + book.subjects.take(4).joinToString(", ")).trim(',', ' '),
                            summary = book.summaries.firstOrNull().orEmpty(),
                            coverUrl = book.coverUrl,
                            gutendexBookId = book.id
                        )
                    )
                }

                // Step 3: Optionally include plugin repo index entries
                repositories.firstOrNull { it.enabled }?.let { repo ->
                    runCatching {
                        val plugins = PluginRepoService.fetchPluginsFromRepo(repo.url)
                        plugins.take(6).forEach { p ->
                            candidates.add(
                                AiSearchCandidate(
                                    key = "repo_${p.id}",
                                    title = p.name,
                                    author = p.lang,
                                    source = "Plugin Index",
                                    tags = "${p.lang}, web novel source",
                                    summary = "Source site: ${p.site}",
                                    coverUrl = p.iconUrl.ifBlank { null },
                                    externalUrl = p.site.ifBlank { null }
                                )
                            )
                        }
                    }
                }

                if (candidates.isEmpty()) {
                    aiError = "No novels could be gathered from your library or sources. Check internet connectivity."
                } else {
                    aiStatusText = "Ranking ${candidates.size} novels by theme with Gemini…"
                    aiMatches = LNReaderAiService.rankNovelsByTheme(idea, candidates)
                }
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e(TAG, "AI theme search failed", e)
                aiError = e.localizedMessage ?: "AI Theme Search failed."
            } finally {
                aiLoading = false
                aiStatusText = ""
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Global search") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            CloudflareAlertBanner(
                challenge = activeChallenge,
                onOpenWebView = onOpenWebView,
                onDismiss = { CloudflareDetector.dismiss() }
            )

            // Mode switcher: Title Search | AI Theme Search
            SingleChoiceSegmentedButtonRow(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 6.dp)
            ) {
                SegmentedButton(
                    selected = searchMode == 0,
                    onClick = { searchMode = 0 },
                    shape = SegmentedButtonDefaults.itemShape(index = 0, count = 2),
                    icon = { Icon(Icons.Rounded.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("search_mode_title")
                ) {
                    Text("Title Search")
                }
                SegmentedButton(
                    selected = searchMode == 1,
                    onClick = { searchMode = 1 },
                    shape = SegmentedButtonDefaults.itemShape(index = 1, count = 2),
                    icon = { Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    modifier = Modifier.testTag("search_mode_ai")
                ) {
                    Text("AI Theme Search")
                }
            }

            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = {
                    Text(
                        if (searchMode == 0) "Search title or author across sources…"
                        else "Describe an idea, trope, mood, or theme…"
                    )
                },
                singleLine = searchMode == 0,
                maxLines = if (searchMode == 0) 1 else 3,
                leadingIcon = {
                    Icon(
                        imageVector = if (searchMode == 0) Icons.Rounded.Search else Icons.Rounded.AutoAwesome,
                        contentDescription = null,
                        tint = if (searchMode == 1) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                },
                trailingIcon = {
                    Row {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = {
                                query = ""
                                remoteBooks = emptyList()
                                searchedOnce = false
                                aiMatches = emptyList()
                                aiSearchedOnce = false
                                aiError = null
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        }
                        IconButton(
                            onClick = {
                                if (searchMode == 0) runTitleSearch() else runAiThemeSearch()
                            },
                            modifier = Modifier.testTag("global_search_submit")
                        ) {
                            Icon(
                                if (searchMode == 0) Icons.Rounded.Search else Icons.Rounded.AutoAwesome,
                                contentDescription = if (searchMode == 0) "Search" else "Run AI theme search"
                            )
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
                    .testTag("global_search_input")
            )

            if (searchMode == 1) {
                // AI Theme Search starter chips
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AI_STARTER_PROMPTS.forEach { idea ->
                        AssistChip(
                            onClick = { runAiThemeSearch(idea) },
                            label = { Text(idea, maxLines = 1) }
                        )
                    }
                }
            }

            if (isSearching || aiLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                if (aiLoading && aiStatusText.isNotBlank()) {
                    Text(
                        text = aiStatusText,
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            if (searchMode == 0) {
                if (searchedOnce) {
                    Row(modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) {
                        FilterChip(
                            selected = hasResultsOnly,
                            onClick = { hasResultsOnly = !hasResultsOnly },
                            label = { Text("Has results") }
                        )
                    }
                }

                if (!searchedOnce && matchingLocal.isEmpty()) {
                    EmptyStatePanel(
                        title = "Search all sources",
                        description = "Find novels across your local library and Project Gutenberg, or switch to AI Theme Search to discover by idea and trope.",
                        icon = Icons.Rounded.Search,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(20.dp)
                    ) {
                        if (!hasResultsOnly || matchingLocal.isNotEmpty()) {
                            item {
                                Column {
                                    Text("Your Library (${matchingLocal.size})", style = MaterialTheme.typography.titleMedium)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    if (matchingLocal.isEmpty()) {
                                        Text(
                                            "No local matches.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(matchingLocal, key = { it.id }) { novel ->
                                                Column(
                                                    modifier = Modifier
                                                        .width(110.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable { onOpenNovel(novel.id) }
                                                ) {
                                                    NovelCoverImage(
                                                        coverUrl = novel.cover,
                                                        title = novel.name,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(2f / 3f)
                                                    )
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        novel.name,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        if (searchedOnce && (!hasResultsOnly || remoteBooks.isNotEmpty())) {
                            item {
                                Column {
                                    Text("Project Gutenberg (${remoteBooks.size})", style = MaterialTheme.typography.titleMedium)
                                    Spacer(modifier = Modifier.height(10.dp))
                                    if (errorMsg != null) {
                                        Text(
                                            errorMsg ?: "",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.error
                                        )
                                    } else if (remoteBooks.isEmpty() && !isSearching) {
                                        Text(
                                            "No results from this source.",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    } else {
                                        LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                            items(remoteBooks, key = { it.id }) { book ->
                                                Column(
                                                    modifier = Modifier
                                                        .width(110.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                        .clickable {
                                                            scope.launch {
                                                                val id = repository.openOrCreateGutenbergNovel(book)
                                                                onOpenNovel(id)
                                                            }
                                                        }
                                                ) {
                                                    NovelCoverImage(
                                                        coverUrl = book.coverUrl,
                                                        title = book.title,
                                                        modifier = Modifier
                                                            .fillMaxWidth()
                                                            .aspectRatio(2f / 3f)
                                                    )
                                                    Spacer(modifier = Modifier.height(4.dp))
                                                    Text(
                                                        book.title,
                                                        style = MaterialTheme.typography.labelMedium,
                                                        maxLines = 2,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                // AI Theme Search Results View
                when {
                    aiError != null -> {
                        EmptyStatePanel(
                            title = "AI Theme Search error",
                            description = aiError.orEmpty(),
                            icon = Icons.Rounded.AutoAwesome,
                            primaryActionLabel = "Retry",
                            onPrimaryAction = { runAiThemeSearch() },
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    !aiSearchedOnce -> {
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(48.dp)
                            )
                            Spacer(modifier = Modifier.height(12.dp))
                            Text(
                                "Discover novels by theme or idea",
                                style = MaterialTheme.typography.titleLarge
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(
                                "Built-in Gemini inspects titles, tags, genres, and synopses across your library and connected sources — not just exact title matches.",
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { runAiThemeSearch(AI_STARTER_PROMPTS.first()) },
                                modifier = Modifier.testTag("ai_search_try_button")
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Try an example theme")
                            }
                        }
                    }

                    aiMatches.isEmpty() && !aiLoading -> {
                        EmptyStatePanel(
                            title = "No strong theme matches",
                            description = "Try describing the mood, setting, or trope differently so Gemini can widen the match.",
                            icon = Icons.Rounded.AutoAwesome,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    else -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            if (aiMatches.isNotEmpty()) {
                                item {
                                    Text(
                                        "${aiMatches.size} ranked theme matches • Built-in Gemini",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                            items(aiMatches, key = { it.candidate.key }) { match ->
                                AiMatchCard(
                                    match = match,
                                    onClick = {
                                        val c = match.candidate
                                        when {
                                            c.localNovelId != null -> onOpenNovel(c.localNovelId)
                                            c.gutendexBookId != null -> {
                                                val book = aiBookLookup[c.gutendexBookId]
                                                if (book != null) {
                                                    scope.launch {
                                                        val id = repository.openOrCreateGutenbergNovel(book)
                                                        onOpenNovel(id)
                                                    }
                                                }
                                            }
                                            !c.externalUrl.isNullOrBlank() -> onOpenWebView(c.title, c.externalUrl)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AiMatchCard(
    match: AiSearchMatch,
    onClick: () -> Unit
) {
    val c = match.candidate
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(12.dp),
            verticalAlignment = Alignment.Top
        ) {
            NovelCoverImage(
                coverUrl = c.coverUrl,
                title = c.title,
                modifier = Modifier
                    .width(64.dp)
                    .aspectRatio(2f / 3f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = c.title,
                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = "${match.score}%",
                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                }
                Text(
                    text = "${c.author} • ${c.source}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = match.reason,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (match.matchedThemes.isNotEmpty()) {
                    Row(
                        modifier = Modifier.horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        match.matchedThemes.forEach { theme ->
                            Surface(
                                color = MaterialTheme.colorScheme.secondaryContainer,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = theme,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                                    modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
