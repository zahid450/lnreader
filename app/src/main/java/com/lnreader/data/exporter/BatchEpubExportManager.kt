package com.lnreader.data.exporter

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import com.lnreader.data.local.ChapterEntity
import com.lnreader.data.local.NovelEntity
import com.lnreader.data.repository.LNReaderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.OutputStream
import java.nio.charset.StandardCharsets
import java.util.UUID
import java.util.zip.CRC32
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class ExportItemStatus {
    SUCCEEDED,
    SKIPPED,
    FAILED
}

data class ExportItemResult(
    val novelId: Long,
    val novelName: String,
    val status: ExportItemStatus,
    val detail: String
)

data class BatchExportState(
    val isRunning: Boolean = false,
    val totalCount: Int = 0,
    val processedCount: Int = 0,
    val currentNovelName: String = "",
    val currentProgress: Float = 0f,
    val succeeded: Int = 0,
    val skipped: Int = 0,
    val failed: Int = 0,
    val results: List<ExportItemResult> = emptyList(),
    val summaryVisible: Boolean = false
)

class BatchEpubExportManager(
    private val context: Context,
    private val repository: LNReaderRepository
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var activeJob: Job? = null

    private val _state = MutableStateFlow(BatchExportState())
    val state: StateFlow<BatchExportState> = _state.asStateFlow()

    fun enqueueBatchExport(
        novelIds: List<Long>,
        treeUri: Uri,
        skipExisting: Boolean
    ) {
        if (novelIds.isEmpty()) return
        activeJob?.cancel()
        activeJob = scope.launch {
            val novels = repository.getNovelsByIds(novelIds)
            val ordered = novelIds.mapNotNull { id -> novels.firstOrNull { it.id == id } }
            val folder = DocumentFile.fromTreeUri(context, treeUri)
            if (folder == null || !folder.canWrite()) {
                _state.value = BatchExportState(
                    isRunning = false,
                    totalCount = ordered.size,
                    processedCount = ordered.size,
                    failed = ordered.size,
                    results = ordered.map {
                        ExportItemResult(it.id, it.name, ExportItemStatus.FAILED, "Selected folder is not writable.")
                    },
                    summaryVisible = true
                )
                return@launch
            }

            val results = mutableListOf<ExportItemResult>()
            var succeeded = 0
            var skipped = 0
            var failed = 0

            _state.value = BatchExportState(
                isRunning = true,
                totalCount = ordered.size,
                processedCount = 0,
                currentNovelName = ordered.firstOrNull()?.name.orEmpty()
            )

            try {
                for ((idx, novel) in ordered.withIndex()) {
                    _state.value = _state.value.copy(
                        currentNovelName = novel.name,
                        processedCount = idx,
                        currentProgress = idx.toFloat() / ordered.size.toFloat()
                    )

                    val fileName = sanitizeFileName(novel.name) + ".epub"
                    val existing = folder.findFile(fileName)
                    if (existing != null && skipExisting) {
                        skipped++
                        results.add(ExportItemResult(novel.id, novel.name, ExportItemStatus.SKIPPED, "File already exists."))
                        continue
                    }

                    val chapters = repository.getChaptersForNovel(novel.id)
                        .filter { !it.content.isNullOrBlank() }

                    if (chapters.isEmpty()) {
                        skipped++
                        results.add(
                            ExportItemResult(
                                novel.id,
                                novel.name,
                                ExportItemStatus.SKIPPED,
                                "No downloaded chapter content to export."
                            )
                        )
                        continue
                    }

                    val outcome = runCatching {
                        existing?.delete()
                        val targetFile = folder.createFile("application/epub+zip", fileName)
                            ?: error("Could not create EPUB file in destination folder.")
                        val out = context.contentResolver.openOutputStream(targetFile.uri)
                            ?: error("Could not open output stream.")
                        out.use { stream ->
                            writeEpubArchive(novel, chapters, stream)
                        }
                    }

                    if (outcome.isSuccess) {
                        succeeded++
                        results.add(
                            ExportItemResult(
                                novel.id,
                                novel.name,
                                ExportItemStatus.SUCCEEDED,
                                "Exported ${chapters.size} chapters to $fileName"
                            )
                        )
                    } else {
                        failed++
                        results.add(
                            ExportItemResult(
                                novel.id,
                                novel.name,
                                ExportItemStatus.FAILED,
                                outcome.exceptionOrNull()?.message ?: "Export failed."
                            )
                        )
                    }
                }
            } catch (e: CancellationException) {
                throw e
            } finally {
                _state.value = BatchExportState(
                    isRunning = false,
                    totalCount = ordered.size,
                    processedCount = results.size,
                    currentNovelName = "",
                    currentProgress = 1f,
                    succeeded = succeeded,
                    skipped = skipped,
                    failed = failed,
                    results = results,
                    summaryVisible = true
                )
            }
        }
    }

    fun cancel() {
        activeJob?.cancel()
    }

    fun dismissSummary() {
        _state.value = _state.value.copy(summaryVisible = false)
    }

    private suspend fun writeEpubArchive(
        novel: NovelEntity,
        chapters: List<ChapterEntity>,
        outputStream: OutputStream
    ) = withContext(Dispatchers.IO) {
        val bookUid = "urn:uuid:${UUID.randomUUID()}"
        ZipOutputStream(outputStream).use { zip ->
            // 1. mimetype MUST be first entry, stored uncompressed
            val mimeBytes = "application/epub+zip".toByteArray(StandardCharsets.US_ASCII)
            val crc = CRC32().apply { update(mimeBytes) }
            val mimeEntry = ZipEntry("mimetype").apply {
                method = ZipEntry.STORED
                size = mimeBytes.size.toLong()
                compressedSize = mimeBytes.size.toLong()
                this.crc = crc.value
            }
            zip.putNextEntry(mimeEntry)
            zip.write(mimeBytes)
            zip.closeEntry()

            // 2. META-INF/container.xml
            writeZipText(
                zip,
                "META-INF/container.xml",
                """<?xml version="1.0" encoding="UTF-8"?>
<container version="1.0" xmlns="urn:oasis:names:tc:opendocument:xmlns:container">
  <rootfiles>
    <rootfile full-path="OEBPS/content.opf" media-type="application/oebps-package+xml"/>
  </rootfiles>
</container>"""
            )

            // 3. OEBPS/style.css
            writeZipText(
                zip,
                "OEBPS/style.css",
                "body { font-family: serif; line-height: 1.6; margin: 1em; } h1 { font-size: 1.4em; margin-bottom: 0.8em; } p { margin: 0.6em 0; }"
            )

            // 4. Chapter XHTML files
            chapters.forEachIndexed { idx, ch ->
                val chFile = "chapter_${idx + 1}.xhtml"
                val safeTitle = escapeXml(ch.name)
                val bodyHtml = sanitizeChapterBody(ch.content.orEmpty())
                val xhtml = """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xml:lang="en">
<head>
  <title>$safeTitle</title>
  <link rel="stylesheet" type="text/css" href="style.css"/>
</head>
<body>
  <h1>$safeTitle</h1>
  $bodyHtml
</body>
</html>"""
                writeZipText(zip, "OEBPS/$chFile", xhtml)
            }

            // 5. OEBPS/nav.xhtml
            val navItems = chapters.mapIndexed { idx, ch ->
                "<li><a href=\"chapter_${idx + 1}.xhtml\">${escapeXml(ch.name)}</a></li>"
            }.joinToString("\n      ")
            writeZipText(
                zip,
                "OEBPS/nav.xhtml",
                """<?xml version="1.0" encoding="UTF-8"?>
<!DOCTYPE html>
<html xmlns="http://www.w3.org/1999/xhtml" xmlns:epub="http://www.idpf.org/2007/ops">
<head><title>Table of Contents</title></head>
<body>
  <nav epub:type="toc" id="toc">
    <h1>Contents</h1>
    <ol>
      $navItems
    </ol>
  </nav>
</body>
</html>"""
            )

            // 6. OEBPS/content.opf
            val manifestItems = chapters.indices.joinToString("\n    ") { idx ->
                "<item id=\"ch${idx + 1}\" href=\"chapter_${idx + 1}.xhtml\" media-type=\"application/xhtml+xml\"/>"
            }
            val spineItems = chapters.indices.joinToString("\n    ") { idx ->
                "<itemref idref=\"ch${idx + 1}\"/>"
            }
            val safeNovelTitle = escapeXml(novel.name)
            val safeAuthor = escapeXml(novel.author ?: "Unknown")
            val safeDesc = escapeXml(novel.summary.orEmpty())
            writeZipText(
                zip,
                "OEBPS/content.opf",
                """<?xml version="1.0" encoding="UTF-8"?>
<package xmlns="http://www.idpf.org/2007/opf" unique-identifier="uid" version="3.0">
  <metadata xmlns:dc="http://purl.org/dc/elements/1.1/">
    <dc:identifier id="uid">$bookUid</dc:identifier>
    <dc:title>$safeNovelTitle</dc:title>
    <dc:creator>$safeAuthor</dc:creator>
    <dc:language>en</dc:language>
    <dc:description>$safeDesc</dc:description>
  </metadata>
  <manifest>
    <item id="nav" href="nav.xhtml" media-type="application/xhtml+xml" properties="nav"/>
    <item id="css" href="style.css" media-type="text/css"/>
    $manifestItems
  </manifest>
  <spine>
    $spineItems
  </spine>
</package>"""
            )
        }
    }

    private fun writeZipText(zip: ZipOutputStream, entryName: String, content: String) {
        zip.putNextEntry(ZipEntry(entryName))
        zip.write(content.toByteArray(StandardCharsets.UTF_8))
        zip.closeEntry()
    }

    private fun sanitizeFileName(raw: String): String =
        raw.replace(Regex("[\\\\/:*?\"<>|]"), "_")
            .replace(Regex("\\s+"), " ")
            .trim()
            .take(80)
            .ifBlank { "novel_export" }

    private fun escapeXml(raw: String): String = raw
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&apos;")

    private fun sanitizeChapterBody(html: String): String {
        val trimmed = html.trim()
        return if (trimmed.contains("<p", ignoreCase = true)) {
            trimmed
                .replace(Regex("<br\\s*>", RegexOption.IGNORE_CASE), "<br/>")
                .replace(Regex("<hr\\s*>", RegexOption.IGNORE_CASE), "<hr/>")
        } else {
            trimmed.split(Regex("\n{2,}"))
                .map { it.trim() }
                .filter { it.isNotEmpty() }
                .joinToString("\n") { "<p>${escapeXml(it)}</p>" }
        }
    }
}
