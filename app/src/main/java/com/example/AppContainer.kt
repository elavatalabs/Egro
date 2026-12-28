package com.example

import android.content.Context
import com.example.core.config.AppConfig
import com.example.core.config.ConfigState
import com.example.core.storage.DataStorePreferencesStorage
import com.example.core.storage.EncryptedSessionStorage
import com.example.core.storage.PreferencesStorage
import com.example.core.storage.SessionStorage
import com.example.data.remote.SupabaseErgoClient
import com.example.data.repository.ErgoRepository

class AppContainer(context: Context) {
    private val appContext = context.applicationContext

    val sessionStorage: SessionStorage = EncryptedSessionStorage(appContext)
    val prefsStorage: PreferencesStorage = DataStorePreferencesStorage(appContext)

    fun resolveConfig(): ConfigState = AppConfig.resolve()

    fun createRepository(configState: ConfigState): ErgoRepository? {
        return when (configState) {
            is ConfigState.Ready -> ErgoRepository(
                backend = SupabaseErgoClient(configState.config),
                sessionStorage = sessionStorage,
                prefsStorage = prefsStorage
            )
            is ConfigState.SetupRequired -> null
        }
    }
}
