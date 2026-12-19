package com.lnreader.ui.screens.more

import androidx.compose.foundation.Image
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
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.lnreader.R
import com.lnreader.data.preferences.AppSettings
import com.lnreader.data.preferences.AppThemePreset
import com.lnreader.data.preferences.ReaderFont
import com.lnreader.data.preferences.ReaderTextAlign
import com.lnreader.data.preferences.ReaderThemePreset
import com.lnreader.data.preferences.SettingsDataStore
import com.lnreader.data.preferences.ThemeMode
import com.lnreader.ui.theme.toFontFamily
import kotlinx.coroutines.launch
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AppearanceSettingsScreen(
    settingsStore: SettingsDataStore,
    settings: AppSettings,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Appearance") },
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
                Text("Theme mode", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = settings.themeMode == mode,
                            onClick = { scope.launch { settingsStore.update { it.copy(themeMode = mode) } } },
                            label = { Text(mode.label) }
                        )
                    }
                }
            }
            item {
                Text("Color palette", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    AppThemePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.themePreset == preset,
                            onClick = { scope.launch { settingsStore.update { it.copy(themePreset = preset) } } },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }
            item {
                SettingSwitchRow(
                    title = "Pure black (AMOLED)",
                    subtitle = "Use #000000 backgrounds in dark mode",
                    checked = settings.amoledBlack,
                    onToggle = { v -> scope.launch { settingsStore.update { it.copy(amoledBlack = v) } } }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReaderSettingsScreen(
    settingsStore: SettingsDataStore,
    settings: AppSettings,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Reader settings") },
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
                Text("Default reader theme", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReaderThemePreset.entries.forEach { preset ->
                        FilterChip(
                            selected = settings.readerTheme == preset,
                            onClick = { scope.launch { settingsStore.update { it.copy(readerTheme = preset) } } },
                            label = { Text(preset.label) }
                        )
                    }
                }
            }
            item {
                Text("Font family", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ReaderFont.entries.forEach { font ->
                        FilterChip(
                            selected = settings.readerFont == font,
                            onClick = { scope.launch { settingsStore.update { it.copy(readerFont = font) } } },
                            label = { Text(font.label, fontFamily = font.toFontFamily()) }
                        )
                    }
                }
            }
            item {
                Text("Text size: ${settings.readerTextSize.toInt()}sp", style = MaterialTheme.typography.bodyLarge)
                Slider(
                    value = settings.readerTextSize,
                    onValueChange = { v -> scope.launch { settingsStore.update { it.copy(readerTextSize = v) } } },
                    valueRange = 13f..30f
                )
            }
            item {
                Text(
                    "Line height: ${String.format(Locale.US, "%.2fx", settings.readerLineHeight)}",
                    style = MaterialTheme.typography.bodyLarge
                )
                Slider(
                    value = settings.readerLineHeight,
                    onValueChange = { v -> scope.launch { settingsStore.update { it.copy(readerLineHeight = v) } } },
                    valueRange = 1.25f..2.2f
                )
            }
            item {
                Text("Horizontal padding: ${settings.readerPaddingDp}dp", style = MaterialTheme.typography.bodyLarge)
                Slider(
                    value = settings.readerPaddingDp.toFloat(),
                    onValueChange = { v -> scope.launch { settingsStore.update { it.copy(readerPaddingDp = v.toInt()) } } },
                    valueRange = 8f..40f
                )
            }
            item {
                Text("Text alignment", style = MaterialTheme.typography.titleMedium)
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ReaderTextAlign.entries.forEach { align ->
                        FilterChip(
                            selected = settings.readerTextAlign == align,
                            onClick = { scope.launch { settingsStore.update { it.copy(readerTextAlign = align) } } },
                            label = { Text(align.label) }
                        )
                    }
                }
            }
            item {
                SettingSwitchRow(
                    title = "Keep screen awake",
                    subtitle = "Prevent the display from dimming while reading",
                    checked = settings.keepScreenOn,
                    onToggle = { v -> scope.launch { settingsStore.update { it.copy(keepScreenOn = v) } } }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GeneralSettingsScreen(
    settingsStore: SettingsDataStore,
    settings: AppSettings,
    onBack: () -> Unit
) {
    val scope = rememberCoroutineScope()
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("General") },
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
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item {
                SettingSwitchRow(
                    title = "Show navigation labels",
                    subtitle = "Display text labels in the bottom navigation bar",
                    checked = settings.showLabelsInNav,
                    onToggle = { v -> scope.launch { settingsStore.update { it.copy(showLabelsInNav = v) } } }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            item {
                SettingSwitchRow(
                    title = "Show Updates tab",
                    subtitle = "Display the Updates tab in bottom navigation",
                    checked = settings.showUpdatesTab,
                    onToggle = { v -> scope.launch { settingsStore.update { it.copy(showUpdatesTab = v) } } }
                )
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }
            item {
                SettingSwitchRow(
                    title = "Show History tab",
                    subtitle = "Display the History tab in bottom navigation",
                    checked = settings.showHistoryTab,
                    onToggle = { v -> scope.launch { settingsStore.update { it.copy(showHistoryTab = v) } } }
                )
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onOpenWebView: (title: String, url: String) -> Unit
) {
    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("About") },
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
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(20.dp))
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                modifier = Modifier.size(96.dp)
            ) {
                Image(
                    painter = painterResource(id = R.drawable.img_splash_logo),
                    contentDescription = "LNReader",
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(12.dp)
                        .clip(RoundedCornerShape(16.dp))
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text("LNReader", style = MaterialTheme.typography.headlineMedium)
            Text("Version 2.1.5", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                "Free and open-source light novel reader for Android, rewritten natively with Kotlin and Jetpack Compose.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenWebView("LNReader Website", "https://lnreader.app") }
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("Website", style = MaterialTheme.typography.bodyLarge)
                Text("lnreader.app", color = MaterialTheme.colorScheme.primary)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable { onOpenWebView("MIT License", "https://github.com/lnreader/lnreader/blob/main/LICENSE") }
                    .padding(vertical = 16.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text("License", style = MaterialTheme.typography.bodyLarge)
                Text("MIT", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@Composable
private fun SettingSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onToggle: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 10.dp),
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
