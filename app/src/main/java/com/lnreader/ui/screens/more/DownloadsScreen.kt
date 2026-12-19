package com.lnreader.ui.screens.more

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnreader.data.downloads.BatchDownloadManager
import com.lnreader.data.exporter.BatchEpubExportManager
import com.lnreader.data.repository.LNReaderRepository
import com.lnreader.ui.components.EmptyStatePanel
import com.lnreader.ui.components.NovelCoverImage
import com.lnreader.ui.components.formatBytes
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DownloadsScreen(
    repository: LNReaderRepository,
    downloadManager: BatchDownloadManager,
    exportManager: BatchEpubExportManager,
    onBack: () -> Unit,
    onOpenChapter: (Long, Long) -> Unit,
    onOpenWebView: (title: String, url: String) -> Unit
) {
    val scope = rememberCoroutineScope()
    val downloads by repository.downloadedChapters.collectAsStateWithLifecycle(initialValue = emptyList())
    val queue by downloadManager.queueFlow.collectAsStateWithLifecycle(initialValue = emptyList())
    val runtime by downloadManager.runtimeState.collectAsStateWithLifecycle()
    val exportState by exportManager.state.collectAsStateWithLifecycle()

    val totalBytes = remember(downloads) { downloads.sumOf { it.sizeBytes } }
    var selectedTab by rememberSaveable { mutableIntStateOf(if (queue.isNotEmpty()) 0 else 1) }
    var confirmClearAll by remember { mutableStateOf(false) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Downloads & Queues")
                        Text(
                            "${queue.size} queued • ${downloads.size} cached (${formatBytes(totalBytes)})",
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
                    if (selectedTab == 0 && queue.isNotEmpty()) {
                        IconButton(onClick = { if (runtime.isPaused) downloadManager.resume() else downloadManager.pause() }) {
                            Icon(
                                imageVector = if (runtime.isPaused) Icons.Rounded.PlayArrow else Icons.Rounded.Pause,
                                contentDescription = if (runtime.isPaused) "Resume queue" else "Pause queue"
                            )
                        }
                        IconButton(onClick = { downloadManager.retryCloudflareBlocked() }) {
                            Icon(Icons.Rounded.Refresh, contentDescription = "Retry blocked or failed")
                        }
                        IconButton(onClick = { downloadManager.clearCompleted() }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Clear completed")
                        }
                    } else if (selectedTab == 1 && downloads.isNotEmpty()) {
                        IconButton(onClick = { confirmClearAll = true }) {
                            Icon(Icons.Rounded.DeleteSweep, contentDescription = "Delete all downloads")
                        }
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
            PrimaryTabRow(selectedTabIndex = selectedTab) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = { Text("Queue (${queue.size})") }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = { Text("Offline (${downloads.size})") }
                )
            }

            if (exportState.isRunning || exportState.summaryVisible) {
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 10.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            if (exportState.isRunning) "Batch EPUB Export (${exportState.processedCount + 1}/${exportState.totalCount}): ${exportState.currentNovelName}"
                            else "EPUB Export Complete — Succeeded: ${exportState.succeeded} • Skipped: ${exportState.skipped} • Failed: ${exportState.failed}",
                            style = MaterialTheme.typography.titleSmall
                        )
                        if (exportState.isRunning) {
                            LinearProgressIndicator(
                                progress = { exportState.currentProgress.coerceIn(0f, 1f) },
                                modifier = Modifier.fillMaxWidth()
                            )
                        } else {
                            TextButton(onClick = { exportManager.dismissSummary() }) { Text("Dismiss") }
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                if (runtime.waitingForWifi) {
                    Surface(
                        color = MaterialTheme.colorScheme.tertiaryContainer,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text(
                            "Paused — waiting for Wi-Fi connection (configurable in AI & Automation settings).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onTertiaryContainer,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                if (queue.isEmpty()) {
                    EmptyStatePanel(
                        title = "Queue is empty",
                        description = "Long-press novels in Library to batch download, or save a novel to auto-queue unread chapters.",
                        icon = Icons.Rounded.DownloadDone,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        items(queue, key = { it.id }) { item ->
                            val statusColor = when (item.status) {
                                "SUCCEEDED" -> MaterialTheme.colorScheme.primary
                                "SKIPPED" -> MaterialTheme.colorScheme.secondary
                                "CLOUDFLARE_BLOCKED" -> MaterialTheme.colorScheme.tertiary
                                "FAILED" -> MaterialTheme.colorScheme.error
                                else -> MaterialTheme.colorScheme.onSurfaceVariant
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(12.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        NovelCoverImage(
                                            coverUrl = item.novelCover,
                                            title = item.novelName,
                                            modifier = Modifier
                                                .width(40.dp)
                                                .height(58.dp)
                                        )
                                        Spacer(modifier = Modifier.width(12.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(item.novelName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                            Text(
                                                text = item.status.replace('_', ' '),
                                                style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.SemiBold),
                                                color = statusColor
                                            )
                                            Text(
                                                text = "${item.completedChapters}/${item.totalChapters} chapters" +
                                                    (if (item.autoExportAfter) " • Auto-EPUB" else ""),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        IconButton(onClick = { downloadManager.removeItem(item.id) }) {
                                            Icon(Icons.Rounded.DeleteOutline, contentDescription = "Remove from queue")
                                        }
                                    }
                                    if (!item.errorMessage.isNullOrBlank()) {
                                        Text(item.errorMessage, style = MaterialTheme.typography.bodySmall, color = statusColor)
                                    }
                                    if (item.status == "CLOUDFLARE_BLOCKED" && !item.challengedUrl.isNullOrBlank()) {
                                        Button(
                                            onClick = { onOpenWebView("Verify ${item.novelName}", item.challengedUrl) }
                                        ) {
                                            Text("Open WebView to Verify")
                                        }
                                    }
                                    if (item.status == "RUNNING") {
                                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                                    }
                                }
                            }
                        }
                    }
                }
            } else {
                if (downloads.isEmpty()) {
                    EmptyStatePanel(
                        title = "No offline chapters",
                        description = "Imported books and fetched Gutenberg chapters stored locally will appear here.",
                        icon = Icons.Rounded.DownloadDone,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    LazyColumn(
                        contentPadding = PaddingValues(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(downloads, key = { it.chapterId }) { item ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surfaceContainerLow,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenChapter(item.novelId, item.chapterId) }
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    NovelCoverImage(
                                        coverUrl = item.novelCover,
                                        title = item.novelName,
                                        modifier = Modifier
                                            .width(40.dp)
                                            .height(58.dp)
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.novelName, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(item.chapterName, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(formatBytes(item.sizeBytes), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.outline)
                                    }
                                    IconButton(
                                        onClick = {
                                            scope.launch {
                                                repository.deleteDownloadedChapters(listOf(item.chapterId), setOf(item.novelId))
                                            }
                                        }
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete cached chapter")
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (confirmClearAll) {
        AlertDialog(
            onDismissRequest = { confirmClearAll = false },
            title = { Text("Remove all offline chapters?") },
            text = { Text("This clears the cached chapter text for ${downloads.size} chapters.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClearAll = false
                    scope.launch {
                        repository.deleteDownloadedChapters(
                            downloads.map { it.chapterId },
                            downloads.map { it.novelId }.toSet()
                        )
                    }
                }) { Text("Delete all", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { confirmClearAll = false }) { Text("Cancel") }
            }
        )
    }
}
