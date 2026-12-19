package com.lnreader.ui.screens.more

import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.lnreader.data.ai.LNReaderAiService
import com.lnreader.data.preferences.AppSettings
import com.lnreader.data.preferences.AutoDownloadScope
import com.lnreader.data.preferences.DefaultAiSettings
import com.lnreader.data.preferences.SettingsDataStore
import com.lnreader.data.repository.LNReaderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AiSettingsScreen(
    repository: LNReaderRepository,
    settingsStore: SettingsDataStore,
    settings: AppSettings,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val cachedCount by repository.translationCount.collectAsStateWithLifecycle(initialValue = 0)

    var testingConnection by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf<String?>(null) }
    var testSucceeded by remember { mutableStateOf<Boolean?>(null) }
    var promptDraft by remember(settings.aiTranslationPrompt) { mutableStateOf(settings.aiTranslationPrompt) }

    val folderPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            runCatching {
                context.contentResolver.takePersistableUriPermission(
                    uri,
                    android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or
                        android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                )
            }
            scope.launch {
                settingsStore.update { it.copy(epubExportTreeUri = uri.toString()) }
                Toast.makeText(context, "EPUB export folder saved.", Toast.LENGTH_SHORT).show()
            }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("AI & Automation") },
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
            // Built-in Gemini Status Card (NO API key entry required)
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f)
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.Rounded.AutoAwesome,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Built-in Gemini Engine",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.SemiBold)
                                )
                                Text(
                                    "Firebase AI Logic • No API key or login needed",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                        if (testStatus != null) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                if (testSucceeded == true) {
                                    Icon(
                                        Icons.Rounded.CheckCircle,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.primary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Text(
                                    text = testStatus.orEmpty(),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (testSucceeded == false) MaterialTheme.colorScheme.error
                                    else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                        Button(
                            onClick = {
                                scope.launch {
                                    testingConnection = true
                                    testStatus = null
                                    testSucceeded = null
                                    try {
                                        val res = LNReaderAiService.testConnection()
                                        testSucceeded = true
                                        testStatus = "Connected (${res.modelUsed}) in ${res.latencyMs}ms"
                                    } catch (e: CancellationException) {
                                        throw e
                                    } catch (e: Exception) {
                                        testSucceeded = false
                                        testStatus = e.localizedMessage ?: "AI connection check failed."
                                    } finally {
                                        testingConnection = false
                                    }
                                }
                            },
                            enabled = !testingConnection,
                            modifier = Modifier.testTag("ai_test_connection_button")
                        ) {
                            if (testingConnection) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(16.dp),
                                    strokeWidth = 2.dp,
                                    color = MaterialTheme.colorScheme.onPrimary
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Testing…")
                            } else {
                                Text("Test AI Connection")
                            }
                        }
                    }
                }
            }

            // Default Target Language
            item {
                Text("Default translation language", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DefaultAiSettings.SUPPORTED_LANGUAGES.forEach { lang ->
                        FilterChip(
                            selected = settings.aiTargetLanguage.equals(lang, ignoreCase = true),
                            onClick = { scope.launch { settingsStore.update { it.copy(aiTargetLanguage = lang) } } },
                            label = { Text(lang) }
                        )
                    }
                }
            }

            // Custom Translation Prompt
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Custom translation prompt", style = MaterialTheme.typography.titleMedium)
                    TextButton(onClick = {
                        promptDraft = DefaultAiSettings.DEFAULT_TRANSLATION_PROMPT
                        scope.launch {
                            settingsStore.update { it.copy(aiTranslationPrompt = DefaultAiSettings.DEFAULT_TRANSLATION_PROMPT) }
                        }
                    }) {
                        Icon(Icons.Rounded.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Reset")
                    }
                }
                OutlinedTextField(
                    value = promptDraft,
                    onValueChange = { promptDraft = it },
                    minLines = 3,
                    maxLines = 6,
                    supportingText = { Text("Use {targetLanguage} where the chosen language should be inserted.") },
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedButton(
                    onClick = {
                        scope.launch {
                            settingsStore.update { it.copy(aiTranslationPrompt = promptDraft.trim()) }
                            Toast.makeText(context, "Translation prompt saved.", Toast.LENGTH_SHORT).show()
                        }
                    }
                ) {
                    Text("Save prompt")
                }
            }

            // Translation Cache
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Cached chapter translations", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "$cachedCount chapter(s) stored offline",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        enabled = cachedCount > 0,
                        onClick = {
                            scope.launch {
                                repository.clearAllTranslations()
                                Toast.makeText(context, "Translation cache cleared.", Toast.LENGTH_SHORT).show()
                            }
                        }
                    ) {
                        Icon(Icons.Rounded.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Clear")
                    }
                }
            }

            // Auto-Download & Batch EPUB Export settings
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(10.dp))
                Text("Auto-Download & Batch Export", style = MaterialTheme.typography.titleMedium)
            }

            item {
                AiSwitchRow(
                    title = "Auto-download on Heart / Save",
                    subtitle = "Automatically queue chapters when adding a novel to Library",
                    checked = settings.autoDownloadOnAdd,
                    onToggle = { v -> scope.launch { settingsStore.update { it.copy(autoDownloadOnAdd = v) } } }
                )
            }

            item {
                Text("Auto-download scope", style = MaterialTheme.typography.labelLarge)
                Spacer(modifier = Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    AutoDownloadScope.entries.forEach { scopeOption ->
                        FilterChip(
                            selected = settings.autoDownloadScope == scopeOption,
                            onClick = { scope.launch { settingsStore.update { it.copy(autoDownloadScope = scopeOption) } } },
                            label = { Text(scopeOption.label) }
                        )
                    }
                }
            }

            item {
                AiSwitchRow(
                    title = "Wi-Fi only downloads",
                    subtitle = "Pause queued downloads when on mobile data",
                    checked = settings.autoDownloadWifiOnly,
                    onToggle = { v -> scope.launch { settingsStore.update { it.copy(autoDownloadWifiOnly = v) } } }
                )
            }

            item {
                AiSwitchRow(
                    title = "Auto-export EPUB after download",
                    subtitle = "Chain finished downloads directly into your SAF EPUB export folder",
                    checked = settings.autoExportEpubAfterDownload,
                    onToggle = { v -> scope.launch { settingsStore.update { it.copy(autoExportEpubAfterDownload = v) } } }
                )
            }

            item {
                AiSwitchRow(
                    title = "Skip existing EPUB files",
                    subtitle = "Avoid overwriting previously exported EPUBs in the destination folder",
                    checked = settings.epubExportSkipExisting,
                    onToggle = { v -> scope.launch { settingsStore.update { it.copy(epubExportSkipExisting = v) } } }
                )
            }

            item {
                OutlinedButton(
                    onClick = { folderPicker.launch(null) },
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Icon(Icons.Rounded.FolderOpen, contentDescription = null)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        if (settings.epubExportTreeUri.isBlank()) "Choose EPUB Export Folder (SAF)"
                        else "Change EPUB Export Folder"
                    )
                }
            }
        }
    }
}

@Composable
private fun AiSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(modifier = Modifier.width(12.dp))
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}
