package com.lnreader

import android.app.Application
import com.lnreader.data.downloads.BatchDownloadManager
import com.lnreader.data.exporter.BatchEpubExportManager
import com.lnreader.data.local.AppDatabase
import com.lnreader.data.preferences.SettingsDataStore
import com.lnreader.data.repository.LNReaderRepository

class LNReaderApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: LNReaderRepository by lazy { LNReaderRepository(database) }
    val settingsStore: SettingsDataStore by lazy { SettingsDataStore(this) }
    val exportManager: BatchEpubExportManager by lazy { BatchEpubExportManager(this, repository) }
    val downloadManager: BatchDownloadManager by lazy {
        BatchDownloadManager(this, repository, settingsStore, exportManager)
    }
}
