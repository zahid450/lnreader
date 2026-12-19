package com.lnreader.data.ai

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject

private const val TAG = "LNReaderAiService"
private const val PRIMARY_MODEL = "gemini-4-hydrogen"
private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
private const val PRIMARY_TIMEOUT_MS = 25_000L
private const val FALLBACK_TIMEOUT_MS = 35_000L

private val TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:429|503|504)\\b")
private val NON_TRANSIENT_HTTP_STATUS_REGEX = Regex("\\b(?:400|401|403)\\b")
private val TRANSIENT_PHRASES = listOf(
    "unavailable",
    "overloaded",
    "high demand",
    "resource exhausted",
    "resource_exhausted",
    "quota",
    "rate limit",
    "too many requests",
    "deadline exceeded"
)

data class AiSearchCandidate(
    val key: String,
    val title: String,
    val author: String,
    val source: String,
    val tags: String,
    val summary: String,
    val coverUrl: String? = null,
    val localNovelId: Long? = null,
    val gutendexBookId: Int? = null,
    val externalUrl: String? = null
)

data class AiSearchMatch(
    val candidate: AiSearchCandidate,
    val score: Int,
    val matchedThemes: List<String>,
    val reason: String
)

data class AiHealthResult(
    val modelUsed: String,
    val latencyMs: Long,
    val responsePreview: String
)

object LNReaderAiService {
    private val themeSearchSchema = Schema.obj(
        properties = mapOf(
            "matches" to Schema.array(
                items = Schema.obj(
                    properties = mapOf(
                        "key" to Schema.string(description = "Exact candidate key from the input list"),
                        "score" to Schema.integer(description = "Theme match score from 1 to 100"),
                        "matchedThemes" to Schema.array(
                            items = Schema.string(),
                            description = "Short 1-3 word matched themes, tropes, or tags"
                        ),
                        "reason" to Schema.string(
                            description = "Concise 1-2 sentence explanation of why this novel matches the user's idea or theme"
                        )
                    )
                ),
                description = "Ranked list of best matching novels from strongest to weakest fit"
            )
        )
    )

    private fun textModelConfig(level: ThinkingLevel, maxTokens: Int = 4096) = generationConfig {
        maxOutputTokens = maxTokens
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private fun searchModelConfig(level: ThinkingLevel) = generationConfig {
        responseMimeType = "application/json"
        responseSchema = themeSearchSchema
        maxOutputTokens = 8192
        thinkingConfig = thinkingConfig {
            thinkingLevel = level
        }
    }

    private val primaryTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = textModelConfig(ThinkingLevel.LOW, maxTokens = 8192)
        )
    }

    private val fallbackTextModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = textModelConfig(ThinkingLevel.MINIMAL, maxTokens = 8192)
        )
    }

    private val primarySearchModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = PRIMARY_MODEL,
            generationConfig = searchModelConfig(ThinkingLevel.LOW)
        )
    }

    private val fallbackSearchModel: GenerativeModel by lazy {
        Firebase.ai.generativeModel(
            modelName = FALLBACK_MODEL,
            generationConfig = searchModelConfig(ThinkingLevel.MINIMAL)
        )
    }

    private fun isTransientFailure(e: Exception): Boolean {
        if (e is RequestTimeoutException || e is QuotaExceededException) return true
        if (e is ServerException) {
            val msg = e.message.orEmpty().lowercase()
            if ("app check" in msg || NON_TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg)) {
                return false
            }
            return TRANSIENT_HTTP_STATUS_REGEX.containsMatchIn(msg) ||
                TRANSIENT_PHRASES.any { it in msg }
        }
        return false
    }

    private suspend fun <T> runWithFallback(
        primary: GenerativeModel,
        fallback: GenerativeModel,
        block: suspend (GenerativeModel, String) -> T
    ): T {
        try {
            return withTimeout(PRIMARY_TIMEOUT_MS) { block(primary, PRIMARY_MODEL) }
        } catch (e: TimeoutCancellationException) {
            currentCoroutineContext().ensureActive()
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) timed out; falling back to $FALLBACK_MODEL", e)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (!isTransientFailure(e)) throw e
            Log.w(TAG, "Primary model ($PRIMARY_MODEL) hit transient error; falling back", e)
        }
        return withTimeout(FALLBACK_TIMEOUT_MS) { block(fallback, FALLBACK_MODEL) }
    }

    suspend fun testConnection(): AiHealthResult {
        val start = System.currentTimeMillis()
        return runWithFallback(primaryTextModel, fallbackTextModel) { model, modelName ->
            val buffer = StringBuilder()
            model.generateContentStream("Reply with exactly: Ready").collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            val elapsed = System.currentTimeMillis() - start
            val text = buffer.toString().trim()
            if (text.isBlank()) throw IllegalStateException("Model returned an empty response.")
            AiHealthResult(
                modelUsed = modelName,
                latencyMs = elapsed,
                responsePreview = text.take(80)
            )
        }
    }

    suspend fun generateSearchKeywords(userIdea: String): List<String> {
        return runCatching {
            val keywordsSchema = Schema.obj(
                properties = mapOf(
                    "keywords" to Schema.array(
                        items = Schema.string(),
                        description = "Up to 3 short classic literary or genre search keywords (1-2 words each)"
                    )
                )
            )
            val model = Firebase.ai.generativeModel(
                modelName = FALLBACK_MODEL,
                generationConfig = generationConfig {
                    responseMimeType = "application/json"
                    responseSchema = keywordsSchema
                    maxOutputTokens = 1024
                    thinkingConfig = thinkingConfig { thinkingLevel = ThinkingLevel.MINIMAL }
                }
            )
            val prompt = """
                Given a reader's story theme or idea, suggest up to 3 short English keywords suitable for querying a novel/book catalog API (like "fantasy", "revenge", "mystery", "magic", "space").
                User idea: "$userIdea"
            """.trimIndent()
            val raw = withTimeout(12_000L) {
                val sb = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    sb.append(chunk.text.orEmpty())
                }
                sb.toString()
            }
            val arr = JSONObject(raw).optJSONArray("keywords") ?: return@runCatching emptyList()
            (0 until arr.length()).mapNotNull { arr.optString(it).trim().takeIf(String::isNotBlank) }.take(3)
        }.getOrDefault(emptyList())
    }

    suspend fun rankNovelsByTheme(
        userIdea: String,
        candidates: List<AiSearchCandidate>
    ): List<AiSearchMatch> {
        if (candidates.isEmpty()) return emptyList()
        val limited = candidates.take(36)
        val byKey = limited.associateBy { it.key }

        val catalogDigest = limited.joinToString("\n\n") { c ->
            buildString {
                append("KEY: ${c.key}\n")
                append("TITLE: ${c.title}\n")
                append("AUTHOR: ${c.author}\n")
                append("SOURCE: ${c.source}\n")
                if (c.tags.isNotBlank()) append("TAGS: ${c.tags.take(220)}\n")
                if (c.summary.isNotBlank()) append("SUMMARY: ${c.summary.take(320)}")
            }
        }

        val prompt = """
            You are an intelligent light novel and fiction discovery assistant.
            A reader is looking for novels matching this idea, theme, mood, or trope (NOT just exact title matches):
            "$userIdea"

            Inspect the candidate novels below using their titles, tags, genres, metadata, authors, and summaries.
            Return up to 12 best-matching novels ordered from strongest fit to weakest fit.
            Only include candidates that genuinely relate to the theme (skip clearly unrelated ones).
            Use each candidate's EXACT KEY string.

            CANDIDATES:
            $catalogDigest
        """.trimIndent()

        val rawJson = runWithFallback(primarySearchModel, fallbackSearchModel) { model, _ ->
            val buffer = StringBuilder()
            model.generateContentStream(prompt).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) buffer.append(delta)
            }
            buffer.toString()
        }

        if (rawJson.isBlank()) {
            throw IllegalStateException("AI returned an empty search response.")
        }

        val json = JSONObject(rawJson)
        val matchesArray = json.optJSONArray("matches") ?: return emptyList()
        val results = mutableListOf<AiSearchMatch>()
        for (i in 0 until matchesArray.length()) {
            val obj = matchesArray.optJSONObject(i) ?: continue
            val key = obj.optString("key")
            val candidate = byKey[key] ?: continue
            val score = obj.optInt("score", 60).coerceIn(1, 100)
            val themesArr = obj.optJSONArray("matchedThemes")
            val themes = if (themesArr != null) {
                (0 until themesArr.length())
                    .mapNotNull { themesArr.optString(it).trim().takeIf(String::isNotBlank) }
                    .take(4)
            } else emptyList()
            val reason = obj.optString("reason").trim()
                .ifBlank { "Matches key themes from your prompt based on metadata and synopsis." }
            results.add(AiSearchMatch(candidate, score, themes, reason))
        }
        return results.sortedByDescending { it.score }
    }

    suspend fun streamChapterTranslation(
        chapterTitle: String,
        plainParagraphs: List<String>,
        targetLanguage: String,
        customPrompt: String,
        onProgress: (translatedTitle: String, translatedBody: String) -> Unit
    ): Pair<String, String> {
        val resolvedInstruction = customPrompt
            .replace("{targetLanguage}", targetLanguage)
            .ifBlank {
                "Translate faithfully into $targetLanguage preserving paragraph breaks, tone, and names. Output only the translation."
            }

        // Translate title briefly first
        val translatedTitle = runWithFallback(primaryTextModel, fallbackTextModel) { model, _ ->
            val sb = StringBuilder()
            model.generateContentStream(
                "Translate ONLY this chapter title into $targetLanguage. Return just the title, nothing else:\n$chapterTitle"
            ).collect { chunk ->
                val delta = chunk.text
                if (!delta.isNullOrEmpty()) sb.append(delta)
            }
            sb.toString().trim().ifBlank { chapterTitle }
        }

        // Split chapter into ~3200-char chunks along paragraph boundaries for reliable streaming
        val chunks = mutableListOf<String>()
        val current = StringBuilder()
        for (p in plainParagraphs) {
            val clean = p.trim()
            if (clean.isEmpty()) continue
            if (current.isNotEmpty() && current.length + clean.length + 2 > 3200) {
                chunks.add(current.toString())
                current.clear()
            }
            if (current.isNotEmpty()) current.append("\n\n")
            current.append(clean)
        }
        if (current.isNotEmpty()) chunks.add(current.toString())

        if (chunks.isEmpty()) {
            return translatedTitle to ""
        }

        val fullTranslated = StringBuilder()
        for ((index, chunkText) in chunks.withIndex()) {
            currentCoroutineContext().ensureActive()
            if (index > 0) fullTranslated.append("\n\n")
            val chunkPrompt = """
                $resolvedInstruction

                Target language: $targetLanguage
                Keep paragraph separation using blank lines. Do not add extra headers, markdown fences, or explanations.

                TEXT TO TRANSLATE (part ${index + 1} of ${chunks.size}):
                $chunkText
            """.trimIndent()

            val baseSoFar = fullTranslated.toString()
            val translatedChunk = runWithFallback(primaryTextModel, fallbackTextModel) { model, _ ->
                val chunkBuf = StringBuilder()
                model.generateContentStream(chunkPrompt).collect { chunk ->
                    val delta = chunk.text
                    if (!delta.isNullOrEmpty()) {
                        chunkBuf.append(delta)
                        onProgress(translatedTitle, baseSoFar + chunkBuf.toString())
                    }
                }
                chunkBuf.toString().trim()
            }
            fullTranslated.append(translatedChunk)
            onProgress(translatedTitle, fullTranslated.toString())
        }

        return translatedTitle to fullTranslated.toString().trim()
    }
}
