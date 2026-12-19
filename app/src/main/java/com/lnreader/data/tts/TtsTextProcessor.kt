package com.lnreader.data.tts

import com.lnreader.data.local.PronunciationRuleEntity
import com.lnreader.data.preferences.BracketPairConfig

object TtsTextProcessor {
    /**
     * Applies bracket silence removal first, then per-word pronunciation replacements,
     * leaving the displayed chapter text untouched.
     */
    fun processForSpeech(
        input: String,
        bracketSilenceEnabled: Boolean,
        bracketPairs: List<BracketPairConfig>,
        pronunciationRules: List<PronunciationRuleEntity>
    ): String {
        var result = input
        if (bracketSilenceEnabled) {
            val activePairs = bracketPairs.filter {
                it.enabled && it.open.isNotEmpty() && it.close.isNotEmpty()
            }
            if (activePairs.isNotEmpty()) {
                result = stripBracketedText(result, activePairs)
            }
        }

        val activeRules = pronunciationRules
            .filter { it.enabled && it.pattern.isNotBlank() }
            .sortedByDescending { it.pattern.length }

        for (rule in activeRules) {
            val escaped = Regex.escape(rule.pattern)
            val patternStr = if (rule.wholeWord && rule.pattern.first().isLetterOrDigit() && rule.pattern.last().isLetterOrDigit()) {
                "\\b$escaped\\b"
            } else {
                escaped
            }
            val options = if (rule.caseSensitive) emptySet() else setOf(RegexOption.IGNORE_CASE)
            result = Regex(patternStr, options).replace(result) {
                Regex.escapeReplacement(rule.replacement)
            }
        }

        return result.replace(Regex("\\s{2,}"), " ").trim()
    }

    fun stripBracketedText(input: String, pairs: List<BracketPairConfig>): String {
        var current = input
        for (pair in pairs) {
            current = stripSinglePair(current, pair.open, pair.close)
        }
        return current
    }

    private fun stripSinglePair(text: String, open: String, close: String): String {
        if (!text.contains(open) || !text.contains(close)) return text
        val sb = StringBuilder(text.length)
        var i = 0
        var depth = 0
        while (i < text.length) {
            if (text.startsWith(open, i) && (open != close || depth == 0)) {
                depth++
                i += open.length
            } else if (depth > 0 && text.startsWith(close, i)) {
                depth--
                i += close.length
                if (depth == 0) {
                    sb.append(' ')
                }
            } else if (depth == 0) {
                sb.append(text[i])
                i++
            } else {
                i++
            }
        }
        return sb.toString()
    }
}
