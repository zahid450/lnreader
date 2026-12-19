package com.lnreader.ui.navigation

import kotlinx.serialization.Serializable

sealed interface Route {
    @Serializable data object Library : Route
    @Serializable data object Updates : Route
    @Serializable data object History : Route
    @Serializable data object Browse : Route
    @Serializable data object More : Route

    @Serializable data class BrowseSource(
        val pluginId: String,
        val pluginName: String,
        val siteUrl: String,
        val initialQuery: String = ""
    ) : Route

    @Serializable data class GlobalSearch(val initialQuery: String = "") : Route
    @Serializable data object UnifiedBrowse : Route
    @Serializable data class NovelDetail(val novelId: Long) : Route
    @Serializable data class Reader(val novelId: Long, val chapterId: Long) : Route
    @Serializable data class WebView(val title: String, val url: String) : Route

    @Serializable data object Categories : Route
    @Serializable data object Downloads : Route
    @Serializable data object Statistics : Route
    @Serializable data object Repositories : Route
    @Serializable data object AppearanceSettings : Route
    @Serializable data object ReaderSettings : Route
    @Serializable data object GeneralSettings : Route
    @Serializable data object AiSettings : Route
    @Serializable data object TtsSettings : Route
    @Serializable data object About : Route
}
