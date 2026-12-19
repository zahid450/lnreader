package com.lnreader.data.remote

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

object NetworkClient {
    val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    val http: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(25, TimeUnit.SECONDS)
            .followRedirects(true)
            .addInterceptor { chain ->
                val req = chain.request().newBuilder()
                    .header("User-Agent", "LNReader-Android/2.1.5")
                    .build()
                chain.proceed(req)
            }
            .build()
    }

    suspend fun getText(url: String, sourceName: String = hostLabel(url)): String = withContext(Dispatchers.IO) {
        val request = Request.Builder().url(url).get().build()
        http.newCall(request).execute().use { response ->
            val bodyStr = response.body?.string().orEmpty()
            val challenge = CloudflareDetector.inspectResponse(
                url = url,
                sourceName = sourceName,
                response = response,
                bodyPreview = bodyStr
            )
            if (challenge != null) {
                CloudflareDetector.report(challenge)
                throw CloudflareChallengeException(challenge)
            }
            if (!response.isSuccessful) {
                throw IOException("HTTP ${response.code}: ${response.message}")
            }
            bodyStr
        }
    }

    private fun hostLabel(url: String): String =
        runCatching { java.net.URI(url).host?.removePrefix("www.") ?: "Source" }.getOrDefault("Source")
}

@Serializable
data class GutendexResponse(
    val count: Int = 0,
    val next: String? = null,
    val results: List<GutendexBook> = emptyList()
)

@Serializable
data class GutendexAuthor(
    val name: String = "",
    @SerialName("birth_year") val birthYear: Int? = null,
    @SerialName("death_year") val deathYear: Int? = null
)

@Serializable
data class GutendexBook(
    val id: Int,
    val title: String,
    val authors: List<GutendexAuthor> = emptyList(),
    val subjects: List<String> = emptyList(),
    val bookshelves: List<String> = emptyList(),
    val languages: List<String> = emptyList(),
    val summaries: List<String> = emptyList(),
    val formats: Map<String, String> = emptyMap(),
    @SerialName("download_count") val downloadCount: Int = 0
) {
    val coverUrl: String?
        get() = formats["image/jpeg"]

    val textUrl: String?
        get() = formats["text/plain; charset=utf-8"]
            ?: formats["text/plain; charset=us-ascii"]
            ?: formats["text/plain"]
            ?: formats.entries.firstOrNull { it.key.startsWith("text/plain") }?.value

    val htmlUrl: String?
        get() = formats["text/html; charset=utf-8"]
            ?: formats["text/html"]
            ?: formats.entries.firstOrNull { it.key.startsWith("text/html") }?.value

    val authorNames: String
        get() = authors.joinToString(", ") { raw ->
            val parts = raw.name.split(",").map { it.trim() }
            if (parts.size == 2) "${parts[1]} ${parts[0]}" else raw.name
        }.ifBlank { "Unknown" }

    val cleanGenres: String
        get() = (bookshelves + subjects.take(5))
            .map { it.replace("Category: ", "").replace("Browsing: ", "").trim() }
            .filter { it.isNotBlank() && it.length < 36 }
            .distinct()
            .take(6)
            .joinToString(", ")
}

@Serializable
data class RemotePluginItem(
    val id: String,
    val name: String,
    val site: String = "",
    val lang: String = "English",
    val version: String = "1.0.0",
    val url: String = "",
    val iconUrl: String = ""
)

data class ParsedSourceNovel(
    val pluginId: String,
    val path: String,
    val name: String,
    val cover: String?,
    val author: String?,
    val summary: String?,
    val genres: String?,
    val status: String,
    val chapters: List<ParsedSourceChapter>
)

data class ParsedSourceChapter(
    val name: String,
    val path: String,
    val chapterNumber: Double,
    val content: String? = null
)

object GutendexService {
    const val PLUGIN_ID = "gutenberg-en"
    const val PLUGIN_NAME = "Project Gutenberg"
    const val SITE_URL = "https://www.gutenberg.org"

    suspend fun fetchPopular(page: Int = 1, topic: String? = null): GutendexResponse {
        val url = buildString {
            append("https://gutendex.com/books?page=$page")
            if (!topic.isNullOrBlank()) {
                append("&topic=${URLEncoder.encode(topic, "UTF-8")}")
            }
        }
        val body = NetworkClient.getText(url)
        return NetworkClient.json.decodeFromString(body)
    }

    suspend fun search(query: String, page: Int = 1): GutendexResponse {
        val encoded = URLEncoder.encode(query.trim(), "UTF-8")
        val url = "https://gutendex.com/books?search=$encoded&page=$page"
        val body = NetworkClient.getText(url)
        return NetworkClient.json.decodeFromString(body)
    }

    suspend fun fetchBookDetail(bookId: String): GutendexBook {
        val body = NetworkClient.getText("https://gutendex.com/books/$bookId")
        return NetworkClient.json.decodeFromString(body)
    }

    suspend fun fetchAndSplitChapters(book: GutendexBook): List<ParsedSourceChapter> {
        val txtUrl = book.textUrl ?: return emptyList()
        val raw = NetworkClient.getText(txtUrl)
        return splitBookTextIntoChapters(raw, book.title, book.id.toString())
    }

    fun splitBookTextIntoChapters(raw: String, title: String, bookId: String): List<ParsedSourceChapter> {
        val normalized = raw.replace("\r\n", "\n").replace("\r", "\n")
        val startMarker = Regex("""\*\*\*\s*START OF (?:THE|THIS) PROJECT GUTENBERG EBOOK.*?\*\*\*""", RegexOption.IGNORE_CASE)
        val endMarker = Regex("""\*\*\*\s*END OF (?:THE|THIS) PROJECT GUTENBERG EBOOK.*?\*\*\*""", RegexOption.IGNORE_CASE)

        val startIdx = startMarker.find(normalized)?.range?.last?.plus(1) ?: 0
        val endIdx = endMarker.find(normalized, startIdx)?.range?.first ?: normalized.length
        val body = normalized.substring(startIdx, endIdx).trim()

        // Try splitting by explicit Chapter headings
        val chapterRegex = Regex(
            """(?m)^(?:\s*)(CHAPTER|Chapter|BOOK|Book|PART|Part|LETTER|Letter)\s+([IVXLCDM]+|\d+|[A-Za-z]+)(?:[:.\-—\s].*)?$"""
        )
        val matches = chapterRegex.findAll(body).toList()

        if (matches.size >= 2) {
            val chapters = mutableListOf<ParsedSourceChapter>()
            val prelude = body.substring(0, matches.first().range.first).trim()
            if (prelude.length > 400) {
                chapters.add(
                    ParsedSourceChapter(
                        name = "Prologue / Front Matter",
                        path = "$bookId/ch-0",
                        chapterNumber = 0.0,
                        content = textToHtmlParagraphs(prelude)
                    )
                )
            }
            for (i in matches.indices) {
                val start = matches[i].range.first
                val end = if (i + 1 < matches.size) matches[i + 1].range.first else body.length
                val heading = matches[i].value.trim().take(80)
                val section = body.substring(matches[i].range.last + 1, end).trim()
                if (section.length < 100 && i < matches.lastIndex) continue
                val num = (chapters.size + 1).toDouble()
                chapters.add(
                    ParsedSourceChapter(
                        name = heading.ifBlank { "Chapter ${chapters.size + 1}" },
                        path = "$bookId/ch-${i + 1}",
                        chapterNumber = num,
                        content = textToHtmlParagraphs(section)
                    )
                )
            }
            if (chapters.isNotEmpty()) return chapters
        }

        // Fallback: split cleanly into ~2200-word sections
        val paragraphs = body.split(Regex("\n{2,}")).map { it.trim() }.filter { it.isNotEmpty() }
        if (paragraphs.isEmpty()) {
            return listOf(
                ParsedSourceChapter(
                    name = title,
                    path = "$bookId/ch-1",
                    chapterNumber = 1.0,
                    content = textToHtmlParagraphs(body)
                )
            )
        }
        val chunks = mutableListOf<ParsedSourceChapter>()
        val buffer = StringBuilder()
        var wordCount = 0
        for (p in paragraphs) {
            buffer.append(p).append("\n\n")
            wordCount += p.split(Regex("\\s+")).size
            if (wordCount >= 2200) {
                val idx = chunks.size + 1
                chunks.add(
                    ParsedSourceChapter(
                        name = "Section $idx",
                        path = "$bookId/ch-$idx",
                        chapterNumber = idx.toDouble(),
                        content = textToHtmlParagraphs(buffer.toString())
                    )
                )
                buffer.clear()
                wordCount = 0
            }
        }
        if (buffer.isNotBlank()) {
            val idx = chunks.size + 1
            chunks.add(
                ParsedSourceChapter(
                    name = if (chunks.isEmpty()) title else "Section $idx",
                    path = "$bookId/ch-$idx",
                    chapterNumber = idx.toDouble(),
                    content = textToHtmlParagraphs(buffer.toString())
                )
            )
        }
        return chunks
    }

    fun textToHtmlParagraphs(raw: String): String {
        val blocks = raw.replace("\r\n", "\n")
            .split(Regex("\n{2,}"))
            .map { it.replace("\n", " ").replace(Regex("\\s+"), " ").trim() }
            .filter { it.isNotBlank() }

        return blocks.joinToString("\n") { block ->
            val escaped = block
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;")
            if (escaped.all { it == '*' || it == '-' || it == '_' || it == ' ' } && escaped.length >= 3) {
                "<hr/>"
            } else {
                "<p>$escaped</p>"
            }
        }
    }
}

object PluginRepoService {
    suspend fun fetchPluginsFromRepo(repoUrl: String): List<RemotePluginItem> {
        val body = NetworkClient.getText(repoUrl.trim())
        return NetworkClient.json.decodeFromString<List<RemotePluginItem>>(body)
    }
}
