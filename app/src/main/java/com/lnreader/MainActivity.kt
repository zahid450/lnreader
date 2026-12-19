package com.lnreader

import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Bookmarks
import androidx.compose.material.icons.outlined.Explore
import androidx.compose.material.icons.outlined.History
import androidx.compose.material.icons.outlined.MoreHoriz
import androidx.compose.material.icons.outlined.NewReleases
import androidx.compose.material.icons.rounded.Bookmarks
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.NewReleases
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.windowsizeclass.ExperimentalMaterial3WindowSizeClassApi
import androidx.compose.material3.windowsizeclass.WindowWidthSizeClass
import androidx.compose.material3.windowsizeclass.calculateWindowSizeClass
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.lnreader.data.ai.configureAppCheck
import com.lnreader.data.importer.BookImporter
import com.lnreader.data.preferences.AppSettings
import com.lnreader.ui.navigation.Route
import com.lnreader.ui.screens.browse.BrowseScreen
import com.lnreader.ui.screens.browse.BrowseSourceScreen
import com.lnreader.ui.screens.browse.GlobalSearchScreen
import com.lnreader.ui.screens.browse.UnifiedBrowseScreen
import com.lnreader.ui.screens.history.HistoryScreen
import com.lnreader.ui.screens.library.LibraryScreen
import com.lnreader.ui.screens.more.AboutScreen
import com.lnreader.ui.screens.more.AiSettingsScreen
import com.lnreader.ui.screens.more.AppearanceSettingsScreen
import com.lnreader.ui.screens.more.CategoriesScreen
import com.lnreader.ui.screens.more.DownloadsScreen
import com.lnreader.ui.screens.more.GeneralSettingsScreen
import com.lnreader.ui.screens.more.MoreScreen
import com.lnreader.ui.screens.more.ReaderSettingsScreen
import com.lnreader.ui.screens.more.RepositoriesScreen
import com.lnreader.ui.screens.more.StatisticsScreen
import com.lnreader.ui.screens.more.TtsSettingsScreen
import com.lnreader.ui.screens.novel.NovelDetailScreen
import com.lnreader.ui.screens.reader.ReaderScreen
import com.lnreader.ui.screens.updates.UpdatesScreen
import com.lnreader.ui.screens.webview.WebViewScreen
import com.lnreader.ui.theme.LNReaderTheme

private data class TopTab(
    val route: Route,
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

class MainActivity : ComponentActivity() {
    @OptIn(ExperimentalMaterial3WindowSizeClassApi::class)
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // Configure Firebase App Check with launch intent before any UI or ViewModels.
        configureAppCheck(this, intent)
        enableEdgeToEdge()

        val app = application as LNReaderApplication
        val incomingUri: Uri? = if (intent?.action == Intent.ACTION_VIEW) intent.data else null
        val incomingText: String? = if (intent?.action == Intent.ACTION_SEND) {
            intent.getStringExtra(Intent.EXTRA_TEXT)
        } else null

        setContent {
            val widthSizeClass = calculateWindowSizeClass(this).widthSizeClass
            val settings by app.settingsStore.settingsFlow.collectAsStateWithLifecycle(initialValue = AppSettings())

            LNReaderTheme(settings = settings) {
                LNReaderAppShell(
                    app = app,
                    settings = settings,
                    isExpanded = widthSizeClass != WindowWidthSizeClass.Compact,
                    incomingUri = incomingUri,
                    incomingSharedText = incomingText
                )
            }
        }
    }
}

@Composable
private fun LNReaderAppShell(
    app: LNReaderApplication,
    settings: AppSettings,
    isExpanded: Boolean,
    incomingUri: Uri?,
    incomingSharedText: String?
) {
    val context = LocalContext.current
    val navController = rememberNavController()
    val backStackEntry by navController.currentBackStackEntryAsState()
    val destination = backStackEntry?.destination

    // Handle EPUB / TXT VIEW intents opened from file managers
    LaunchedEffect(incomingUri) {
        if (incomingUri != null) {
            runCatching {
                val parsed = BookImporter.importFromUri(context, incomingUri)
                val id = app.repository.saveImportedNovel(parsed)
                Toast.makeText(context, "Imported \"${parsed.name}\"", Toast.LENGTH_SHORT).show()
                navController.navigate(Route.NovelDetail(id))
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: "Import failed", Toast.LENGTH_LONG).show()
            }
        }
    }

    LaunchedEffect(incomingSharedText) {
        if (!incomingSharedText.isNullOrBlank()) {
            navController.navigate(Route.GlobalSearch(incomingSharedText.trim()))
        }
    }

    val tabs = buildList {
        add(TopTab(Route.Library, "Library", Icons.Rounded.Bookmarks, Icons.Outlined.Bookmarks))
        if (settings.showUpdatesTab) {
            add(TopTab(Route.Updates, "Updates", Icons.Rounded.NewReleases, Icons.Outlined.NewReleases))
        }
        if (settings.showHistoryTab) {
            add(TopTab(Route.History, "History", Icons.Rounded.History, Icons.Outlined.History))
        }
        add(TopTab(Route.Browse, "Browse", Icons.Rounded.Explore, Icons.Outlined.Explore))
        add(TopTab(Route.More, "More", Icons.Rounded.MoreHoriz, Icons.Outlined.MoreHoriz))
    }

    val showChrome = destination?.let { dest ->
        dest.hasRoute<Route.Library>() ||
            dest.hasRoute<Route.Updates>() ||
            dest.hasRoute<Route.History>() ||
            dest.hasRoute<Route.Browse>() ||
            dest.hasRoute<Route.More>()
    } ?: true

    fun navigateTopTab(route: Route) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    Scaffold(
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = {
            if (showChrome && !isExpanded) {
                NavigationBar {
                    tabs.forEach { tab ->
                        val selected = destination?.hasRoute(tab.route::class) == true
                        NavigationBarItem(
                            selected = selected,
                            onClick = { navigateTopTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = if (settings.showLabelsInNav) {
                                { Text(tab.label, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                            } else null,
                            alwaysShowLabel = settings.showLabelsInNav
                        )
                    }
                }
            }
        }
    ) { scaffoldPadding ->
        Row(
            modifier = Modifier
                .fillMaxSize()
                .padding(scaffoldPadding)
        ) {
            if (showChrome && isExpanded) {
                NavigationRail(modifier = Modifier.fillMaxHeight()) {
                    tabs.forEach { tab ->
                        val selected = destination?.hasRoute(tab.route::class) == true
                        NavigationRailItem(
                            selected = selected,
                            onClick = { navigateTopTab(tab.route) },
                            icon = {
                                Icon(
                                    imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                    contentDescription = tab.label
                                )
                            },
                            label = if (settings.showLabelsInNav) {
                                { Text(tab.label, maxLines = 1) }
                            } else null
                        )
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxHeight()) {
                NavHost(navController = navController, startDestination = Route.Library) {
                    composable<Route.Library> {
                        LibraryScreen(
                            repository = app.repository,
                            settingsStore = app.settingsStore,
                            settings = settings,
                            downloadManager = app.downloadManager,
                            exportManager = app.exportManager,
                            onOpenNovel = { id -> navController.navigate(Route.NovelDetail(id)) },
                            onOpenBrowse = { navigateTopTab(Route.Browse) },
                            onOpenCategories = { navController.navigate(Route.Categories) }
                        )
                    }
                    composable<Route.Updates> {
                        UpdatesScreen(
                            repository = app.repository,
                            onOpenNovel = { id -> navController.navigate(Route.NovelDetail(id)) },
                            onOpenChapter = { nId, cId -> navController.navigate(Route.Reader(nId, cId)) },
                            onOpenBrowse = { navigateTopTab(Route.Browse) }
                        )
                    }
                    composable<Route.History> {
                        HistoryScreen(
                            repository = app.repository,
                            onOpenNovel = { id -> navController.navigate(Route.NovelDetail(id)) },
                            onOpenChapter = { nId, cId -> navController.navigate(Route.Reader(nId, cId)) }
                        )
                    }
                    composable<Route.Browse> {
                        BrowseScreen(
                            repository = app.repository,
                            onOpenSource = { pId, pName, site, q ->
                                navController.navigate(Route.BrowseSource(pId, pName, site, q))
                            },
                            onOpenGlobalSearch = { q -> navController.navigate(Route.GlobalSearch(q)) },
                            onOpenUnifiedBrowse = { navController.navigate(Route.UnifiedBrowse) },
                            onOpenRepositories = { navController.navigate(Route.Repositories) },
                            onOpenWebView = { title, url -> navController.navigate(Route.WebView(title, url)) },
                            onOpenNovel = { id -> navController.navigate(Route.NovelDetail(id)) }
                        )
                    }
                    composable<Route.More> {
                        MoreScreen(
                            settingsStore = app.settingsStore,
                            settings = settings,
                            onOpenCategories = { navController.navigate(Route.Categories) },
                            onOpenDownloads = { navController.navigate(Route.Downloads) },
                            onOpenStatistics = { navController.navigate(Route.Statistics) },
                            onOpenRepositories = { navController.navigate(Route.Repositories) },
                            onOpenAppearanceSettings = { navController.navigate(Route.AppearanceSettings) },
                            onOpenReaderSettings = { navController.navigate(Route.ReaderSettings) },
                            onOpenGeneralSettings = { navController.navigate(Route.GeneralSettings) },
                            onOpenAiSettings = { navController.navigate(Route.AiSettings) },
                            onOpenTtsSettings = { navController.navigate(Route.TtsSettings) },
                            onOpenAbout = { navController.navigate(Route.About) }
                        )
                    }
                    composable<Route.BrowseSource> { entry ->
                        val args = entry.toRoute<Route.BrowseSource>()
                        BrowseSourceScreen(
                            pluginName = args.pluginName,
                            siteUrl = args.siteUrl,
                            initialQuery = args.initialQuery,
                            repository = app.repository,
                            onBack = { navController.popBackStack() },
                            onOpenNovel = { id -> navController.navigate(Route.NovelDetail(id)) },
                            onOpenWebView = { title, url -> navController.navigate(Route.WebView(title, url)) }
                        )
                    }
                    composable<Route.GlobalSearch> { entry ->
                        val args = entry.toRoute<Route.GlobalSearch>()
                        GlobalSearchScreen(
                            initialQuery = args.initialQuery,
                            repository = app.repository,
                            onBack = { navController.popBackStack() },
                            onOpenNovel = { id -> navController.navigate(Route.NovelDetail(id)) },
                            onOpenWebView = { title, url -> navController.navigate(Route.WebView(title, url)) }
                        )
                    }
                    composable<Route.UnifiedBrowse> {
                        UnifiedBrowseScreen(
                            repository = app.repository,
                            onBack = { navController.popBackStack() },
                            onOpenNovel = { id -> navController.navigate(Route.NovelDetail(id)) },
                            onOpenWebView = { title, url -> navController.navigate(Route.WebView(title, url)) }
                        )
                    }
                    composable<Route.NovelDetail> { entry ->
                        val args = entry.toRoute<Route.NovelDetail>()
                        NovelDetailScreen(
                            novelId = args.novelId,
                            repository = app.repository,
                            downloadManager = app.downloadManager,
                            onBack = { navController.popBackStack() },
                            onOpenChapter = { nId, cId -> navController.navigate(Route.Reader(nId, cId)) },
                            onOpenWebView = { title, url -> navController.navigate(Route.WebView(title, url)) }
                        )
                    }
                    composable<Route.Reader> { entry ->
                        val args = entry.toRoute<Route.Reader>()
                        ReaderScreen(
                            novelId = args.novelId,
                            initialChapterId = args.chapterId,
                            repository = app.repository,
                            settingsStore = app.settingsStore,
                            settings = settings,
                            onBack = { navController.popBackStack() },
                            onOpenTtsSettings = { navController.navigate(Route.TtsSettings) }
                        )
                    }
                    composable<Route.WebView> { entry ->
                        val args = entry.toRoute<Route.WebView>()
                        WebViewScreen(
                            title = args.title,
                            url = args.url,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable<Route.Categories> {
                        CategoriesScreen(repository = app.repository, onBack = { navController.popBackStack() })
                    }
                    composable<Route.Downloads> {
                        DownloadsScreen(
                            repository = app.repository,
                            downloadManager = app.downloadManager,
                            exportManager = app.exportManager,
                            onBack = { navController.popBackStack() },
                            onOpenChapter = { nId, cId -> navController.navigate(Route.Reader(nId, cId)) },
                            onOpenWebView = { title, url -> navController.navigate(Route.WebView(title, url)) }
                        )
                    }
                    composable<Route.Statistics> {
                        StatisticsScreen(
                            repository = app.repository,
                            onBack = { navController.popBackStack() },
                            onOpenNovel = { id -> navController.navigate(Route.NovelDetail(id)) }
                        )
                    }
                    composable<Route.Repositories> {
                        RepositoriesScreen(repository = app.repository, onBack = { navController.popBackStack() })
                    }
                    composable<Route.AppearanceSettings> {
                        AppearanceSettingsScreen(
                            settingsStore = app.settingsStore,
                            settings = settings,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable<Route.ReaderSettings> {
                        ReaderSettingsScreen(
                            settingsStore = app.settingsStore,
                            settings = settings,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable<Route.GeneralSettings> {
                        GeneralSettingsScreen(
                            settingsStore = app.settingsStore,
                            settings = settings,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable<Route.AiSettings> {
                        AiSettingsScreen(
                            repository = app.repository,
                            settingsStore = app.settingsStore,
                            settings = settings,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable<Route.TtsSettings> {
                        TtsSettingsScreen(
                            repository = app.repository,
                            settingsStore = app.settingsStore,
                            settings = settings,
                            onBack = { navController.popBackStack() }
                        )
                    }
                    composable<Route.About> {
                        AboutScreen(
                            onBack = { navController.popBackStack() },
                            onOpenWebView = { title, url -> navController.navigate(Route.WebView(title, url)) }
                        )
                    }
                }
            }
        }
    }
}
