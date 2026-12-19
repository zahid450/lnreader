package com.lnreader.ui.screens.browse

import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnreader.data.remote.GutendexBook
import com.lnreader.data.remote.GutendexService
import com.lnreader.data.repository.LNReaderRepository
import com.lnreader.ui.components.EmptyStatePanel
import com.lnreader.ui.components.NovelCoverImage
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GlobalSearchScreen(
    initialQuery: String,
    repository: LNReaderRepository,
    onBack: () -> Unit,
    onOpenNovel: (Long) -> Unit
) {
    val scope = rememberCoroutineScope()
    val libraryNovels by repository.libraryNovels.collectAsStateWithLifecycle(initialValue = emptyList())
    var query by rememberSaveable { mutableStateOf(initialQuery) }
    var hasResultsOnly by rememberSaveable { mutableStateOf(false) }
    var isSearching by remember { mutableStateOf(false) }
    var remoteBooks by remember { mutableStateOf<List<GutendexBook>>(emptyList()) }
    var searchedOnce by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }

    val matchingLocal = remember(libraryNovels, query) {
        if (query.isBlank()) emptyList()
        else libraryNovels.filter {
            it.name.contains(query, ignoreCase = true) ||
                it.author?.contains(query, ignoreCase = true) == true
        }
    }

    fun runSearch() {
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
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Search across library & sources…") },
                singleLine = true,
                leadingIcon = { Icon(Icons.Rounded.Search, contentDescription = null) },
                trailingIcon = {
                    Row {
                        if (query.isNotEmpty()) {
                            IconButton(onClick = {
                                query = ""
                                remoteBooks = emptyList()
                                searchedOnce = false
                            }) {
                                Icon(Icons.Rounded.Close, contentDescription = "Clear")
                            }
                        }
                        IconButton(onClick = { runSearch() }) {
                            Icon(Icons.Rounded.Search, contentDescription = "Search")
                        }
                    }
                },
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 8.dp)
            )

            if (isSearching) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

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
                    description = "Find novels across your local library and Project Gutenberg simultaneously.",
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
                                Text(
                                    "Your Library (${matchingLocal.size})",
                                    style = MaterialTheme.typography.titleMedium
                                )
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
                                Text(
                                    "Project Gutenberg (${remoteBooks.size})",
                                    style = MaterialTheme.typography.titleMedium
                                )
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
        }
    }
}
