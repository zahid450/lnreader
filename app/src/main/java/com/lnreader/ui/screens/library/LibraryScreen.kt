package com.lnreader.ui.screens.library

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.PushPin
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SelectAll
import androidx.compose.material.icons.rounded.UploadFile
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.TextButton
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SecondaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnreader.R
import com.lnreader.data.downloads.BatchDownloadManager
import com.lnreader.data.exporter.BatchEpubExportManager
import com.lnreader.data.exporter.ExportItemStatus
import com.lnreader.data.importer.BookImporter
import com.lnreader.data.local.CategoryWithCount
import com.lnreader.data.local.NovelCategoryEntity
import com.lnreader.data.local.NovelEntity
import com.lnreader.data.preferences.AppSettings
import com.lnreader.data.preferences.LibraryDisplayMode
import com.lnreader.data.preferences.LibrarySortOrder
import com.lnreader.data.preferences.SettingsDataStore
import com.lnreader.data.repository.LNReaderRepository
import com.lnreader.ui.components.CoverBadgeRow
import com.lnreader.ui.components.EmptyStatePanel
import com.lnreader.ui.components.NovelCoverImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun LibraryScreen(
    repository: LNReaderRepository,
    settingsStore: SettingsDataStore,
    settings: AppSettings,
    downloadManager: BatchDownloadManager,
    exportManager: BatchEpubExportManager,
    onOpenNovel: (Long) -> Unit,
    onOpenBrowse: () -> Unit,
    onOpenCategories: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allNovels by repository.libraryNovels.collectAsStateWithLifecycle(initialValue = emptyList())
    val categories by repository.categoriesWithCount.collectAsStateWithLifecycle(initialValue = emptyList())
    val links by repository.allNovelCategories.collectAsStateWithLifecycle(initialValue = emptyList())
    val exportState by exportManager.state.collectAsStateWithLifecycle()

    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var showFilterSheet by remember { mutableStateOf(false) }
    var showOverflowMenu by remember { mutableStateOf(false) }
    var isImporting by remember { mutableStateOf(false) }
    var selectedIds by remember { mutableStateOf<Set<Long>>(emptySet()) }
    val selectionMode = selectedIds.isNotEmpty()

    // Filters
    var filterDownloaded by rememberSaveable { mutableStateOf(false) }
    var filterUnread by rememberSaveable { mutableStateOf(false) }
    var filterStarted by rememberSaveable { mutableStateOf(false) }
    var filterCompleted by rememberSaveable { mutableStateOf(false) }

    var selectedCategoryIndex by rememberSaveable { mutableIntStateOf(0) }

    val exportFolderLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null && selectedIds.isNotEmpty()) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            val idsToExport = selectedIds.toList()
            selectedIds = emptySet()
            scope.launch { settingsStore.update { it.copy(epubExportTreeUri = uri.toString()) } }
            exportManager.enqueueBatchExport(
                novelIds = idsToExport,
                treeUri = uri,
                skipExisting = settings.epubExportSkipExisting
            )
        }
    }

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
                    Toast.makeText(
                        context,
                        err.message ?: "Failed to import book.",
                        Toast.LENGTH_LONG
                    ).show()
                }
                isImporting = false
            }
        }
    }

    val safeIndex = selectedCategoryIndex.coerceIn(0, (categories.size - 1).coerceAtLeast(0))
    val activeCategory: CategoryWithCount? = categories.getOrNull(safeIndex)

    val linksByCat = remember(links) {
        links.groupBy { it.categoryId }
    }

    val displayedNovels = remember(
        allNovels,
        activeCategory,
        linksByCat,
        searchQuery,
        filterDownloaded,
        filterUnread,
        filterStarted,
        filterCompleted,
        settings.downloadedOnlyMode,
        settings.sortOrder
    ) {
        val catLinks = activeCategory?.let { linksByCat[it.id].orEmpty() }.orEmpty()
        val catNovelIds = catLinks.map { it.novelId }.toSet()
        val pinnedIds = catLinks.filter { it.pinned }.map { it.novelId }.toSet()

        val filtered = allNovels.filter { novel ->
            val inCat = activeCategory == null || categories.size <= 1 || novel.id in catNovelIds ||
                (activeCategory.id == 1L && links.none { it.novelId == novel.id })
            if (!inCat) return@filter false
            if (searchQuery.isNotBlank() && !novel.name.contains(searchQuery, ignoreCase = true) &&
                novel.author?.contains(searchQuery, ignoreCase = true) != true
            ) return@filter false
            if ((filterDownloaded || settings.downloadedOnlyMode) && novel.chaptersDownloaded <= 0 && !novel.isLocal)
                return@filter false
            if (filterUnread && novel.lastReadAt != null) return@filter false
            if (filterStarted && novel.lastReadAt == null) return@filter false
            if (filterCompleted && !novel.status.equals("Completed", ignoreCase = true)) return@filter false
            true
        }

        val sorted = when (settings.sortOrder) {
            LibrarySortOrder.NAME_ASC -> filtered.sortedBy { it.name.lowercase() }
            LibrarySortOrder.NAME_DESC -> filtered.sortedByDescending { it.name.lowercase() }
            LibrarySortOrder.LAST_READ -> filtered.sortedByDescending { it.lastReadAt ?: "" }
            LibrarySortOrder.LAST_UPDATED -> filtered.sortedByDescending { it.lastUpdatedAt ?: "" }
            LibrarySortOrder.UNREAD_DESC -> filtered.sortedByDescending { it.chaptersUnread }
            LibrarySortOrder.TOTAL_DESC -> filtered.sortedByDescending { it.totalChapters }
            LibrarySortOrder.DOWNLOADED_DESC -> filtered.sortedByDescending { it.chaptersDownloaded }
        }
        sorted.sortedByDescending { it.id in pinnedIds }.map { it to (it.id in pinnedIds) }
    }

    val activeFilterCount = listOf(filterDownloaded, filterUnread, filterStarted, filterCompleted).count { it }

    Scaffold(
        topBar = {
            if (selectionMode) {
                TopAppBar(
                    title = { Text("${selectedIds.size} selected") },
                    navigationIcon = {
                        IconButton(onClick = { selectedIds = emptySet() }) {
                            Icon(Icons.Rounded.Close, contentDescription = "Clear selection")
                        }
                    },
                    actions = {
                        IconButton(onClick = {
                            selectedIds = displayedNovels.map { it.first.id }.toSet()
                        }) {
                            Icon(Icons.Rounded.SelectAll, contentDescription = "Select all")
                        }
                        IconButton(
                            onClick = {
                                val ids = selectedIds.toList()
                                selectedIds = emptySet()
                                scope.launch {
                                    val msg = downloadManager.enqueueNovels(ids)
                                    Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                                }
                            },
                            modifier = Modifier.testTag("library_batch_download_button")
                        ) {
                            Icon(Icons.Rounded.Download, contentDescription = "Download selected novels")
                        }
                        IconButton(
                            onClick = {
                                if (settings.epubExportTreeUri.isNotBlank()) {
                                    val ids = selectedIds.toList()
                                    selectedIds = emptySet()
                                    exportManager.enqueueBatchExport(
                                        novelIds = ids,
                                        treeUri = Uri.parse(settings.epubExportTreeUri),
                                        skipExisting = settings.epubExportSkipExisting
                                    )
                                } else {
                                    exportFolderLauncher.launch(null)
                                }
                            },
                            modifier = Modifier.testTag("library_batch_export_button")
                        ) {
                            Icon(Icons.Rounded.FileDownload, contentDescription = "Export selected as EPUB")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer
                    )
                )
            } else {
                TopAppBar(
                    title = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Library",
                                style = MaterialTheme.typography.headlineMedium
                            )
                            if (allNovels.isNotEmpty()) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Surface(
                                    color = MaterialTheme.colorScheme.primaryContainer,
                                    shape = RoundedCornerShape(999.dp)
                                ) {
                                    Text(
                                        text = allNovels.size.toString(),
                                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { searchOpen = !searchOpen },
                            modifier = Modifier.testTag("library_search_button")
                        ) {
                            Icon(
                                imageVector = if (searchOpen) Icons.Rounded.Close else Icons.Rounded.Search,
                                contentDescription = "Search library"
                            )
                        }
                        IconButton(
                            onClick = { showFilterSheet = true },
                            modifier = Modifier.testTag("library_filter_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.FilterList,
                                contentDescription = "Filter and sort",
                                tint = if (activeFilterCount > 0) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.onSurface
                            )
                        }
                        Box {
                            IconButton(onClick = { showOverflowMenu = true }) {
                                Icon(Icons.Rounded.MoreVert, contentDescription = "More options")
                            }
                            DropdownMenu(
                                expanded = showOverflowMenu,
                                onDismissRequest = { showOverflowMenu = false }
                            ) {
                                DropdownMenuItem(
                                    text = { Text("Import EPUB / TXT") },
                                    leadingIcon = { Icon(Icons.Rounded.UploadFile, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        importLauncher.launch(arrayOf("application/epub+zip", "application/epub", "text/plain", "*/*"))
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Select all for batch action") },
                                    leadingIcon = { Icon(Icons.Rounded.SelectAll, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        selectedIds = displayedNovels.map { it.first.id }.toSet()
                                    }
                                )
                                DropdownMenuItem(
                                    text = { Text("Edit categories") },
                                    leadingIcon = { Icon(Icons.Rounded.Add, contentDescription = null) },
                                    onClick = {
                                        showOverflowMenu = false
                                        onOpenCategories()
                                    }
                                )
                            }
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.surface
                    )
                )
            }
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            AnimatedVisibility(visible = searchOpen) {
                OutlinedTextField(
                    value = searchQuery,
                    onValueChange = { searchQuery = it },
                    placeholder = { Text("Search title or author…") },
                    singleLine = true,
                    leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                    trailingIcon = {
                        if (searchQuery.isNotEmpty()) {
                            IconButton(onClick = { searchQuery = "" }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear search")
                            }
                        }
                    },
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                        .testTag("library_search_input")
                )
            }

            if (exportState.isRunning) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                "Exporting EPUB (${exportState.processedCount + 1}/${exportState.totalCount}): ${exportState.currentNovelName}",
                                style = MaterialTheme.typography.labelMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            TextButton(onClick = { exportManager.cancel() }) { Text("Cancel") }
                        }
                        LinearProgressIndicator(
                            progress = { exportState.currentProgress.coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }
            }

            if (settings.downloadedOnlyMode) {
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Downloaded only mode is active",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer,
                        modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp)
                    )
                }
            }

            if (categories.size > 1 && allNovels.isNotEmpty()) {
                PrimaryScrollableTabRow(
                    selectedTabIndex = safeIndex,
                    edgePadding = 12.dp,
                    containerColor = MaterialTheme.colorScheme.surface,
                    divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant) }
                ) {
                    categories.forEachIndexed { index, cat ->
                        val count = allNovels.count { n ->
                            linksByCat[cat.id].orEmpty().any { it.novelId == n.id }
                        }
                        Tab(
                            selected = index == safeIndex,
                            onClick = { selectedCategoryIndex = index },
                            text = {
                                Text(
                                    text = if (count > 0) "${cat.name} ($count)" else cat.name,
                                    maxLines = 1
                                )
                            }
                        )
                    }
                }
            }

            if (isImporting) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.5.dp)
                        Text("Importing book…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }

            if (allNovels.isEmpty()) {
                EmptyStatePanel(
                    title = "Your shelf is quiet",
                    description = "Browse public-domain classics, add an LNReader plugin repository, or import an EPUB or TXT novel to begin reading.",
                    illustrationRes = R.drawable.img_library_empty,
                    primaryActionLabel = "Browse Sources",
                    onPrimaryAction = onOpenBrowse,
                    secondaryActionLabel = "Import Book",
                    onSecondaryAction = {
                        importLauncher.launch(arrayOf("application/epub+zip", "application/epub", "text/plain", "*/*"))
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else if (displayedNovels.isEmpty()) {
                EmptyStatePanel(
                    title = "No matching novels",
                    description = "Try clearing your search or adjusting your active library filters.",
                    primaryActionLabel = "Reset filters",
                    onPrimaryAction = {
                        searchQuery = ""
                        filterDownloaded = false
                        filterUnread = false
                        filterStarted = false
                        filterCompleted = false
                    },
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                when (settings.displayMode) {
                    LibraryDisplayMode.LIST -> {
                        LazyColumn(
                            contentPadding = PaddingValues(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayedNovels, key = { it.first.id }) { (novel, isPinned) ->
                                val isSelected = novel.id in selectedIds
                                LibraryListRow(
                                    novel = novel,
                                    isPinned = isPinned,
                                    isSelected = isSelected,
                                    settings = settings,
                                    onClick = {
                                        if (selectionMode) {
                                            selectedIds = if (isSelected) selectedIds - novel.id else selectedIds + novel.id
                                        } else onOpenNovel(novel.id)
                                    },
                                    onLongClick = {
                                        selectedIds = if (isSelected) selectedIds - novel.id else selectedIds + novel.id
                                    }
                                )
                            }
                        }
                    }

                    LibraryDisplayMode.COMPACT_GRID, LibraryDisplayMode.COMFORTABLE_GRID -> {
                        val minSize = if (settings.displayMode == LibraryDisplayMode.COMPACT_GRID) 108.dp else 148.dp
                        LazyVerticalGrid(
                            columns = GridCells.Adaptive(minSize = minSize),
                            contentPadding = PaddingValues(14.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(displayedNovels, key = { it.first.id }) { (novel, isPinned) ->
                                val isSelected = novel.id in selectedIds
                                LibraryGridCard(
                                    novel = novel,
                                    compact = settings.displayMode == LibraryDisplayMode.COMPACT_GRID,
                                    isPinned = isPinned,
                                    isSelected = isSelected,
                                    settings = settings,
                                    onClick = {
                                        if (selectionMode) {
                                            selectedIds = if (isSelected) selectedIds - novel.id else selectedIds + novel.id
                                        } else onOpenNovel(novel.id)
                                    },
                                    onLongClick = {
                                        selectedIds = if (isSelected) selectedIds - novel.id else selectedIds + novel.id
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showFilterSheet) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { showFilterSheet = false },
            sheetState = sheetState
        ) {
            var tab by remember { mutableIntStateOf(0) }
            Column(modifier = Modifier.padding(bottom = 28.dp)) {
                PrimaryTabRow(selectedTabIndex = tab) {
                    Tab(selected = tab == 0, onClick = { tab = 0 }, text = { Text("Filter") })
                    Tab(selected = tab == 1, onClick = { tab = 1 }, text = { Text("Sort") })
                    Tab(selected = tab == 2, onClick = { tab = 2 }, text = { Text("Display") })
                }
                when (tab) {
                    0 -> Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        FilterChip(
                            selected = filterDownloaded,
                            onClick = { filterDownloaded = !filterDownloaded },
                            label = { Text("Downloaded / Local") },
                            leadingIcon = if (filterDownloaded) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null
                        )
                        FilterChip(
                            selected = filterUnread,
                            onClick = { filterUnread = !filterUnread },
                            label = { Text("Not started yet") },
                            leadingIcon = if (filterUnread) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null
                        )
                        FilterChip(
                            selected = filterStarted,
                            onClick = { filterStarted = !filterStarted },
                            label = { Text("Started reading") },
                            leadingIcon = if (filterStarted) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null
                        )
                        FilterChip(
                            selected = filterCompleted,
                            onClick = { filterCompleted = !filterCompleted },
                            label = { Text("Completed") },
                            leadingIcon = if (filterCompleted) {
                                { Icon(Icons.Rounded.Check, contentDescription = null, modifier = Modifier.size(18.dp)) }
                            } else null
                        )
                    }

                    1 -> Column(modifier = Modifier.padding(vertical = 8.dp)) {
                        LibrarySortOrder.entries.forEach { order ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        scope.launch { settingsStore.update { it.copy(sortOrder = order) } }
                                    }
                                    .padding(horizontal = 20.dp, vertical = 14.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Check,
                                    contentDescription = null,
                                    tint = if (settings.sortOrder == order) MaterialTheme.colorScheme.primary
                                    else Color.Transparent
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Text(order.label, style = MaterialTheme.typography.bodyLarge)
                            }
                        }
                    }

                    2 -> Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text("Display mode", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            LibraryDisplayMode.entries.forEach { mode ->
                                FilterChip(
                                    selected = settings.displayMode == mode,
                                    onClick = {
                                        scope.launch { settingsStore.update { it.copy(displayMode = mode) } }
                                    },
                                    label = { Text(mode.label.substringBefore(" ")) }
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(6.dp))
                        Text("Cover badges", style = MaterialTheme.typography.titleSmall)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            FilterChip(
                                selected = settings.showUnreadBadge,
                                onClick = {
                                    scope.launch { settingsStore.update { it.copy(showUnreadBadge = !it.showUnreadBadge) } }
                                },
                                label = { Text("Unread count") }
                            )
                            FilterChip(
                                selected = settings.showDownloadedBadge,
                                onClick = {
                                    scope.launch { settingsStore.update { it.copy(showDownloadedBadge = !it.showDownloadedBadge) } }
                                },
                                label = { Text("Downloaded") }
                            )
                        }
                    }
                }
            }
        }
    }
    if (exportState.summaryVisible) {
        AlertDialog(
            onDismissRequest = { exportManager.dismissSummary() },
            title = { Text("Batch EPUB Export Summary") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Succeeded: ${exportState.succeeded}  •  Skipped: ${exportState.skipped}  •  Failed: ${exportState.failed}",
                        style = MaterialTheme.typography.titleSmall
                    )
                    exportState.results.take(8).forEach { r ->
                        val color = when (r.status) {
                            ExportItemStatus.SUCCEEDED -> MaterialTheme.colorScheme.primary
                            ExportItemStatus.SKIPPED -> MaterialTheme.colorScheme.tertiary
                            ExportItemStatus.FAILED -> MaterialTheme.colorScheme.error
                        }
                        Text(
                            "${r.status.name}: ${r.novelName} — ${r.detail}",
                            style = MaterialTheme.typography.bodySmall,
                            color = color,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { exportManager.dismissSummary() }) { Text("Close") }
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryGridCard(
    novel: NovelEntity,
    compact: Boolean,
    isPinned: Boolean,
    isSelected: Boolean = false,
    settings: AppSettings,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(if (isSelected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f) else Color.Transparent)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .padding(if (isSelected) 4.dp else 0.dp)
            .testTag("library_novel_${novel.id}")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(2f / 3f)
        ) {
            NovelCoverImage(
                coverUrl = novel.cover,
                title = novel.name,
                modifier = Modifier.fillMaxSize()
            )
            CoverBadgeRow(
                unreadCount = novel.chaptersUnread,
                downloadedCount = novel.chaptersDownloaded,
                showUnread = settings.showUnreadBadge,
                showDownloaded = settings.showDownloadedBadge,
                isPinned = isPinned,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(6.dp)
            )
            if (isSelected) {
                Icon(
                    Icons.Rounded.CheckCircle,
                    contentDescription = "Selected",
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(6.dp)
                        .size(22.dp)
                )
            }
            if (compact) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .background(
                            Brush.verticalGradient(
                                listOf(Color.Transparent, Color.Black.copy(alpha = 0.85f))
                            ),
                            shape = RoundedCornerShape(bottomStart = 10.dp, bottomEnd = 10.dp)
                        )
                        .padding(8.dp)
                ) {
                    Text(
                        text = novel.name,
                        style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.SemiBold),
                        color = Color.White,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
        if (!compact) {
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = novel.name,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (!novel.author.isNullOrBlank()) {
                Text(
                    text = novel.author,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun LibraryListRow(
    novel: NovelEntity,
    isPinned: Boolean,
    isSelected: Boolean = false,
    settings: AppSettings,
    onClick: () -> Unit,
    onLongClick: () -> Unit
) {
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (isSelected) MaterialTheme.colorScheme.primaryContainer
        else MaterialTheme.colorScheme.surfaceContainerLow,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .testTag("library_novel_${novel.id}")
    ) {
        Row(
            modifier = Modifier.padding(10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            NovelCoverImage(
                coverUrl = novel.cover,
                title = novel.name,
                modifier = Modifier
                    .width(50.dp)
                    .height(74.dp)
            )
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (isPinned) {
                        Icon(
                            Icons.Rounded.PushPin,
                            contentDescription = "Pinned",
                            tint = MaterialTheme.colorScheme.secondary,
                            modifier = Modifier
                                .size(14.dp)
                                .padding(end = 4.dp)
                        )
                    }
                    Text(
                        text = novel.name,
                        style = MaterialTheme.typography.titleSmall,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = novel.author ?: novel.pluginId,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(6.dp))
                CoverBadgeRow(
                    unreadCount = novel.chaptersUnread,
                    downloadedCount = novel.chaptersDownloaded,
                    showUnread = settings.showUnreadBadge,
                    showDownloaded = settings.showDownloadedBadge,
                    isPinned = false
                )
            }
            IconButton(onClick = onClick) {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Open novel",
                    tint = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
