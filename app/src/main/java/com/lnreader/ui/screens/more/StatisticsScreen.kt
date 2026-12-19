package com.lnreader.ui.screens.more

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnreader.data.repository.LNReaderRepository
import com.lnreader.ui.components.NovelCoverImage
import com.lnreader.ui.components.formatDuration

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(
    repository: LNReaderRepository,
    onBack: () -> Unit,
    onOpenNovel: (Long) -> Unit
) {
    val novels by repository.libraryNovels.collectAsStateWithLifecycle(initialValue = emptyList())
    val sourcesCount by repository.sourcesCount.collectAsStateWithLifecycle(initialValue = 0)
    val topByTime by repository.topNovelsByTime.collectAsStateWithLifecycle(initialValue = emptyList())

    val totalChapters = remember(novels) { novels.sumOf { it.totalChapters } }
    val unreadChapters = remember(novels) { novels.sumOf { it.chaptersUnread } }
    val downloadedChapters = remember(novels) { novels.sumOf { it.chaptersDownloaded } }
    val readChapters = (totalChapters - unreadChapters).coerceAtLeast(0)
    val totalTimeSeconds = remember(topByTime) { topByTime.sumOf { it.timeSpent } }

    val statusDistribution = remember(novels) {
        novels.groupBy { it.status.ifBlank { "Unknown" } }
            .mapValues { it.value.size }
            .entries
            .sortedByDescending { it.value }
    }

    val genreCounts = remember(novels) {
        val map = mutableMapOf<String, Int>()
        novels.forEach { n ->
            n.genres?.split(",")?.map { it.trim() }?.filter { it.isNotEmpty() }?.forEach { g ->
                map[g] = (map[g] ?: 0) + 1
            }
        }
        map.entries.sortedByDescending { it.value }.take(8)
    }

    val chartColors = listOf(
        MaterialTheme.colorScheme.primary,
        MaterialTheme.colorScheme.secondary,
        MaterialTheme.colorScheme.tertiary,
        Color(0xFFE57373),
        Color(0xFF81C784),
        Color(0xFF9575CD)
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Statistics") },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Rounded.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    StatMiniCard("Novels", novels.size.toString(), Modifier.weight(1f))
                    StatMiniCard("Sources", sourcesCount.toString(), Modifier.weight(1f))
                    StatMiniCard("Time", formatDuration(totalTimeSeconds), Modifier.weight(1f))
                }
            }

            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text("Chapters overview", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(10.dp))
                        val progress = if (totalChapters > 0) readChapters.toFloat() / totalChapters else 0f
                        LinearProgressIndicator(
                            progress = { progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(5.dp))
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("Read: $readChapters", style = MaterialTheme.typography.bodySmall)
                            Text("Unread: $unreadChapters", style = MaterialTheme.typography.bodySmall)
                            Text("Offline: $downloadedChapters", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            if (statusDistribution.isNotEmpty()) {
                item {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(16.dp)) {
                            Text("Status distribution", style = MaterialTheme.typography.titleMedium)
                            Spacer(modifier = Modifier.height(14.dp))
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(20.dp)
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.size(120.dp)
                                ) {
                                    val total = statusDistribution.sumOf { it.value }.coerceAtLeast(1)
                                    Canvas(modifier = Modifier.fillMaxSize()) {
                                        val strokeWidth = 18.dp.toPx()
                                        var startAngle = -90f
                                        statusDistribution.forEachIndexed { idx, entry ->
                                            val sweep = (entry.value.toFloat() / total) * 360f
                                            drawArc(
                                                color = chartColors[idx % chartColors.size],
                                                startAngle = startAngle,
                                                sweepAngle = sweep,
                                                useCenter = false,
                                                topLeft = Offset(strokeWidth / 2, strokeWidth / 2),
                                                size = Size(size.width - strokeWidth, size.height - strokeWidth),
                                                style = Stroke(width = strokeWidth, cap = StrokeCap.Butt)
                                            )
                                            startAngle += sweep
                                        }
                                    }
                                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                        Text(
                                            novels.size.toString(),
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)
                                        )
                                        Text("novels", style = MaterialTheme.typography.labelSmall)
                                    }
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    statusDistribution.forEachIndexed { idx, entry ->
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                modifier = Modifier
                                                    .size(10.dp)
                                                    .clip(CircleShape)
                                                    .background(chartColors[idx % chartColors.size])
                                            )
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(
                                                "${entry.key} (${entry.value})",
                                                style = MaterialTheme.typography.bodySmall
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            if (genreCounts.isNotEmpty()) {
                item {
                    val maxCount = genreCounts.maxOf { it.value }.coerceAtLeast(1)
                    Card(
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Text("Genre distribution", style = MaterialTheme.typography.titleMedium)
                            genreCounts.forEach { (genre, count) ->
                                Column {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Text(genre, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                        Text(count.toString(), style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                    }
                                    Spacer(modifier = Modifier.height(4.dp))
                                    LinearProgressIndicator(
                                        progress = { count.toFloat() / maxCount },
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .height(6.dp)
                                            .clip(RoundedCornerShape(3.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (topByTime.isNotEmpty()) {
                item {
                    Text("Most read novels", style = MaterialTheme.typography.titleMedium)
                }
                items(topByTime, key = { it.id }) { stat ->
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenNovel(stat.id) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            NovelCoverImage(
                                coverUrl = stat.cover,
                                title = stat.name,
                                modifier = Modifier
                                    .width(40.dp)
                                    .height(58.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Text(
                                stat.name,
                                style = MaterialTheme.typography.titleSmall,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Text(
                                formatDuration(stat.timeSpent),
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatMiniCard(label: String, value: String, modifier: Modifier = Modifier) {
    Card(
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow),
        shape = RoundedCornerShape(16.dp),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 14.dp, horizontal = 12.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
