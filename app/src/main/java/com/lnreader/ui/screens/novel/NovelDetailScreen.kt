package com.lnreader.ui.screens.novel

import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Bookmark
import androidx.compose.material.icons.rounded.BookmarkBorder
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DoneAll
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FilterList
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SwapVert
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.AssistChip
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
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
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.blur
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnreader.data.downloads.BatchDownloadManager
import com.lnreader.data.local.ChapterEntity
import com.lnreader.data.remote.CloudflareDetector
import com.lnreader.data.remote.GutendexService
import com.lnreader.data.repository.LNReaderRepository
import com.lnreader.ui.components.CloudflareAlertBanner
import com.lnreader.ui.components.NovelCoverImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NovelDetailScreen(
    novelId: Long,
    repository: LNReaderRepository,
    downloadManager: BatchDownloadManager,
    onBack: () -> Unit,
    onOpenChapter: (novelId: Long, chapterId: Long) -> Unit,
    onOpenWebView: (title: String, url: String) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val novel by repository.observeNovel(novelId).collectAsStateWithLifecycle(initialValue = null)
    val chapters by repository.observeChapters(novelId).collectAsStateWithLifecycle(initialValue = emptyList())
    val allCategories by repository.categoriesWithCount.collectAsStateWithLifecycle(initialValue = emptyList())
    val assignedCatIds by repository.observeNovelCategoryIds(novelId).collectAsStateWithLifecycle(initialValue = emptyList())
    val activeChallenge by CloudflareDetector.activeChallenge.collectAsStateWithLifecycle()

    var isSyncing by remember { mutableStateOf(false) }
    var syncError by remember { mutableStateOf<String?>(null) }
    var summaryExpanded by rememberSaveable { mutableStateOf(false) }
    var sortDescending by rememberSaveable { mutableStateOf(false) }
    var filterUnreadOnly by rememberSaveable { mutableStateOf(false) }
    var filterBookmarkedOnly by rememberSaveable { mutableStateOf(false) }
    var showCategoryDialog by remember { mutableStateOf(false) }
    var showDeleteDialog by remember { mutableStateOf(false) }

    // Auto-fetch chapters from Project Gutenberg on first visit if empty
    LaunchedEffect(novel?.id, chapters.isEmpty()) {
        val currentNovel = novel ?: return@LaunchedEffect
        if (!currentNovel.isLocal && currentNovel.pluginId == GutendexService.PLUGIN_ID && chapters.isEmpty() && !isSyncing && syncError == null) {
            isSyncing = true
            runCatching {
                repository.syncGutenbergChapters(currentNovel.id)
            }.onFailure { err ->
                syncError = err.message ?: "Failed to load chapters."
            }
            isSyncing = false
        }
    }

    val displayedChapters = remember(chapters, sortDescending, filterUnreadOnly, filterBookmarkedOnly) {
        val filtered = chapters.filter { ch ->
            (!filterUnreadOnly || ch.unread) && (!filterBookmarkedOnly || ch.bookmark)
        }
        if (sortDescending) filtered.reversed() else filtered
    }

    val nextUnreadChapter: ChapterEntity? = remember(chapters) {
        chapters.firstOrNull { it.unread } ?: chapters.firstOrNull()
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        novel?.name ?: "Novel",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    val n = novel
                    if (n != null && !n.isLocal && n.pluginId == GutendexService.PLUGIN_ID) {
                        IconButton(
                            onClick = {
                                scope.launch {
                                    isSyncing = true
                                    syncError = null
                                    runCatching { repository.syncGutenbergChapters(n.id, forceRefresh = true) }
                                        .onFailure { err ->
                                            syncError = err.message
                                            Toast.makeText(context, err.message ?: "Refresh failed", Toast.LENGTH_SHORT).show()
                                        }
                                    isSyncing = false
                                }
                            }
                        ) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Refresh chapters")
                        }
                        IconButton(
                            onClick = {
                                onOpenWebView(n.name, "https://www.gutenberg.org/ebooks/${n.path}")
                            }
                        ) {
                            Icon(Icons.Rounded.Public, contentDescription = "Open source page")
                        }
                    }
                    if (n != null && n.isLocal) {
                        IconButton(onClick = { showDeleteDialog = true }) {
                            Icon(Icons.Rounded.Delete, contentDescription = "Delete local novel")
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.surface.copy(alpha = 0.92f)
                )
            )
        },
        floatingActionButton = {
            if (nextUnreadChapter != null) {
                ExtendedFloatingActionButton(
                    onClick = { onOpenChapter(novelId, nextUnreadChapter.id) },
                    icon = { Icon(Icons.Rounded.PlayArrow, contentDescription = null) },
                    text = {
                        Text(if (chapters.any { !it.unread }) "Continue" else "Start reading")
                    },
                    modifier = Modifier.testTag("novel_continue_reading_fab")
                )
            }
        }
    ) { padding ->
        val currentNovel = novel
        if (currentNovel == null) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                CircularProgressIndicator()
            }
            return@Scaffold
        }

        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(bottom = 96.dp)
        ) {
            item {
                CloudflareAlertBanner(
                    challenge = activeChallenge,
                    onOpenWebView = onOpenWebView,
                    onDismiss = { CloudflareDetector.dismiss() }
                )
            }
            // Hero Header
            item {
                Box(modifier = Modifier.fillMaxWidth()) {
                    NovelCoverImage(
                        coverUrl = currentNovel.cover,
                        title = currentNovel.name,
                        contentDescription = null,
                        modifier = Modifier
                            .matchParentSize()
                            .blur(20.dp)
                            .alpha(0.28f)
                    )
                    Box(
                        modifier = Modifier
                            .matchParentSize()
                            .background(
                                Brush.verticalGradient(
                                    listOf(
                                        MaterialTheme.colorScheme.surface.copy(alpha = 0.55f),
                                        MaterialTheme.colorScheme.surface
                                    )
                                )
                            )
                    )
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalAlignment = Alignment.Bottom
                    ) {
                        NovelCoverImage(
                            coverUrl = currentNovel.cover,
                            title = currentNovel.name,
                            modifier = Modifier
                                .width(116.dp)
                                .aspectRatio(2f / 3f)
                        )
                        Spacer(modifier = Modifier.width(16.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = currentNovel.name,
                                style = MaterialTheme.typography.headlineSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (!currentNovel.author.isNullOrBlank()) {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = currentNovel.author,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(
                                color = MaterialTheme.colorScheme.primaryContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = "${currentNovel.status} • ${if (currentNovel.isLocal) "Local" else "Gutenberg"}",
                                    style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                )
                            }
                        }
                    }
                }
            }

            // Action row
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                    horizontalArrangement = Arrangement.SpaceEvenly
                ) {
                    NovelActionButton(
                        icon = if (currentNovel.inLibrary) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        label = if (currentNovel.inLibrary) "In library" else "Add",
                        highlighted = currentNovel.inLibrary,
                        onClick = {
                            scope.launch {
                                val added = repository.toggleNovelInLibrary(currentNovel.id)
                                if (added && !currentNovel.isLocal) {
                                    val queueMsg = downloadManager.enqueueNovels(
                                        listOf(currentNovel.id),
                                        triggeredByAutoAdd = true
                                    )
                                    val toastText = if (queueMsg.isNotBlank()) "Added • $queueMsg" else "Added to library"
                                    Toast.makeText(context, toastText, Toast.LENGTH_SHORT).show()
                                } else {
                                    Toast.makeText(
                                        context,
                                        if (added) "Added to library" else "Removed from library",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                }
                            }
                        }
                    )
                    NovelActionButton(
                        icon = Icons.Rounded.Download,
                        label = "Download",
                        highlighted = false,
                        onClick = {
                            scope.launch {
                                val msg = downloadManager.enqueueNovels(listOf(currentNovel.id))
                                Toast.makeText(context, msg, Toast.LENGTH_SHORT).show()
                            }
                        }
                    )
                    NovelActionButton(
                        icon = Icons.Rounded.FolderCopy,
                        label = "Categories",
                        highlighted = false,
                        onClick = { showCategoryDialog = true }
                    )
                    NovelActionButton(
                        icon = Icons.Rounded.DoneAll,
                        label = "Read all",
                        highlighted = false,
                        onClick = {
                            scope.launch {
                                repository.markChaptersRead(
                                    currentNovel.id,
                                    chapters.map { it.id },
                                    read = true
                                )
                            }
                        }
                    )
                }
            }

            // Summary & genres
            if (!currentNovel.summary.isNullOrBlank()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { summaryExpanded = !summaryExpanded }
                            .animateContentSize()
                            .padding(horizontal = 16.dp, vertical = 6.dp)
                    ) {
                        Text(
                            text = currentNovel.summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = if (summaryExpanded) 40 else 4,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (summaryExpanded) "Show less" else "Read more",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }
            }

            val genresList = currentNovel.genres
                ?.split(",")
                ?.map { it.trim() }
                ?.filter { it.isNotEmpty() }
                .orEmpty()
            if (genresList.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier
                            .horizontalScroll(rememberScrollState())
                            .padding(horizontal = 16.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        genresList.forEach { g ->
                            AssistChip(onClick = {}, label = { Text(g) })
                        }
                    }
                }
            }

            // Chapters header + filters
            item {
                Spacer(modifier = Modifier.height(6.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "${displayedChapters.size} Chapters",
                        style = MaterialTheme.typography.titleMedium,
                        modifier = Modifier.weight(1f)
                    )
                    IconButton(onClick = { sortDescending = !sortDescending }) {
                        Icon(
                            Icons.Rounded.SwapVert,
                            contentDescription = "Toggle sort order",
                            tint = if (sortDescending) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Row(
                    modifier = Modifier
                        .horizontalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = filterUnreadOnly,
                        onClick = { filterUnreadOnly = !filterUnreadOnly },
                        label = { Text("Unread") },
                        leadingIcon = if (filterUnreadOnly) {
                            { Icon(Icons.Rounded.Check, null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                    FilterChip(
                        selected = filterBookmarkedOnly,
                        onClick = { filterBookmarkedOnly = !filterBookmarkedOnly },
                        label = { Text("Bookmarked") },
                        leadingIcon = if (filterBookmarkedOnly) {
                            { Icon(Icons.Rounded.Bookmark, null, modifier = Modifier.size(16.dp)) }
                        } else null
                    )
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            if (isSyncing && chapters.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(32.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        CircularProgressIndicator()
                        Text("Fetching & splitting chapters…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            } else if (syncError != null && chapters.isEmpty()) {
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.FilterList, null, tint = MaterialTheme.colorScheme.error)
                        Text(syncError ?: "", color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = {
                            scope.launch {
                                isSyncing = true
                                syncError = null
                                runCatching { repository.syncGutenbergChapters(currentNovel.id, forceRefresh = true) }
                                    .onFailure { syncError = it.message }
                                isSyncing = false
                            }
                        }) { Text("Retry") }
                    }
                }
            } else {
                items(displayedChapters, key = { it.id }) { chapter ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onOpenChapter(currentNovel.id, chapter.id) }
                            .padding(horizontal = 16.dp, vertical = 12.dp)
                            .alpha(if (chapter.unread) 1f else 0.56f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = chapter.name,
                                style = MaterialTheme.typography.bodyLarge.copy(
                                    fontWeight = if (chapter.unread) FontWeight.Medium else FontWeight.Normal
                                ),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                if (!chapter.releaseTime.isNullOrBlank()) {
                                    Text(
                                        text = chapter.releaseTime,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                                if ((chapter.progress ?: 0) in 1..99) {
                                    Text(
                                        text = "${chapter.progress}% read",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.primary
                                    )
                                }
                            }
                        }
                        if (chapter.isDownloaded) {
                            Icon(
                                Icons.Rounded.DownloadDone,
                                contentDescription = "Downloaded",
                                tint = MaterialTheme.colorScheme.tertiary,
                                modifier = Modifier
                                    .size(18.dp)
                                    .padding(end = 2.dp)
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    repository.toggleChapterBookmark(chapter.id, !chapter.bookmark)
                                }
                            }
                        ) {
                            Icon(
                                imageVector = if (chapter.bookmark) Icons.Rounded.Bookmark else Icons.Rounded.BookmarkBorder,
                                contentDescription = "Toggle bookmark",
                                tint = if (chapter.bookmark) MaterialTheme.colorScheme.secondary
                                else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        IconButton(
                            onClick = {
                                scope.launch {
                                    repository.markChaptersRead(
                                        currentNovel.id,
                                        listOf(chapter.id),
                                        read = chapter.unread
                                    )
                                }
                            }
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.CheckCircle,
                                contentDescription = if (chapter.unread) "Mark read" else "Mark unread",
                                tint = if (!chapter.unread) MaterialTheme.colorScheme.primary
                                else MaterialTheme.colorScheme.outlineVariant
                            )
                        }
                    }
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f),
                        modifier = Modifier.padding(horizontal = 16.dp)
                    )
                }
            }
        }
    }

    if (showCategoryDialog) {
        var selection by remember(assignedCatIds) { mutableStateOf(assignedCatIds.toSet()) }
        AlertDialog(
            onDismissRequest = { showCategoryDialog = false },
            title = { Text("Assign categories") },
            text = {
                Column {
                    allCategories.forEach { cat ->
                        val checked = cat.id in selection
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable {
                                    selection = if (checked) selection - cat.id else selection + cat.id
                                }
                                .padding(vertical = 8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(checked = checked, onCheckedChange = null)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(cat.name)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    showCategoryDialog = false
                    scope.launch { repository.setNovelCategories(novelId, selection) }
                }) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showCategoryDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showDeleteDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteDialog = false },
            title = { Text("Delete local novel?") },
            text = { Text("This removes the imported book and all of its stored chapters from your device.") },
            confirmButton = {
                TextButton(onClick = {
                    showDeleteDialog = false
                    scope.launch {
                        repository.deleteLocalNovel(novelId)
                        onBack()
                    }
                }) {
                    Text("Delete", color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteDialog = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun NovelActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    label: String,
    highlighted: Boolean,
    onClick: () -> Unit
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = if (highlighted) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
