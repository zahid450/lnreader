package com.lnreader.ui.screens.browse

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Source
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil.compose.AsyncImage
import com.lnreader.data.importer.BookImporter
import com.lnreader.data.remote.CloudflareDetector
import com.lnreader.data.remote.GutendexService
import com.lnreader.data.remote.PluginRepoService
import com.lnreader.data.remote.RemotePluginItem
import com.lnreader.data.repository.LNReaderRepository
import com.lnreader.ui.components.CloudflareAlertBanner
import com.lnreader.ui.components.EmptyStatePanel
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BrowseScreen(
    repository: LNReaderRepository,
    onOpenSource: (pluginId: String, pluginName: String, siteUrl: String, query: String) -> Unit,
    onOpenGlobalSearch: (String) -> Unit,
    onOpenUnifiedBrowse: () -> Unit,
    onOpenRepositories: () -> Unit,
    onOpenWebView: (title: String, url: String) -> Unit,
    onOpenNovel: (Long) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repos by repository.repositories.collectAsStateWithLifecycle(initialValue = emptyList())
    val activeChallenge by CloudflareDetector.activeChallenge.collectAsStateWithLifecycle()

    var selectedTab by rememberSaveable { mutableIntStateOf(0) }
    var plugins by remember { mutableStateOf<List<RemotePluginItem>>(emptyList()) }
    var pluginsLoading by remember { mutableStateOf(false) }
    var pluginsError by remember { mutableStateOf<String?>(null) }
    var pluginFilter by rememberSaveable { mutableStateOf("") }
    var isImporting by remember { mutableStateOf(false) }

    val importLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) {
            scope.launch {
                isImporting = true
                runCatching {
                    val parsed = BookImporter.importFromUri(context, uri)
                    val id = repository.saveImportedNovel(parsed)
                    Toast.makeText(context, "Imported \"${parsed.name}\"", Toast.LENGTH_SHORT).show()
                    onOpenNovel(id)
                }.onFailure { err ->
                    Toast.makeText(context, err.message ?: "Import failed", Toast.LENGTH_LONG).show()
                }
                isImporting = false
            }
        }
    }

    fun refreshPluginIndex() {
        val enabledRepos = repos.filter { it.enabled }
        if (enabledRepos.isEmpty()) {
            plugins = emptyList()
            pluginsError = "No enabled plugin repositories configured."
            return
        }
        scope.launch {
            pluginsLoading = true
            pluginsError = null
            val aggregated = mutableListOf<RemotePluginItem>()
            var lastError: String? = null
            enabledRepos.forEach { repo ->
                runCatching {
                    aggregated.addAll(PluginRepoService.fetchPluginsFromRepo(repo.url))
                }.onFailure { err ->
                    lastError = err.message ?: "Unable to fetch repository"
                }
            }
            plugins = aggregated.distinctBy { it.id }
            pluginsError = if (aggregated.isEmpty()) lastError else null
            pluginsLoading = false
        }
    }

    LaunchedEffect(selectedTab, repos) {
        if (selectedTab == 1 && plugins.isEmpty() && !pluginsLoading && pluginsError == null) {
            refreshPluginIndex()
        }
    }

    val filteredPlugins = remember(plugins, pluginFilter) {
        if (pluginFilter.isBlank()) plugins
        else plugins.filter {
            it.name.contains(pluginFilter, ignoreCase = true) ||
                it.lang.contains(pluginFilter, ignoreCase = true)
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Browse", style = MaterialTheme.typography.headlineMedium) },
                actions = {
                    IconButton(
                        onClick = { onOpenGlobalSearch("") },
                        modifier = Modifier.testTag("browse_global_search_button")
                    ) {
                        Icon(Icons.Rounded.Search, contentDescription = "Global search")
                    }
                    IconButton(
                        onClick = onOpenRepositories,
                        modifier = Modifier.testTag("browse_repos_button")
                    ) {
                        Icon(Icons.Rounded.Extension, contentDescription = "Manage repositories")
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
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Sources") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(if (plugins.isNotEmpty()) "Repositories (${plugins.size})" else "Repositories")
                    }
                )
            }

            if (selectedTab == 0) {
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onOpenUnifiedBrowse() }
                                .testTag("browse_unified_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.primary,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.TravelExplore,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.onPrimary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Unified Multi-Source Browse", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Query all sources with Genre, include/exclude Tags, Status & Sort filters.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                    item {
                        Text(
                            text = "Built-in sources",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    onOpenSource(
                                        GutendexService.PLUGIN_ID,
                                        GutendexService.PLUGIN_NAME,
                                        GutendexService.SITE_URL,
                                        ""
                                    )
                                }
                                .testTag("source_gutenberg_card")
                        ) {
                            Column(modifier = Modifier.padding(16.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.primaryContainer,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.size(48.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                Icons.Rounded.AutoStories,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onPrimaryContainer
                                            )
                                        }
                                    }
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = GutendexService.PLUGIN_NAME,
                                            style = MaterialTheme.typography.titleMedium
                                        )
                                        Text(
                                            text = "English • 70,000+ public-domain books",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    IconButton(
                                        onClick = { onOpenWebView(GutendexService.PLUGIN_NAME, GutendexService.SITE_URL) }
                                    ) {
                                        Icon(Icons.Rounded.Public, contentDescription = "Open website")
                                    }
                                }
                                Spacer(modifier = Modifier.height(12.dp))
                                Row(
                                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    listOf("Fantasy", "Science Fiction", "Adventure", "Mystery", "Romance", "Horror").forEach { topic ->
                                        AssistChip(
                                            onClick = {
                                                onOpenSource(
                                                    GutendexService.PLUGIN_ID,
                                                    GutendexService.PLUGIN_NAME,
                                                    GutendexService.SITE_URL,
                                                    topic
                                                )
                                            },
                                            label = { Text(topic) }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Text(
                            text = "Local files",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable {
                                    importLauncher.launch(arrayOf("application/epub+zip", "application/epub", "text/plain", "*/*"))
                                }
                                .testTag("browse_import_card")
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.secondaryContainer,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        if (isImporting) {
                                            CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(
                                                Icons.Rounded.UploadFile,
                                                contentDescription = null,
                                                tint = MaterialTheme.colorScheme.onSecondaryContainer
                                            )
                                        }
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Import EPUB or TXT", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "Parse chapters & covers offline into your Local category.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            colors = CardDefaults.cardColors(
                                containerColor = MaterialTheme.colorScheme.surfaceContainerLow
                            ),
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(18.dp))
                                .clickable { onOpenRepositories() }
                        ) {
                            Row(
                                modifier = Modifier.padding(16.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = MaterialTheme.colorScheme.tertiary.copy(alpha = 0.2f),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            Icons.Rounded.Source,
                                            contentDescription = null,
                                            tint = MaterialTheme.colorScheme.tertiary
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(12.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("Plugin repositories", style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${repos.count { it.enabled }} enabled repository source(s)",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                Column(modifier = Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedTextField(
                            value = pluginFilter,
                            onValueChange = { pluginFilter = it },
                            placeholder = { Text("Filter plugins by name or language…") },
                            singleLine = true,
                            leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                            shape = RoundedCornerShape(16.dp),
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { refreshPluginIndex() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh repositories")
                        }
                    }

                    when {
                        pluginsLoading -> {
                            Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                                CircularProgressIndicator()
                            }
                        }

                        pluginsError != null -> {
                            EmptyStatePanel(
                                title = "Could not load repositories",
                                description = pluginsError ?: "Check your internet connection or repository URL.",
                                icon = Icons.Rounded.Extension,
                                primaryActionLabel = "Retry",
                                onPrimaryAction = { refreshPluginIndex() },
                                secondaryActionLabel = "Manage URLs",
                                onSecondaryAction = onOpenRepositories,
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        filteredPlugins.isEmpty() -> {
                            EmptyStatePanel(
                                title = "No plugins found",
                                description = "Try clearing your search or tap refresh to fetch from your enabled LNReader repositories.",
                                icon = Icons.Rounded.Extension,
                                primaryActionLabel = "Refresh",
                                onPrimaryAction = { refreshPluginIndex() },
                                modifier = Modifier.fillMaxSize()
                            )
                        }

                        else -> {
                            LazyColumn(
                                contentPadding = PaddingValues(horizontal = 16.dp, vertical = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                items(filteredPlugins.take(150), key = { it.id }) { plugin ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .clip(RoundedCornerShape(14.dp))
                                            .clickable {
                                                if (plugin.site.isNotBlank()) {
                                                    onOpenWebView(plugin.name, plugin.site)
                                                }
                                            }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (plugin.iconUrl.isNotBlank()) {
                                                AsyncImage(
                                                    model = plugin.iconUrl,
                                                    contentDescription = plugin.name,
                                                    modifier = Modifier
                                                        .size(40.dp)
                                                        .clip(RoundedCornerShape(10.dp))
                                                )
                                            } else {
                                                Surface(
                                                    shape = RoundedCornerShape(10.dp),
                                                    color = MaterialTheme.colorScheme.primaryContainer,
                                                    modifier = Modifier.size(40.dp)
                                                ) {
                                                    Box(contentAlignment = Alignment.Center) {
                                                        Text(
                                                            plugin.name.take(1).uppercase(),
                                                            style = MaterialTheme.typography.titleMedium
                                                        )
                                                    }
                                                }
                                            }
                                            Spacer(modifier = Modifier.width(12.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    text = plugin.name,
                                                    style = MaterialTheme.typography.titleSmall,
                                                    maxLines = 1,
                                                    overflow = TextOverflow.Ellipsis
                                                )
                                                Text(
                                                    text = "${plugin.lang} • v${plugin.version}",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                            }
                                            if (plugin.site.isNotBlank()) {
                                                IconButton(
                                                    onClick = { onOpenWebView(plugin.name, plugin.site) }
                                                ) {
                                                    Icon(
                                                        Icons.AutoMirrored.Rounded.OpenInNew,
                                                        contentDescription = "Open source website"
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
            }
        }
    }
}
