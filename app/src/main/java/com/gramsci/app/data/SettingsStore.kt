package com.gramsci.app.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "gramsci_settings")

data class Settings(
    val folderUri: String = "",
    val onboardingDone: Boolean = false,
    val themeMode: String = "system", // system | light | dark
    val dynamicColor: Boolean = false,
    val compactList: Boolean = false,
    val showCovers: Boolean = true,
    val updateRepo: String = "agentesocialista/Gramsci_musicdownloader",
    val autoUpdate: Boolean = true,
)

class SettingsStore(private val context: Context) {
    private val folderUri = stringPreferencesKey("folder_uri")
    private val onboardingDone = booleanPreferencesKey("onboarding_done")
    private val themeMode = stringPreferencesKey("theme_mode")
    private val dynamicColor = booleanPreferencesKey("dynamic_color")
    private val compactList = booleanPreferencesKey("compact_list")
    private val showCovers = booleanPreferencesKey("show_covers")
    private val updateRepo = stringPreferencesKey("update_repo")
    private val autoUpdate = booleanPreferencesKey("auto_update")

    val settings: Flow<Settings> = context.dataStore.data.map { prefs ->
        Settings(
            folderUri = prefs[folderUri] ?: "",
            onboardingDone = prefs[onboardingDone] ?: false,
            themeMode = prefs[themeMode] ?: "system",
            dynamicColor = prefs[dynamicColor] ?: false,
            compactList = prefs[compactList] ?: false,
            showCovers = prefs[showCovers] ?: true,
            updateRepo = prefs[updateRepo] ?: "agentesocialista/Gramsci_musicdownloader",
            autoUpdate = prefs[autoUpdate] ?: true,
        )
    }

    suspend fun setFolder(uri: String) = context.dataStore.edit { it[folderUri] = uri }

    suspend fun setOnboardingDone(done: Boolean) = context.dataStore.edit { it[onboardingDone] = done }

    suspend fun setThemeMode(mode: String) = context.dataStore.edit { it[themeMode] = mode }

    suspend fun setDynamicColor(enabled: Boolean) = context.dataStore.edit { it[dynamicColor] = enabled }

    suspend fun setCompactList(enabled: Boolean) = context.dataStore.edit { it[compactList] = enabled }

    suspend fun setShowCovers(enabled: Boolean) = context.dataStore.edit { it[showCovers] = enabled }

    suspend fun setUpdateRepo(repo: String) = context.dataStore.edit { it[updateRepo] = repo }

    suspend fun setAutoUpdate(enabled: Boolean) = context.dataStore.edit { it[autoUpdate] = enabled }
}
