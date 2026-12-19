package com.lnreader.ui.screens.more

import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.AutoStories
import androidx.compose.material.icons.rounded.BarChart
import androidx.compose.material.icons.rounded.CloudOff
import androidx.compose.material.icons.rounded.DownloadDone
import androidx.compose.material.icons.rounded.Extension
import androidx.compose.material.icons.rounded.FolderCopy
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.RecordVoiceOver
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.lnreader.R
import com.lnreader.data.preferences.AppSettings
import com.lnreader.data.preferences.SettingsDataStore
import kotlinx.coroutines.launch

@Composable
fun MoreScreen(
    settingsStore: SettingsDataStore,
    settings: AppSettings,
    onOpenCategories: () -> Unit,
    onOpenDownloads: () -> Unit,
    onOpenStatistics: () -> Unit,
    onOpenRepositories: () -> Unit,
    onOpenAppearanceSettings: () -> Unit,
    onOpenReaderSettings: () -> Unit,
    onOpenGeneralSettings: () -> Unit,
    onOpenAiSettings: () -> Unit,
    onOpenTtsSettings: () -> Unit,
    onOpenAbout: () -> Unit
) {
    val scope = rememberCoroutineScope()

    Scaffold { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(vertical = 16.dp)
        ) {
            item {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.25f),
                        modifier = Modifier.size(84.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.img_splash_logo),
                            contentDescription = "LNReader logo",
                            modifier = Modifier
                                .fillMaxSize()
                                .padding(10.dp)
                                .clip(RoundedCornerShape(16.dp))
                        )
                    }
                    Spacer(modifier = Modifier.height(10.dp))
                    Text("LNReader", style = MaterialTheme.typography.headlineSmall)
                    Text(
                        "v2.1.5 • Native Android",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable {
                            scope.launch { settingsStore.update { it.copy(downloadedOnlyMode = !it.downloadedOnlyMode) } }
                        }
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        Icons.Rounded.CloudOff,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(18.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Downloaded only", style = MaterialTheme.typography.bodyLarge)
                        Text(
                            "Filter library to offline and local novels",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = settings.downloadedOnlyMode,
                        onCheckedChange = { checked ->
                            scope.launch { settingsStore.update { it.copy(downloadedOnlyMode = checked) } }
                        }
                    )
                }
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            }

            item { MoreRow(Icons.Rounded.FolderCopy, "Categories", "Organize library shelves", onOpenCategories) }
            item { MoreRow(Icons.Rounded.DownloadDone, "Downloads", "Manage cached chapters", onOpenDownloads) }
            item { MoreRow(Icons.Rounded.BarChart, "Statistics", "Reading progress & genre breakdown", onOpenStatistics) }
            item { MoreRow(Icons.Rounded.Extension, "Repositories", "LNReader plugin repository URLs", onOpenRepositories) }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(4.dp))
            }

            item { MoreRow(Icons.Rounded.Palette, "Appearance", "Theme preset, dark mode & AMOLED", onOpenAppearanceSettings) }
            item { MoreRow(Icons.Rounded.AutoAwesome, "AI & Automation", "Built-in Gemini, translation & auto-download", onOpenAiSettings) }
            item { MoreRow(Icons.Rounded.RecordVoiceOver, "TTS Pronunciation & Brackets", "Custom dictionary & bracket silence", onOpenTtsSettings) }
            item { MoreRow(Icons.Rounded.AutoStories, "Reader", "Fonts, spacing, colors & TTS defaults", onOpenReaderSettings) }
            item { MoreRow(Icons.Rounded.Settings, "General", "Navigation tabs & display preferences", onOpenGeneralSettings) }
            item { MoreRow(Icons.Rounded.Info, "About", "Version, license & credits", onOpenAbout) }
        }
    }
}

@Composable
private fun MoreRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Start
    ) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
        Spacer(modifier = Modifier.width(18.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
