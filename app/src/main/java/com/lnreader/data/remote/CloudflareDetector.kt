package com.lnreader.data.remote

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.Response
import java.io.IOException

data class CloudflareChallenge(
    val url: String,
    val sourceName: String,
    val statusCode: Int,
    val reason: String,
    val detectedAt: Long = System.currentTimeMillis()
)

class CloudflareChallengeException(
    val challenge: CloudflareChallenge
) : IOException("Verification required (${challenge.statusCode}): ${challenge.reason}")

object CloudflareDetector {
    private val _activeChallenge = MutableStateFlow<CloudflareChallenge?>(null)
    val activeChallenge: StateFlow<CloudflareChallenge?> = _activeChallenge.asStateFlow()

    private val _retrySignal = MutableStateFlow(0L)
    val retrySignal: StateFlow<Long> = _retrySignal.asStateFlow()

    private var pendingRetryUrl: String? = null

    private val challengeMarkers = listOf(
        "just a moment...",
        "checking your browser before accessing",
        "cf-browser-verification",
        "cf_chl_opt",
        "__cf_chl_jschl_tk__",
        "attention required! | cloudflare",
        "challenges.cloudflare.com",
        "enable javascript and cookies to continue",
        "turnstile"
    )

    fun isChallengeStatus(code: Int): Boolean = code == 403 || code == 503 || code == 429

    fun inspectResponse(
        url: String,
        sourceName: String,
        response: Response,
        bodyPreview: String
    ): CloudflareChallenge? {
        val code = response.code
        val hasCfRay = !response.header("cf-ray").isNullOrBlank()
        val hasCfMitigated = !response.header("cf-mitigated").isNullOrBlank()
        val server = response.header("server").orEmpty().lowercase()
        val lowerBody = bodyPreview.take(8000).lowercase()
        val markerHit = challengeMarkers.firstOrNull { it in lowerBody }

        val detected = when {
            hasCfMitigated -> "Cloudflare challenge header detected"
            isChallengeStatus(code) && (hasCfRay || "cloudflare" in server) ->
                "HTTP $code with Cloudflare protection"
            isChallengeStatus(code) && markerHit != null ->
                "HTTP $code bot challenge ($markerHit)"
            markerHit != null && lowerBody.contains("<html") ->
                "Bot verification page detected"
            else -> null
        }

        return detected?.let { reason ->
            CloudflareChallenge(
                url = url,
                sourceName = sourceName,
                statusCode = code,
                reason = reason
            )
        }
    }

    fun report(challenge: CloudflareChallenge) {
        pendingRetryUrl = challenge.url
        _activeChallenge.value = challenge
    }

    fun dismiss() {
        _activeChallenge.value = null
    }

    fun consumeClearedChallenge(clearedUrl: String) {
        val current = _activeChallenge.value
        if (current != null && (clearedUrl.isBlank() || sameHost(current.url, clearedUrl) || sameHost(pendingRetryUrl.orEmpty(), clearedUrl))) {
            _activeChallenge.value = null
            pendingRetryUrl = null
            _retrySignal.value = System.currentTimeMillis()
        }
    }

    private fun sameHost(a: String, b: String): Boolean {
        val hostA = runCatching { java.net.URI(a).host }.getOrNull()?.lowercase()
        val hostB = runCatching { java.net.URI(b).host }.getOrNull()?.lowercase()
        return !hostA.isNullOrBlank() && hostA == hostB
    }
}
