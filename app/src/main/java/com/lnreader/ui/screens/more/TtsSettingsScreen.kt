package com.lnreader.ui.screens.more

import android.speech.tts.TextToSpeech
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.lnreader.data.local.PronunciationRuleEntity
import com.lnreader.data.preferences.AppSettings
import com.lnreader.data.preferences.BracketPairConfig
import com.lnreader.data.preferences.DefaultBracketPairs
import com.lnreader.data.preferences.SettingsDataStore
import com.lnreader.data.repository.LNReaderRepository
import com.lnreader.data.tts.TtsTextProcessor
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun TtsSettingsScreen(
    repository: LNReaderRepository,
    settingsStore: SettingsDataStore,
    settings: AppSettings,
    onBack: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val rules by repository.pronunciationRules.collectAsStateWithLifecycle(initialValue = emptyList())
    val bracketPairs = remember(settings.ttsBracketPairsJson) { settings.ttsBracketPairs }

    var previewInput by remember {
        mutableStateOf("The MC entered the Xianxia realm (author note: skip me) and drew his sword 【Skill: Dawn】!")
    }
    val processedPreview = remember(previewInput, settings.ttsBracketSilenceEnabled, bracketPairs, rules) {
        TtsTextProcessor.processForSpeech(
            input = previewInput,
            bracketSilenceEnabled = settings.ttsBracketSilenceEnabled,
            bracketPairs = bracketPairs,
            pronunciationRules = rules
        )
    }

    var showAddRuleDialog by remember { mutableStateOf(false) }
    var editingRule by remember { mutableStateOf<PronunciationRuleEntity?>(null) }
    var showAddPairDialog by remember { mutableStateOf(false) }

    val tts = remember {
        var instance: TextToSpeech? = null
        instance = TextToSpeech(context) { status ->
            if (status == TextToSpeech.SUCCESS) {
                instance?.language = Locale.getDefault()
            }
        }
        instance
    }
    DisposableEffect(Unit) {
        onDispose {
            tts.stop()
            tts.shutdown()
        }
    }

    fun savePairs(updated: List<BracketPairConfig>) {
        scope.launch {
            settingsStore.update { it.copy(ttsBracketPairsJson = DefaultBracketPairs.encode(updated)) }
        }
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("TTS Pronunciation & Brackets") },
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Live Preview Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainerLow)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text("Live Speech Preview", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.SemiBold))
                        OutlinedTextField(
                            value = previewInput,
                            onValueChange = { previewInput = it },
                            label = { Text("Sample text") },
                            minLines = 2,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Surface(
                            color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text("Spoken output:", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = processedPreview.ifBlank { "(Silent — all text skipped)" },
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }
                        Button(
                            onClick = {
                                tts.setSpeechRate(settings.ttsSpeechRate)
                                tts.setPitch(settings.ttsPitch)
                                tts.speak(processedPreview, TextToSpeech.QUEUE_FLUSH, null, "tts_preview")
                            },
                            enabled = processedPreview.isNotBlank()
                        ) {
                            Icon(Icons.Rounded.VolumeUp, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Test Speak")
                        }
                    }
                }
            }

            // Bracket Silence Section
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Bracket silence", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Skip text enclosed inside enabled bracket pairs during TTS playback",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.ttsBracketSilenceEnabled,
                        onCheckedChange = { enabled ->
                            scope.launch { settingsStore.update { it.copy(ttsBracketSilenceEnabled = enabled) } }
                        },
                        modifier = Modifier.testTag("tts_bracket_silence_switch")
                    )
                }
            }

            item {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    bracketPairs.forEach { pair ->
                        FilterChip(
                            selected = pair.enabled,
                            onClick = {
                                savePairs(bracketPairs.map { if (it.id == pair.id) it.copy(enabled = !it.enabled) else it })
                            },
                            label = { Text(pair.label) },
                            trailingIcon = if (pair.isCustom) {
                                {
                                    IconButton(
                                        onClick = { savePairs(bracketPairs.filterNot { it.id == pair.id }) },
                                        modifier = Modifier.size(20.dp)
                                    ) {
                                        Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete custom pair", modifier = Modifier.size(14.dp))
                                    }
                                }
                            } else null
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedButton(
                    onClick = { showAddPairDialog = true },
                    modifier = Modifier.testTag("tts_add_bracket_pair_button")
                ) {
                    Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Add custom bracket pair")
                }
            }

            // Pronunciation Dictionary Section
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Pronunciation dictionary", style = MaterialTheme.typography.titleMedium)
                        Text(
                            "Teach TTS how to pronounce specific words or names",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Button(
                        onClick = {
                            editingRule = null
                            showAddRuleDialog = true
                        },
                        modifier = Modifier.testTag("tts_add_pronunciation_button")
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Add")
                    }
                }
            }

            if (rules.isEmpty()) {
                item {
                    Text(
                        "No pronunciation rules yet. Add examples like \"Xianxia\" → \"Shian-shia\" or \"MC\" → \"protagonist\".",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 8.dp)
                    )
                }
            } else {
                items(rules, key = { it.id }) { rule ->
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Switch(
                                checked = rule.enabled,
                                onCheckedChange = { enabled ->
                                    scope.launch { repository.setPronunciationRuleEnabled(rule.id, enabled) }
                                }
                            )
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${rule.pattern}  →  ${rule.replacement}",
                                    style = MaterialTheme.typography.bodyMedium.copy(fontWeight = FontWeight.Medium)
                                )
                                Text(
                                    listOfNotNull(
                                        if (rule.wholeWord) "Whole word" else null,
                                        if (rule.caseSensitive) "Case sensitive" else "Case insensitive"
                                    ).joinToString(" • "),
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = {
                                editingRule = rule
                                showAddRuleDialog = true
                            }) { Text("Edit") }
                            IconButton(onClick = {
                                scope.launch { repository.deletePronunciationRule(rule.id) }
                            }) {
                                Icon(Icons.Rounded.DeleteOutline, contentDescription = "Delete rule")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddRuleDialog) {
        var pattern by remember(editingRule) { mutableStateOf(editingRule?.pattern.orEmpty()) }
        var replacement by remember(editingRule) { mutableStateOf(editingRule?.replacement.orEmpty()) }
        var wholeWord by remember(editingRule) { mutableStateOf(editingRule?.wholeWord ?: true) }
        var caseSensitive by remember(editingRule) { mutableStateOf(editingRule?.caseSensitive ?: false) }

        AlertDialog(
            onDismissRequest = { showAddRuleDialog = false },
            title = { Text(if (editingRule == null) "Add pronunciation rule" else "Edit pronunciation rule") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = pattern,
                        onValueChange = { pattern = it },
                        label = { Text("Word / phrase") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = replacement,
                        onValueChange = { replacement = it },
                        label = { Text("Speak as") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = wholeWord, onCheckedChange = { wholeWord = it })
                        Text("Match whole word only")
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = caseSensitive, onCheckedChange = { caseSensitive = it })
                        Text("Case sensitive")
                    }
                }
            },
            confirmButton = {
                TextButton(
                    enabled = pattern.isNotBlank(),
                    onClick = {
                        showAddRuleDialog = false
                        scope.launch {
                            repository.savePronunciationRule(
                                PronunciationRuleEntity(
                                    id = editingRule?.id ?: 0,
                                    pattern = pattern.trim(),
                                    replacement = replacement.trim(),
                                    wholeWord = wholeWord,
                                    caseSensitive = caseSensitive,
                                    enabled = editingRule?.enabled ?: true
                                )
                            )
                        }
                    }
                ) { Text("Save") }
            },
            dismissButton = {
                TextButton(onClick = { showAddRuleDialog = false }) { Text("Cancel") }
            }
        )
    }

    if (showAddPairDialog) {
        var openSym by remember { mutableStateOf("") }
        var closeSym by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showAddPairDialog = false },
            title = { Text("Add custom bracket pair") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    OutlinedTextField(
                        value = openSym,
                        onValueChange = { openSym = it },
                        label = { Text("Opening symbol (e.g. < or //)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = closeSym,
                        onValueChange = { closeSym = it },
                        label = { Text("Closing symbol (e.g. > or //)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                TextButton(
                    enabled = openSym.isNotBlank() && closeSym.isNotBlank(),
                    onClick = {
                        val o = openSym.trim()
                        val c = closeSym.trim()
                        savePairs(
                            bracketPairs + BracketPairConfig(
                                id = "custom_${UUID.randomUUID()}",
                                open = o,
                                close = c,
                                label = "Custom $o $c",
                                enabled = true,
                                isCustom = true
                            )
                        )
                        showAddPairDialog = false
                    }
                ) { Text("Add") }
            },
            dismissButton = {
                TextButton(onClick = { showAddPairDialog = false }) { Text("Cancel") }
            }
        )
    }
}
