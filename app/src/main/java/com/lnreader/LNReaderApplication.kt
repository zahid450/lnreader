package com.lnreader

import android.app.Application
import com.lnreader.data.local.AppDatabase
import com.lnreader.data.preferences.SettingsDataStore
import com.lnreader.data.repository.LNReaderRepository

class LNReaderApplication : Application() {
    val database: AppDatabase by lazy { AppDatabase.getInstance(this) }
    val repository: LNReaderRepository by lazy { LNReaderRepository(database) }
    val settingsStore: SettingsDataStore by lazy { SettingsDataStore(this) }
}
