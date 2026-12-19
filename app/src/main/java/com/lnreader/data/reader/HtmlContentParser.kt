package com.lnreader.data.reader

import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration

sealed class ReaderBlock {
    abstract val plainText: String

    data class Heading(val level: Int, val text: AnnotatedString, override val plainText: String) : ReaderBlock()
    data class Paragraph(val text: AnnotatedString, override val plainText: String) : ReaderBlock()
    data class Quote(val text: AnnotatedString, override val plainText: String) : ReaderBlock()
    data object Divider : ReaderBlock() {
        override val plainText: String = ""
    }
}

object HtmlContentParser {
    private val entityRegex = Regex("""&(#x[0-9a-fA-F]+|#\d+|[a-zA-Z]+);""")

    fun parseToBlocks(rawHtml: String): List<ReaderBlock> {
        if (rawHtml.isBlank()) return emptyList()

        val cleaned = rawHtml
            .replace(Regex("""<script[^>]*>.*?</script>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<style[^>]*>.*?</style>""", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)), "")
            .replace(Regex("""<!--.*?-->""", RegexOption.DOT_MATCHES_ALL), "")

        // Split into block-level chunks
        val blockRegex = Regex(
            """<(h[1-6]|p|blockquote|div|li)[^>]*>(.*?)</\1>|<hr\s*/?>""",
            setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL)
        )

        val blocks = mutableListOf<ReaderBlock>()
        val matches = blockRegex.findAll(cleaned).toList()

        if (matches.isEmpty()) {
            cleaned.split(Regex("\n{2,}"))
                .map { decodeEntities(it.replace(Regex("<[^>]+>"), " ").replace(Regex("\\s+"), " ").trim()) }
                .filter { it.isNotEmpty() }
                .forEach { text ->
                    blocks.add(ReaderBlock.Paragraph(AnnotatedString(text), text))
                }
            return blocks
        }

        for (match in matches) {
            val whole = match.value
            if (whole.startsWith("<hr", ignoreCase = true)) {
                blocks.add(ReaderBlock.Divider)
                continue
            }
            val tag = match.groupValues[1].lowercase()
            val inner = match.groupValues[2]

            // Skip outer wrapper divs containing nested paragraphs
            if (tag == "div" && (inner.contains("<p", true) || inner.contains("<div", true) || inner.contains("<h1", true))) {
                continue
            }

            val styled = parseInlineHtml(inner)
            val plain = styled.text.trim()
            if (plain.isEmpty()) continue

            when {
                tag.startsWith("h") -> {
                    val lvl = tag.drop(1).toIntOrNull() ?: 2
                    blocks.add(ReaderBlock.Heading(lvl, styled, plain))
                }
                tag == "blockquote" -> {
                    blocks.add(ReaderBlock.Quote(styled, plain))
                }
                tag == "li" -> {
                    val bulleted = buildAnnotatedString {
                        append("• ")
                        append(styled)
                    }
                    blocks.add(ReaderBlock.Paragraph(bulleted, "• $plain"))
                }
                else -> {
                    blocks.add(ReaderBlock.Paragraph(styled, plain))
                }
            }
        }

        return blocks
    }

    private fun parseInlineHtml(html: String): AnnotatedString {
        val withBreaks = html.replace(Regex("""<br\s*/?>""", RegexOption.IGNORE_CASE), "\n")
        val tagRegex = Regex("""<(/?)([a-zA-Z0-9]+)[^>]*>""")
        val styleStack = mutableListOf<String>()

        return buildAnnotatedString {
            var lastIndex = 0
            for (match in tagRegex.findAll(withBreaks)) {
                if (match.range.first > lastIndex) {
                    val rawChunk = withBreaks.substring(lastIndex, match.range.first)
                    val decoded = decodeEntities(rawChunk)
                        .replace(Regex("[ \t\r]+"), " ")
                    appendStyledChunk(decoded, styleStack)
                }
                val isClosing = match.groupValues[1] == "/"
                val tag = match.groupValues[2].lowercase()
                if (isClosing) {
                    val idx = styleStack.lastIndexOf(tag)
                    if (idx >= 0) styleStack.removeAt(idx)
                } else if (tag in setOf("b", "strong", "i", "em", "u", "s", "del")) {
                    styleStack.add(tag)
                }
                lastIndex = match.range.last + 1
            }
            if (lastIndex < withBreaks.length) {
                val decoded = decodeEntities(withBreaks.substring(lastIndex))
                    .replace(Regex("[ \t\r]+"), " ")
                appendStyledChunk(decoded, styleStack)
            }
        }.let { raw ->
            val trimmed = raw.text.trim()
            if (trimmed.isEmpty()) AnnotatedString("") else {
                val start = raw.text.indexOf(trimmed)
                raw.subSequence(start, start + trimmed.length)
            }
        }
    }

    private fun AnnotatedString.Builder.appendStyledChunk(text: String, tags: List<String>) {
        if (text.isEmpty()) return
        val start = length
        append(text)
        val end = length
        val isBold = tags.any { it == "b" || it == "strong" }
        val isItalic = tags.any { it == "i" || it == "em" }
        val isUnderline = tags.any { it == "u" }
        val isStrike = tags.any { it == "s" || it == "del" }
        if (isBold || isItalic || isUnderline || isStrike) {
            val dec = when {
                isUnderline && isStrike -> TextDecoration.combine(listOf(TextDecoration.Underline, TextDecoration.LineThrough))
                isUnderline -> TextDecoration.Underline
                isStrike -> TextDecoration.LineThrough
                else -> null
            }
            addStyle(
                SpanStyle(
                    fontWeight = if (isBold) FontWeight.SemiBold else null,
                    fontStyle = if (isItalic) FontStyle.Italic else null,
                    textDecoration = dec
                ),
                start,
                end
            )
        }
    }

    fun decodeEntities(input: String): String {
        return entityRegex.replace(input) { match ->
            val entity = match.groupValues[1]
            when {
                entity.startsWith("#x", ignoreCase = true) ->
                    entity.drop(2).toIntOrNull(16)?.toChar()?.toString() ?: match.value
                entity.startsWith("#") ->
                    entity.drop(1).toIntOrNull()?.toChar()?.toString() ?: match.value
                else -> when (entity.lowercase()) {
                    "amp" -> "&"
                    "lt" -> "<"
                    "gt" -> ">"
                    "quot" -> "\""
                    "apos" -> "'"
                    "nbsp" -> " "
                    "mdash" -> "—"
                    "ndash" -> "–"
                    "hellip" -> "…"
                    "lsquo" -> "‘"
                    "rsquo" -> "’"
                    "ldquo" -> "“"
                    "rdquo" -> "”"
                    else -> match.value
                }
            }
        }
    }
}
