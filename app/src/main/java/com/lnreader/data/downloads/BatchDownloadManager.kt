package com.lnreader.data.downloads

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.Uri
import com.lnreader.data.exporter.BatchEpubExportManager
import com.lnreader.data.local.DownloadQueueEntity
import com.lnreader.data.preferences.AutoDownloadScope
import com.lnreader.data.preferences.SettingsDataStore
import com.lnreader.data.remote.CloudflareChallengeException
import com.lnreader.data.remote.CloudflareDetector
import com.lnreader.data.remote.GutendexService
import com.lnreader.data.repository.LNReaderRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

data class DownloadQueueRuntimeState(
    val isPaused: Boolean = false,
    val isProcessing: Boolean = false,
    val waitingForWifi: Boolean = false,
    val activeNovelName: String = ""
)

class BatchDownloadManager(
    private val context: Context,
    private val repository: LNReaderRepository,
    private val settingsStore: SettingsDataStore,
    private val exportManager: BatchEpubExportManager
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var workerJob: Job? = null

    val queueFlow: Flow<List<DownloadQueueEntity>> = repository.downloadQueue

    private val _runtimeState = MutableStateFlow(DownloadQueueRuntimeState())
    val runtimeState: StateFlow<DownloadQueueRuntimeState> = _runtimeState.asStateFlow()

    init {
        // Automatically retry Cloudflare-blocked queue items once WebView clears verification
        scope.launch {
            CloudflareDetector.retrySignal.collect { signal ->
                if (signal > 0L) {
                    retryCloudflareBlocked()
                }
            }
        }
    }

    fun isOnWifi(): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            ?: return false
        val network = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(network) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    suspend fun enqueueNovels(
        novelIds: List<Long>,
        unreadOnly: Boolean? = null,
        autoExportAfter: Boolean? = null,
        triggeredByAutoAdd: Boolean = false
    ): String {
        if (novelIds.isEmpty()) return "No novels selected."
        val settings = settingsStore.settingsFlow.first()

        if (triggeredByAutoAdd && !settings.autoDownloadOnAdd) {
            return ""
        }
        val effectiveUnreadOnly = unreadOnly ?: (settings.autoDownloadScope == AutoDownloadScope.UNREAD)
        val effectiveAutoExport = autoExportAfter ?: settings.autoExportEpubAfterDownload

        val novels = repository.getNovelsByIds(novelIds)
        for (novel in novels) {
            val chapters = repository.getChaptersForNovel(novel.id)
            val targetChapters = chapters.filter { !effectiveUnreadOnly || it.unread }
            val alreadyDone = targetChapters.count { it.isDownloaded }
            repository.upsertDownloadQueueItem(
                DownloadQueueEntity(
                    novelId = novel.id,
                    novelName = novel.name,
                    novelCover = novel.cover,
                    status = if (chapters.isNotEmpty() && alreadyDone == targetChapters.size) "SKIPPED" else "QUEUED",
                    completedChapters = alreadyDone,
                    totalChapters = targetChapters.size,
                    skippedChapters = alreadyDone,
                    autoExportAfter = effectiveAutoExport,
                    unreadOnly = effectiveUnreadOnly,
                    updatedAt = System.currentTimeMillis()
                )
            )
        }

        if (settings.autoDownloadWifiOnly && !isOnWifi()) {
            _runtimeState.value = _runtimeState.value.copy(waitingForWifi = true)
            return "Queued ${novels.size} novel(s) — waiting for Wi-Fi."
        }

        _runtimeState.value = _runtimeState.value.copy(waitingForWifi = false)
        startWorkerIfNeeded()
        return "Queued ${novels.size} novel(s) for download."
    }

    fun pause() {
        _runtimeState.value = _runtimeState.value.copy(isPaused = true, isProcessing = false)
        workerJob?.cancel()
    }

    fun resume() {
        _runtimeState.value = _runtimeState.value.copy(isPaused = false, waitingForWifi = false)
        startWorkerIfNeeded()
    }

    fun retryCloudflareBlocked() {
        scope.launch {
            val items = repository.downloadQueue.first()
            var changed = false
            items.filter { it.status == "CLOUDFLARE_BLOCKED" || it.status == "FAILED" }.forEach { item ->
                repository.upsertDownloadQueueItem(
                    item.copy(status = "QUEUED", errorMessage = null, challengedUrl = null, updatedAt = System.currentTimeMillis())
                )
                changed = true
            }
            if (changed) startWorkerIfNeeded()
        }
    }

    fun removeItem(id: Long) {
        scope.launch { repository.deleteDownloadQueueItem(id) }
    }

    fun clearCompleted() {
        scope.launch { repository.clearCompletedDownloadQueue() }
    }

    private fun startWorkerIfNeeded() {
        if (workerJob?.isActive == true || _runtimeState.value.isPaused) return
        workerJob = scope.launch {
            _runtimeState.value = _runtimeState.value.copy(isProcessing = true, waitingForWifi = false)
            val autoExportBatch = mutableListOf<Long>()
            try {
                while (!_runtimeState.value.isPaused) {
                    val settings = settingsStore.settingsFlow.first()
                    if (settings.autoDownloadWifiOnly && !isOnWifi()) {
                        _runtimeState.value = _runtimeState.value.copy(
                            isProcessing = false,
                            waitingForWifi = true
                        )
                        break
                    }

                    val next = repository.getNextPendingDownload() ?: break
                    _runtimeState.value = _runtimeState.value.copy(activeNovelName = next.novelName)

                    val novel = repository.getNovelById(next.novelId)
                    if (novel == null) {
                        repository.upsertDownloadQueueItem(
                            next.copy(status = "FAILED", errorMessage = "Novel removed from database.")
                        )
                        continue
                    }

                    if (novel.isLocal) {
                        val chapters = repository.getChaptersForNovel(novel.id)
                        repository.upsertDownloadQueueItem(
                            next.copy(
                                status = "SKIPPED",
                                completedChapters = chapters.size,
                                totalChapters = chapters.size,
                                skippedChapters = chapters.size,
                                errorMessage = "Local book is already stored offline.",
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        if (next.autoExportAfter) autoExportBatch.add(novel.id)
                        continue
                    }

                    repository.upsertDownloadQueueItem(
                        next.copy(status = "RUNNING", errorMessage = null, updatedAt = System.currentTimeMillis())
                    )

                    try {
                        val existing = repository.getChaptersForNovel(novel.id)
                        val needRemoteFetch = existing.isEmpty() || existing.any {
                            (!next.unreadOnly || it.unread) && !it.isDownloaded
                        }

                        if (!needRemoteFetch) {
                            repository.upsertDownloadQueueItem(
                                next.copy(
                                    status = "SKIPPED",
                                    completedChapters = existing.count { it.isDownloaded },
                                    totalChapters = existing.size,
                                    skippedChapters = existing.count { it.isDownloaded },
                                    errorMessage = "All selected chapters already downloaded.",
                                    updatedAt = System.currentTimeMillis()
                                )
                            )
                            if (next.autoExportAfter) autoExportBatch.add(novel.id)
                            continue
                        }

                        val syncedChapters = if (novel.pluginId == GutendexService.PLUGIN_ID) {
                            repository.syncGutenbergChapters(novel.id, forceRefresh = existing.isEmpty())
                        } else {
                            existing
                        }

                        val target = syncedChapters.filter { !next.unreadOnly || it.unread }
                        val downloadedCount = target.count { it.isDownloaded }
                        repository.upsertDownloadQueueItem(
                            next.copy(
                                status = "SUCCEEDED",
                                completedChapters = downloadedCount,
                                totalChapters = target.size,
                                skippedChapters = existing.count { it.isDownloaded },
                                errorMessage = null,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                        if (next.autoExportAfter && downloadedCount > 0) {
                            autoExportBatch.add(novel.id)
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: CloudflareChallengeException) {
                        // Isolate Cloudflare-blocked novel and keep processing the rest of the queue
                        repository.upsertDownloadQueueItem(
                            next.copy(
                                status = "CLOUDFLARE_BLOCKED",
                                errorMessage = e.challenge.reason,
                                challengedUrl = e.challenge.url,
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    } catch (e: Exception) {
                        repository.upsertDownloadQueueItem(
                            next.copy(
                                status = "FAILED",
                                errorMessage = e.message ?: "Download failed.",
                                updatedAt = System.currentTimeMillis()
                            )
                        )
                    }
                }

                // Chain into Batch EPUB Export Queue if requested and SAF folder is configured
                if (autoExportBatch.isNotEmpty()) {
                    val settings = settingsStore.settingsFlow.first()
                    if (settings.epubExportTreeUri.isNotBlank()) {
                        exportManager.enqueueBatchExport(
                            novelIds = autoExportBatch.distinct(),
                            treeUri = Uri.parse(settings.epubExportTreeUri),
                            skipExisting = settings.epubExportSkipExisting
                        )
                    }
                }
            } finally {
                _runtimeState.value = _runtimeState.value.copy(
                    isProcessing = false,
                    activeNovelName = ""
                )
            }
        }
    }
}
