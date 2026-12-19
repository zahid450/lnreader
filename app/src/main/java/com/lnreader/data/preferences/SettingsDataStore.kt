package com.lnreader.data.preferences

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "lnreader_settings")

enum class ThemeMode(val label: String) {
    SYSTEM("System"),
    LIGHT("Light"),
    DARK("Dark")
}

enum class AppThemePreset(val label: String) {
    TEAL("LNReader Teal"),
    DYNAMIC("Dynamic (Android 12+)"),
    MIDNIGHT("Midnight Dusk"),
    LAVENDER("Lavender"),
    STRAWBERRY("Strawberry Daiquiri"),
    TAKO("Tako")
}

enum class ReaderThemePreset(
    val label: String,
    val backgroundHex: Long,
    val textHex: Long,
    val surfaceHex: Long
) {
    LIGHT("Paper", 0xFFFAF9F6, 0xFF1F1F1F, 0xFFEFECE6),
    SEPIA("Sepia", 0xFFF4ECD8, 0xFF433422, 0xFFE9DEC2),
    SAGE("Sage", 0xFFE8EFE8, 0xFF213026, 0xFFD9E5DA),
    SLATE("Slate", 0xFF1E242B, 0xFFDCE3EB, 0xFF27303A),
    DARK("Dark", 0xFF121212, 0xFFDADADA, 0xFF1E1E1E),
    AMOLED("AMOLED", 0xFF000000, 0xFFCFCFCF, 0xFF111111)
}

enum class ReaderFont(val label: String) {
    LORA("Lora"),
    DOMINE("Domine"),
    PT_SERIF("PT Serif"),
    PLUS_JAKARTA("Plus Jakarta Sans"),
    LATO("Lato"),
    NUNITO("Nunito"),
    OPEN_DYSLEXIC("OpenDyslexic")
}

enum class ReaderTextAlign(val label: String) {
    LEFT("Left"),
    JUSTIFY("Justify"),
    CENTER("Center")
}

enum class LibraryDisplayMode(val label: String) {
    COMPACT_GRID("Compact grid"),
    COMFORTABLE_GRID("Comfortable grid"),
    LIST("List")
}

enum class LibrarySortOrder(val label: String) {
    NAME_ASC("Alphabetically (A–Z)"),
    NAME_DESC("Alphabetically (Z–A)"),
    LAST_READ("Last read"),
    LAST_UPDATED("Last updated"),
    UNREAD_DESC("Unread count"),
    TOTAL_DESC("Total chapters"),
    DOWNLOADED_DESC("Downloaded chapters")
}

enum class AutoDownloadScope(val label: String) {
    UNREAD("Unread chapters"),
    ALL("All chapters")
}

@Serializable
data class BracketPairConfig(
    val id: String,
    val open: String,
    val close: String,
    val label: String,
    val enabled: Boolean = true,
    val isCustom: Boolean = false
)

object DefaultAiSettings {
    const val DEFAULT_TARGET_LANGUAGE = "English"
    const val DEFAULT_TRANSLATION_PROMPT =
        "Translate the following light novel chapter faithfully into {targetLanguage}. Preserve paragraph breaks, character names, tone, dialogue style, and literary flow. Output only the translated text with no commentary or notes."

    val SUPPORTED_LANGUAGES = listOf(
        "English",
        "Urdu",
        "Spanish",
        "French",
        "German",
        "Japanese",
        "Korean",
        "Chinese (Simplified)",
        "Arabic",
        "Hindi",
        "Portuguese",
        "Russian",
        "Indonesian",
        "Turkish"
    )
}

object DefaultBracketPairs {
    val builtIn: List<BracketPairConfig> = listOf(
        BracketPairConfig("paren", "(", ")", "Parentheses ( )"),
        BracketPairConfig("square", "[", "]", "Square brackets [ ]"),
        BracketPairConfig("curly", "{", "}", "Curly braces { }"),
        BracketPairConfig("guillemet", "«", "»", "Guillemets « »"),
        BracketPairConfig("double_angle", "《", "》", "Double angle 《 》"),
        BracketPairConfig("fw_paren", "（", "）", "Fullwidth （ ）"),
        BracketPairConfig("fw_lenticular", "【", "】", "Black lenticular 【 】"),
        BracketPairConfig("corner", "「", "」", "Corner quotes 「 」"),
        BracketPairConfig("white_corner", "『", "』", "White corner 『 』")
    )

    private val json = Json { ignoreUnknownKeys = true }

    fun decode(raw: String?): List<BracketPairConfig> {
        if (raw.isNullOrBlank()) return builtIn
        return runCatching {
            val saved = json.decodeFromString<List<BracketPairConfig>>(raw)
            val savedById = saved.associateBy { it.id }
            val mergedBuiltIn = builtIn.map { b -> savedById[b.id] ?: b }
            val customs = saved.filter { it.isCustom }
            mergedBuiltIn + customs
        }.getOrDefault(builtIn)
    }

    fun encode(pairs: List<BracketPairConfig>): String = json.encodeToString(pairs)
}

data class AppSettings(
    val themeMode: ThemeMode = ThemeMode.DARK,
    val themePreset: AppThemePreset = AppThemePreset.TEAL,
    val amoledBlack: Boolean = false,
    val showUpdatesTab: Boolean = true,
    val showHistoryTab: Boolean = true,
    val showLabelsInNav: Boolean = true,
    val downloadedOnlyMode: Boolean = false,
    val displayMode: LibraryDisplayMode = LibraryDisplayMode.COMFORTABLE_GRID,
    val sortOrder: LibrarySortOrder = LibrarySortOrder.LAST_READ,
    val showUnreadBadge: Boolean = true,
    val showDownloadedBadge: Boolean = true,
    val readerTextSize: Float = 18f,
    val readerLineHeight: Float = 1.65f,
    val readerPaddingDp: Int = 20,
    val readerFont: ReaderFont = ReaderFont.LORA,
    val readerTextAlign: ReaderTextAlign = ReaderTextAlign.LEFT,
    val readerTheme: ReaderThemePreset = ReaderThemePreset.DARK,
    val keepScreenOn: Boolean = true,
    val volumeKeysScroll: Boolean = false,
    val ttsSpeechRate: Float = 1.0f,
    val ttsPitch: Float = 1.0f,
    // AI Integration (built-in Gemini via Firebase AI Logic)
    val aiTargetLanguage: String = DefaultAiSettings.DEFAULT_TARGET_LANGUAGE,
    val aiTranslationPrompt: String = DefaultAiSettings.DEFAULT_TRANSLATION_PROMPT,
    // Auto-download & batch EPUB export
    val autoDownloadOnAdd: Boolean = true,
    val autoDownloadScope: AutoDownloadScope = AutoDownloadScope.UNREAD,
    val autoDownloadWifiOnly: Boolean = true,
    val autoExportEpubAfterDownload: Boolean = false,
    val epubExportSkipExisting: Boolean = true,
    val epubExportTreeUri: String = "",
    // TTS bracket silence
    val ttsBracketSilenceEnabled: Boolean = false,
    val ttsBracketPairsJson: String = ""
) {
    val ttsBracketPairs: List<BracketPairConfig>
        get() = DefaultBracketPairs.decode(ttsBracketPairsJson)
}

class SettingsDataStore(private val context: Context) {
    private object Keys {
        val THEME_MODE = stringPreferencesKey("theme_mode")
        val THEME_PRESET = stringPreferencesKey("theme_preset")
        val AMOLED_BLACK = booleanPreferencesKey("amoled_black")
        val SHOW_UPDATES_TAB = booleanPreferencesKey("show_updates_tab")
        val SHOW_HISTORY_TAB = booleanPreferencesKey("show_history_tab")
        val SHOW_LABELS_IN_NAV = booleanPreferencesKey("show_labels_in_nav")
        val DOWNLOADED_ONLY = booleanPreferencesKey("downloaded_only_mode")
        val DISPLAY_MODE = stringPreferencesKey("library_display_mode")
        val SORT_ORDER = stringPreferencesKey("library_sort_order")
        val SHOW_UNREAD_BADGE = booleanPreferencesKey("show_unread_badge")
        val SHOW_DOWNLOADED_BADGE = booleanPreferencesKey("show_downloaded_badge")
        val READER_TEXT_SIZE = floatPreferencesKey("reader_text_size")
        val READER_LINE_HEIGHT = floatPreferencesKey("reader_line_height")
        val READER_PADDING = intPreferencesKey("reader_padding")
        val READER_FONT = stringPreferencesKey("reader_font")
        val READER_TEXT_ALIGN = stringPreferencesKey("reader_text_align")
        val READER_THEME = stringPreferencesKey("reader_theme")
        val KEEP_SCREEN_ON = booleanPreferencesKey("keep_screen_on")
        val VOLUME_KEYS_SCROLL = booleanPreferencesKey("volume_keys_scroll")
        val TTS_RATE = floatPreferencesKey("tts_speech_rate")
        val TTS_PITCH = floatPreferencesKey("tts_pitch")
        val AI_TARGET_LANG = stringPreferencesKey("ai_target_language")
        val AI_TRANSLATION_PROMPT = stringPreferencesKey("ai_translation_prompt")
        val AUTO_DL_ON_ADD = booleanPreferencesKey("auto_download_on_add")
        val AUTO_DL_SCOPE = stringPreferencesKey("auto_download_scope")
        val AUTO_DL_WIFI_ONLY = booleanPreferencesKey("auto_download_wifi_only")
        val AUTO_EXPORT_EPUB = booleanPreferencesKey("auto_export_epub_after_download")
        val EPUB_EXPORT_SKIP = booleanPreferencesKey("epub_export_skip_existing")
        val EPUB_EXPORT_TREE_URI = stringPreferencesKey("epub_export_tree_uri")
        val TTS_BRACKET_SILENCE = booleanPreferencesKey("tts_bracket_silence_enabled")
        val TTS_BRACKET_PAIRS = stringPreferencesKey("tts_bracket_pairs_json")
    }

    private fun readSettings(prefs: Preferences): AppSettings = AppSettings(
        themeMode = prefs[Keys.THEME_MODE]?.let { runCatching { ThemeMode.valueOf(it) }.getOrNull() }
            ?: ThemeMode.DARK,
        themePreset = prefs[Keys.THEME_PRESET]?.let { runCatching { AppThemePreset.valueOf(it) }.getOrNull() }
            ?: AppThemePreset.TEAL,
        amoledBlack = prefs[Keys.AMOLED_BLACK] ?: false,
        showUpdatesTab = prefs[Keys.SHOW_UPDATES_TAB] ?: true,
        showHistoryTab = prefs[Keys.SHOW_HISTORY_TAB] ?: true,
        showLabelsInNav = prefs[Keys.SHOW_LABELS_IN_NAV] ?: true,
        downloadedOnlyMode = prefs[Keys.DOWNLOADED_ONLY] ?: false,
        displayMode = prefs[Keys.DISPLAY_MODE]?.let { runCatching { LibraryDisplayMode.valueOf(it) }.getOrNull() }
            ?: LibraryDisplayMode.COMFORTABLE_GRID,
        sortOrder = prefs[Keys.SORT_ORDER]?.let { runCatching { LibrarySortOrder.valueOf(it) }.getOrNull() }
            ?: LibrarySortOrder.LAST_READ,
        showUnreadBadge = prefs[Keys.SHOW_UNREAD_BADGE] ?: true,
        showDownloadedBadge = prefs[Keys.SHOW_DOWNLOADED_BADGE] ?: true,
        readerTextSize = prefs[Keys.READER_TEXT_SIZE] ?: 18f,
        readerLineHeight = prefs[Keys.READER_LINE_HEIGHT] ?: 1.65f,
        readerPaddingDp = prefs[Keys.READER_PADDING] ?: 20,
        readerFont = prefs[Keys.READER_FONT]?.let { runCatching { ReaderFont.valueOf(it) }.getOrNull() }
            ?: ReaderFont.LORA,
        readerTextAlign = prefs[Keys.READER_TEXT_ALIGN]?.let { runCatching { ReaderTextAlign.valueOf(it) }.getOrNull() }
            ?: ReaderTextAlign.LEFT,
        readerTheme = prefs[Keys.READER_THEME]?.let { runCatching { ReaderThemePreset.valueOf(it) }.getOrNull() }
            ?: ReaderThemePreset.DARK,
        keepScreenOn = prefs[Keys.KEEP_SCREEN_ON] ?: true,
        volumeKeysScroll = prefs[Keys.VOLUME_KEYS_SCROLL] ?: false,
        ttsSpeechRate = prefs[Keys.TTS_RATE] ?: 1.0f,
        ttsPitch = prefs[Keys.TTS_PITCH] ?: 1.0f,
        aiTargetLanguage = prefs[Keys.AI_TARGET_LANG]?.ifBlank { DefaultAiSettings.DEFAULT_TARGET_LANGUAGE }
            ?: DefaultAiSettings.DEFAULT_TARGET_LANGUAGE,
        aiTranslationPrompt = prefs[Keys.AI_TRANSLATION_PROMPT]?.ifBlank { DefaultAiSettings.DEFAULT_TRANSLATION_PROMPT }
            ?: DefaultAiSettings.DEFAULT_TRANSLATION_PROMPT,
        autoDownloadOnAdd = prefs[Keys.AUTO_DL_ON_ADD] ?: true,
        autoDownloadScope = prefs[Keys.AUTO_DL_SCOPE]?.let { runCatching { AutoDownloadScope.valueOf(it) }.getOrNull() }
            ?: AutoDownloadScope.UNREAD,
        autoDownloadWifiOnly = prefs[Keys.AUTO_DL_WIFI_ONLY] ?: true,
        autoExportEpubAfterDownload = prefs[Keys.AUTO_EXPORT_EPUB] ?: false,
        epubExportSkipExisting = prefs[Keys.EPUB_EXPORT_SKIP] ?: true,
        epubExportTreeUri = prefs[Keys.EPUB_EXPORT_TREE_URI] ?: "",
        ttsBracketSilenceEnabled = prefs[Keys.TTS_BRACKET_SILENCE] ?: false,
        ttsBracketPairsJson = prefs[Keys.TTS_BRACKET_PAIRS] ?: ""
    )

    val settingsFlow: Flow<AppSettings> = context.dataStore.data.map { readSettings(it) }

    suspend fun update(transform: (AppSettings) -> AppSettings) {
        context.dataStore.edit { prefs ->
            val current = readSettings(prefs)
            val next = transform(current)
            prefs[Keys.THEME_MODE] = next.themeMode.name
            prefs[Keys.THEME_PRESET] = next.themePreset.name
            prefs[Keys.AMOLED_BLACK] = next.amoledBlack
            prefs[Keys.SHOW_UPDATES_TAB] = next.showUpdatesTab
            prefs[Keys.SHOW_HISTORY_TAB] = next.showHistoryTab
            prefs[Keys.SHOW_LABELS_IN_NAV] = next.showLabelsInNav
            prefs[Keys.DOWNLOADED_ONLY] = next.downloadedOnlyMode
            prefs[Keys.DISPLAY_MODE] = next.displayMode.name
            prefs[Keys.SORT_ORDER] = next.sortOrder.name
            prefs[Keys.SHOW_UNREAD_BADGE] = next.showUnreadBadge
            prefs[Keys.SHOW_DOWNLOADED_BADGE] = next.showDownloadedBadge
            prefs[Keys.READER_TEXT_SIZE] = next.readerTextSize
            prefs[Keys.READER_LINE_HEIGHT] = next.readerLineHeight
            prefs[Keys.READER_PADDING] = next.readerPaddingDp
            prefs[Keys.READER_FONT] = next.readerFont.name
            prefs[Keys.READER_TEXT_ALIGN] = next.readerTextAlign.name
            prefs[Keys.READER_THEME] = next.readerTheme.name
            prefs[Keys.KEEP_SCREEN_ON] = next.keepScreenOn
            prefs[Keys.VOLUME_KEYS_SCROLL] = next.volumeKeysScroll
            prefs[Keys.TTS_RATE] = next.ttsSpeechRate
            prefs[Keys.TTS_PITCH] = next.ttsPitch
            prefs[Keys.AI_TARGET_LANG] = next.aiTargetLanguage
            prefs[Keys.AI_TRANSLATION_PROMPT] = next.aiTranslationPrompt
            prefs[Keys.AUTO_DL_ON_ADD] = next.autoDownloadOnAdd
            prefs[Keys.AUTO_DL_SCOPE] = next.autoDownloadScope.name
            prefs[Keys.AUTO_DL_WIFI_ONLY] = next.autoDownloadWifiOnly
            prefs[Keys.AUTO_EXPORT_EPUB] = next.autoExportEpubAfterDownload
            prefs[Keys.EPUB_EXPORT_SKIP] = next.epubExportSkipExisting
            prefs[Keys.EPUB_EXPORT_TREE_URI] = next.epubExportTreeUri
            prefs[Keys.TTS_BRACKET_SILENCE] = next.ttsBracketSilenceEnabled
            prefs[Keys.TTS_BRACKET_PAIRS] = next.ttsBracketPairsJson
        }
    }
}
