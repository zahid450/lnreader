package com.lnreader.data.importer

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import com.lnreader.data.remote.GutendexService
import com.lnreader.data.remote.ParsedSourceChapter
import com.lnreader.data.remote.ParsedSourceNovel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory
import java.io.ByteArrayInputStream
import java.io.File
import java.util.UUID
import java.util.zip.ZipInputStream

object BookImporter {
    const val LOCAL_PLUGIN_ID = "local"

    suspend fun importFromUri(context: Context, uri: Uri): ParsedSourceNovel =
        withContext(Dispatchers.IO) {
            val fileName = getDisplayName(context, uri) ?: "Imported Novel"
            val mime = context.contentResolver.getType(uri) ?: ""
            val isEpub = mime.contains("epub", ignoreCase = true) ||
                fileName.endsWith(".epub", ignoreCase = true)

            if (isEpub) {
                importEpub(context, uri, fileName)
            } else {
                importPlainText(context, uri, fileName)
            }
        }

    private fun getDisplayName(context: Context, uri: Uri): String? {
        return context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor ->
                if (cursor.moveToFirst()) cursor.getString(0) else null
            } ?: uri.lastPathSegment
    }

    private fun importPlainText(context: Context, uri: Uri, fileName: String): ParsedSourceNovel {
        val rawText = context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            ?: throw IllegalStateException("Could not read selected file.")
        val cleanTitle = fileName.substringBeforeLast('.').replace('_', ' ').trim()
            .ifBlank { "Imported Book" }
        val uniqueId = "local-txt-${UUID.randomUUID()}"
        val chapters = GutendexService.splitBookTextIntoChapters(rawText, cleanTitle, uniqueId)

        return ParsedSourceNovel(
            pluginId = LOCAL_PLUGIN_ID,
            path = uniqueId,
            name = cleanTitle,
            cover = null,
            author = "Local file",
            summary = "Imported from $fileName (${chapters.size} chapters).",
            genres = "Local, Imported",
            status = "Completed",
            chapters = chapters
        )
    }

    private fun importEpub(context: Context, uri: Uri, fileName: String): ParsedSourceNovel {
        val entries = linkedMapOf<String, ByteArray>()
        context.contentResolver.openInputStream(uri)?.use { stream ->
            ZipInputStream(stream).use { zip ->
                var entry = zip.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val normalizedName = entry.name.replace('\\', '/').trimStart('/')
                        entries[normalizedName] = zip.readBytes()
                    }
                    zip.closeEntry()
                    entry = zip.nextEntry
                }
            }
        } ?: throw IllegalStateException("Could not open EPUB archive.")

        val containerBytes = entries["META-INF/container.xml"]
        val opfPath = containerBytes?.let { parseOpfPath(it) }
            ?: entries.keys.firstOrNull { it.endsWith(".opf", ignoreCase = true) }
            ?: throw IllegalStateException("Invalid EPUB: missing OPF package document.")

        val opfBytes = entries[opfPath]
            ?: entries.entries.firstOrNull { it.key.equals(opfPath, ignoreCase = true) }?.value
            ?: throw IllegalStateException("Invalid EPUB: OPF file not found.")

        val opfDir = opfPath.substringBeforeLast('/', "")
        val metadata = parseOpf(opfBytes)

        val uniqueId = "local-epub-${UUID.randomUUID()}"
        val title = metadata.title.ifBlank {
            fileName.substringBeforeLast('.').replace('_', ' ').trim()
        }

        // Persist cover image locally if found inside EPUB
        var savedCoverPath: String? = null
        val coverHref = metadata.coverHref
        if (coverHref != null) {
            val resolvedCover = resolveRelativePath(opfDir, coverHref)
            val coverBytes = entries[resolvedCover]
                ?: entries.entries.firstOrNull { it.key.equals(resolvedCover, ignoreCase = true) }?.value
            if (coverBytes != null) {
                val coversDir = File(context.filesDir, "covers").apply { mkdirs() }
                val ext = resolvedCover.substringAfterLast('.', "jpg").lowercase()
                val coverFile = File(coversDir, "$uniqueId.$ext")
                coverFile.writeBytes(coverBytes)
                savedCoverPath = coverFile.absolutePath
            }
        }

        val chapters = mutableListOf<ParsedSourceChapter>()
        metadata.spineHrefs.forEachIndexed { idx, href ->
            val resolved = resolveRelativePath(opfDir, href.substringBefore('#'))
            val htmlBytes = entries[resolved]
                ?: entries.entries.firstOrNull { it.key.equals(resolved, ignoreCase = true) }?.value
                ?: return@forEachIndexed
            val html = htmlBytes.toString(Charsets.UTF_8)
            val bodyContent = extractHtmlBody(html)
            val plainLength = bodyContent.replace(Regex("<[^>]+>"), " ").trim().length
            if (plainLength < 40) return@forEachIndexed

            val heading = extractHeadingTitle(html) ?: "Chapter ${chapters.size + 1}"
            chapters.add(
                ParsedSourceChapter(
                    name = heading.take(90),
                    path = "$uniqueId/ch-${chapters.size + 1}",
                    chapterNumber = (chapters.size + 1).toDouble(),
                    content = bodyContent
                )
            )
        }

        if (chapters.isEmpty()) {
            throw IllegalStateException("No readable chapters found in this EPUB.")
        }

        return ParsedSourceNovel(
            pluginId = LOCAL_PLUGIN_ID,
            path = uniqueId,
            name = title,
            cover = savedCoverPath,
            author = metadata.author.ifBlank { "Unknown" },
            summary = metadata.description.ifBlank { "Imported EPUB with ${chapters.size} chapters." },
            genres = metadata.subjects.joinToString(", ").ifBlank { "EPUB, Local" },
            status = "Completed",
            chapters = chapters
        )
    }

    private fun resolveRelativePath(baseDir: String, relative: String): String {
        val combined = if (baseDir.isBlank()) relative else "$baseDir/$relative"
        val segments = mutableListOf<String>()
        for (part in combined.split('/')) {
            when (part) {
                "", "." -> Unit
                ".." -> if (segments.isNotEmpty()) segments.removeAt(segments.lastIndex)
                else -> segments.add(part)
            }
        }
        return segments.joinToString("/")
    }

    private fun parseOpfPath(xmlBytes: ByteArray): String? {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")
        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            if (event == XmlPullParser.START_TAG && parser.name.equals("rootfile", ignoreCase = true)) {
                val fullPath = parser.getAttributeValue(null, "full-path")
                if (!fullPath.isNullOrBlank()) return fullPath
            }
            event = parser.next()
        }
        return null
    }

    private data class OpfMetadata(
        val title: String = "",
        val author: String = "",
        val description: String = "",
        val subjects: List<String> = emptyList(),
        val coverHref: String? = null,
        val spineHrefs: List<String> = emptyList()
    )

    private fun parseOpf(xmlBytes: ByteArray): OpfMetadata {
        val parser = XmlPullParserFactory.newInstance().newPullParser()
        parser.setFeature(XmlPullParser.FEATURE_PROCESS_NAMESPACES, false)
        parser.setInput(ByteArrayInputStream(xmlBytes), "UTF-8")

        var title = ""
        var author = ""
        var description = ""
        val subjects = mutableListOf<String>()
        var coverId: String? = null
        val manifest = mutableMapOf<String, Pair<String, String>>() // id -> (href, properties/mediaType)
        val spineIds = mutableListOf<String>()
        var currentTag: String? = null

        var event = parser.eventType
        while (event != XmlPullParser.END_DOCUMENT) {
            when (event) {
                XmlPullParser.START_TAG -> {
                    val tag = parser.name.substringAfterLast(':').lowercase()
                    currentTag = tag
                    when (tag) {
                        "meta" -> {
                            val name = parser.getAttributeValue(null, "name")
                            val content = parser.getAttributeValue(null, "content")
                            if (name.equals("cover", ignoreCase = true) && !content.isNullOrBlank()) {
                                coverId = content
                            }
                        }
                        "item" -> {
                            val id = parser.getAttributeValue(null, "id")
                            val href = parser.getAttributeValue(null, "href")
                            val props = parser.getAttributeValue(null, "properties") ?: ""
                            val mediaType = parser.getAttributeValue(null, "media-type") ?: ""
                            if (id != null && href != null) {
                                manifest[id] = href to "$props|$mediaType"
                                if (props.contains("cover-image", ignoreCase = true)) {
                                    coverId = id
                                }
                            }
                        }
                        "itemref" -> {
                            val idref = parser.getAttributeValue(null, "idref")
                            if (idref != null) spineIds.add(idref)
                        }
                    }
                }
                XmlPullParser.TEXT -> {
                    val text = parser.text?.trim().orEmpty()
                    if (text.isNotEmpty()) {
                        when (currentTag) {
                            "title" -> if (title.isBlank()) title = text
                            "creator" -> if (author.isBlank()) author = text
                            "description" -> if (description.isBlank()) description = text
                            "subject" -> if (subjects.size < 6) subjects.add(text)
                        }
                    }
                }
                XmlPullParser.END_TAG -> {
                    currentTag = null
                }
            }
            event = parser.next()
        }

        val coverHref = coverId?.let { manifest[it]?.first }
            ?: manifest.values.firstOrNull { (href, info) ->
                info.contains("image/") && href.contains("cover", ignoreCase = true)
            }?.first

        val spineHrefs = spineIds.mapNotNull { id ->
            val entry = manifest[id] ?: return@mapNotNull null
            if (entry.second.contains("html", ignoreCase = true) ||
                entry.first.endsWith(".xhtml", true) ||
                entry.first.endsWith(".html", true) ||
                entry.first.endsWith(".htm", true)
            ) {
                entry.first
            } else null
        }

        return OpfMetadata(
            title = title,
            author = author,
            description = description.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim(),
            subjects = subjects,
            coverHref = coverHref,
            spineHrefs = spineHrefs
        )
    }

    private fun extractHtmlBody(html: String): String {
        val bodyMatch = Regex("""<body[^>]*>(.*?)</body>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)
        val rawBody = bodyMatch?.groupValues?.get(1) ?: html
        return rawBody
            .replace(Regex("""<script[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .trim()
    }

    private fun extractHeadingTitle(html: String): String? {
        val heading = Regex("""<(?:h1|h2|h3|title)[^>]*>(.*?)</(?:h1|h2|h3|title)>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
            .find(html)?.groupValues?.get(1)
        return heading
            ?.replace(Regex("<[^>]+>"), " ")
            ?.replace("&nbsp;", " ")
            ?.replace("&amp;", "&")
            ?.replace(Regex("\\s+"), " ")
            ?.trim()
            ?.takeIf { it.isNotBlank() && it.length <= 120 }
    }
}
