package com.lnreader.ui.screens.browse

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Block
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import com.lnreader.data.remote.CloudflareDetector
import com.lnreader.data.remote.GutendexService
import com.lnreader.data.remote.TagFilterState
import com.lnreader.data.remote.UnifiedBrowseFilter
import com.lnreader.data.remote.UnifiedBrowseItem
import com.lnreader.data.remote.UnifiedBrowseResult
import com.lnreader.data.remote.UnifiedBrowseService
import com.lnreader.data.remote.UnifiedSort
import com.lnreader.data.repository.LNReaderRepository
import com.lnreader.ui.components.CloudflareAlertBanner
import com.lnreader.ui.components.EmptyStatePanel
import com.lnreader.ui.components.NovelCoverImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class, ExperimentalFoundationApi::class)
@Composable
fun UnifiedBrowseScreen(
    repository: LNReaderRepository,
    onBack: () -> Unit,
    onOpenNovel: (Long) -> Unit,
    onOpenWebView: (title: String, url: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val libraryNovels by repository.libraryNovels.collectAsStateWithLifecycle(initialValue = emptyList())
    val repositories by repository.repositories.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeChallenge by CloudflareDetector.activeChallenge.collectAsStateWithLifecycle()
    val retrySignal by CloudflareDetector.retrySignal.collectAsStateWithLifecycle()

    var filter by remember { mutableStateOf(UnifiedBrowseFilter()) }
    var searchInput by rememberSaveable { mutableStateOf("") }
    var loading by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<UnifiedBrowseResult?>(null) }
    var showFilterSheet by remember { mutableStateOf(false) }

    fun executeQuery(targetFilter: UnifiedBrowseFilter = filter) {
        scope.launch {
            loading = true
            result = UnifiedBrowseService.queryAll(
                filter = targetFilter,
                localNovels = libraryNovels,
                repositories = repositories
            )
            loading = false
        }
    }

    LaunchedEffect(Unit) {
        executeQuery(filter)
    }

    // Auto-retry when Cloudflare challenge clears in WebView
    LaunchedEffect(retrySignal) {
        if (retrySignal > 0L) executeQuery(filter)
    }

    val activeFacetCount = filter.includedGenres.size +
        filter.tagStates.count { it.value != TagFilterState.NONE } +
        (if (filter.status != "All") 1 else 0) +
        (if (filter.enabledSources.size < 3) 1 else 0)

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Unified browse")
                        Text(
                            "Multi-source catalog & filters",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showFilterSheet = true },
                        modifier = Modifier.testTag("unified_filter_button")
                    ) {
                        Icon(
                            Icons.Rounded.FilterList,
                            contentDescription = "Open multi-source filters",
                            tint = if (activeFacetCount > 0) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.onSurface
                        )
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

            OutlinedTextField(
                value = searchInput,
                onValueChange = { searchInput = it },
                placeholder = { Text("Query across all enabled sources…") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    Row {
                        if (searchInput.isNotEmpty()) {
                            IconButton(onClick = {
                                searchInput = ""
                                val next = filter.copy(query = "")
                                filter = next
                                executeQuery(next)
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        }
                        IconButton(onClick = {
                            val next = filter.copy(query = searchInput.trim())
                            filter = next
                            executeQuery(next)
                        }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Run unified search")
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (loading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            result?.let { res ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "${res.items.size} items",
                        style = MaterialTheme.typography.labelLarge
                    )
                    if (res.usedClientFallback) {
                        Surface(
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = "Client-side filter refinement",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (activeFacetCount > 0) {
                        Spacer(modifier = Modifier.weight(1f))
                        TextButton(onClick = {
                            val reset = UnifiedBrowseFilter(query = searchInput.trim())
                            filter = reset
                            executeQuery(reset)
                        }) { Text("Reset ($activeFacetCount)") }
                    }
                }
                if (res.errors.isNotEmpty()) {
                    Text(
                        text = res.errors.joinToString(" • "),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 2.dp)
                    )
                }
            }

            val items = result?.items.orEmpty()
            if (!loading && items.isEmpty()) {
                EmptyStatePanel(
                    title = "No matching entries",
                    description = "Try relaxing your genre, tri-state tag, or status filters across enabled sources.",
                    icon = Icons.Rounded.TravelExplore,
                    primaryActionLabel = "Open Filters",
                    onPrimaryAction = { showFilterSheet = true },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(items, key = { it.key }) { item ->
                        UnifiedResultRow(
                            item = item,
                            onClick = {
                                when {
                                    item.localNovelId != null -> onOpenNovel(item.localNovelId)
                                    item.gutendexBook != null -> scope.launch {
                                        val id = repository.openOrCreateGutenbergNovel(item.gutendexBook)
                                        onOpenNovel(id)
                                    }
                                    !item.externalUrl.isNullOrBlank() -> onOpenWebView(item.title, item.externalUrl)
                                }
                            }
                        )
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(onDismissRequest = { showFilterSheet = false }, sheetState = sheetState) {
            var draft by remember(filter) { mutableStateOf(filter) }
            Column(
                modifier = Modifier
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text("Unified Filters", style = MaterialTheme.typography.titleLarge)

                Text("Sources", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    listOf(
                        "local" to "Local Library",
                        GutendexService.PLUGIN_ID to "Project Gutenberg",
                        "repositories" to "Plugin Index"
                    ).forEach { (id, label) ->
                        val selected = id in draft.enabledSources
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected && draft.enabledSources.size > 1) {
                                    draft.enabledSources - id
                                } else draft.enabledSources + id
                                draft = draft.copy(enabledSources = next)
                            },
                            label = { Text(label) }
                        )
                    }
                }

                HorizontalDivider()
                Text("Genres", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UnifiedBrowseService.normalizedGenres.forEach { g ->
                        val selected = g in draft.includedGenres
                        FilterChip(
                            selected = selected,
                            onClick = {
                                draft = draft.copy(
                                    includedGenres = if (selected) draft.includedGenres - g else draft.includedGenres + g
                                )
                            },
                            label = { Text(g) }
                        )
                    }
                }

                HorizontalDivider()
                Text("Tags (tap: Include → Exclude → Clear)", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UnifiedBrowseService.normalizedTags.forEach { tag ->
                        val state = draft.tagStates[tag] ?: TagFilterState.NONE
                        FilterChip(
                            selected = state != TagFilterState.NONE,
                            onClick = {
                                val nextState = when (state) {
                                    TagFilterState.NONE -> TagFilterState.INCLUDE
                                    TagFilterState.INCLUDE -> TagFilterState.EXCLUDE
                                    TagFilterState.EXCLUDE -> TagFilterState.NONE
                                }
                                draft = draft.copy(
                                    tagStates = draft.tagStates.toMutableMap().apply { put(tag, nextState) }
                                )
                            },
                            leadingIcon = when (state) {
                                TagFilterState.INCLUDE -> {
                                    { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                                }
                                TagFilterState.EXCLUDE -> {
                                    { Icon(Icons.Rounded.Block, null, modifier = Modifier.size(16.dp)) }
                                }
                                TagFilterState.NONE -> null
                            },
                            colors = if (state == TagFilterState.EXCLUDE) {
                                FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = MaterialTheme.colorScheme.errorContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onErrorContainer,
                                    selectedLeadingIconColor = MaterialTheme.colorScheme.onErrorContainer
                                )
                            } else FilterChipDefaults.filterChipColors(),
                            label = { Text(tag) }
                        )
                    }
                }

                HorizontalDivider()
                Text("Status", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UnifiedBrowseService.statusOptions.forEach { st ->
                        FilterChip(
                            selected = draft.status == st,
                            onClick = { draft = draft.copy(status = st) },
                            label = { Text(st) }
                        )
                    }
                }

                HorizontalDivider()
                Text("Sort", style = MaterialTheme.typography.titleSmall)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    UnifiedSort.entries.forEach { s ->
                        FilterChip(
                            selected = draft.sort == s,
                            onClick = { draft = draft.copy(sort = s) },
                            label = { Text(s.label) }
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    TextButton(
                        onClick = {
                            val reset = UnifiedBrowseFilter(query = searchInput.trim())
                            filter = reset
                            showFilterSheet = false
                            executeQuery(reset)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Reset") }
                    Button(
                        onClick = {
                            val next = draft.copy(query = searchInput.trim())
                            filter = next
                            showFilterSheet = false
                            executeQuery(next)
                        },
                        modifier = Modifier.weight(1f)
                    ) { Text("Apply Filters") }
                }
            }
        }
    }
}

@Composable
private fun UnifiedResultRow(
    item: UnifiedBrowseItem,
    onClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NovelCoverImage(
                coverUrl = item.coverUrl,
                title = item.title,
                modifier = Modifier
                    .width(52.dp)
                    .aspectRatio(2f / 3f)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = item.title,
                    style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${item.author} • ${item.sourceName}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = item.status,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    item.genres.take(2).forEach { g ->
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceContainerHighest,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = g,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}
