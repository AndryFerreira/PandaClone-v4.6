package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

private val Context.pandaDataStore by preferencesDataStore(name = "panda_clone_prefs")

data class PandaSettings(
    val globalNotificationMirroring: Boolean = true,
    val autoSyncProfileApps: Boolean = true,
    val lastVerificationTimestamp: Long = 0L,
    val themeMode: String = "LOGO",
    val space1Name: String = "PERSONAL",
    val space2Name: String = "TRABAJO",
    val activeSpaceId: Int = 1,
)

class PandaClonePreferences(private val context: Context) {

    val settingsFlow: Flow<PandaSettings> = context.pandaDataStore.data.map { prefs ->
        PandaSettings(
            globalNotificationMirroring = prefs[KEY_GLOBAL_MIRROR] ?: true,
            autoSyncProfileApps = prefs[KEY_AUTO_SYNC] ?: true,
            lastVerificationTimestamp = prefs[KEY_LAST_VERIFY] ?: 0L,
            themeMode = prefs[KEY_THEME_MODE] ?: "LOGO",
            space1Name = prefs[KEY_SPACE1_NAME] ?: "PERSONAL",
            space2Name = prefs[KEY_SPACE2_NAME] ?: "TRABAJO",
            activeSpaceId = prefs[KEY_ACTIVE_SPACE] ?: 1,
        )
    }

    suspend fun setGlobalNotificationMirroring(enabled: Boolean) {
        context.pandaDataStore.edit { it[KEY_GLOBAL_MIRROR] = enabled }
    }

    suspend fun setAutoSyncProfileApps(enabled: Boolean) {
        context.pandaDataStore.edit { it[KEY_AUTO_SYNC] = enabled }
    }

    suspend fun setLastVerificationTimestamp(timestamp: Long) {
        context.pandaDataStore.edit { it[KEY_LAST_VERIFY] = timestamp }
    }

    suspend fun setThemeMode(mode: String) {
        context.pandaDataStore.edit { it[KEY_THEME_MODE] = mode }
    }

    suspend fun setSpaceName(spaceId: Int, name: String) {
        context.pandaDataStore.edit {
            if (spaceId == 2) it[KEY_SPACE2_NAME] = name else it[KEY_SPACE1_NAME] = name
        }
    }

    suspend fun setActiveSpaceId(spaceId: Int) {
        context.pandaDataStore.edit { it[KEY_ACTIVE_SPACE] = spaceId }
    }

    companion object {
        private val KEY_GLOBAL_MIRROR = booleanPreferencesKey("global_notification_mirroring")
        private val KEY_AUTO_SYNC = booleanPreferencesKey("auto_sync_profile_apps")
        private val KEY_LAST_VERIFY = longPreferencesKey("last_verification_timestamp")
        private val KEY_THEME_MODE = stringPreferencesKey("theme_mode")
        private val KEY_SPACE1_NAME = stringPreferencesKey("space1_name")
        private val KEY_SPACE2_NAME = stringPreferencesKey("space2_name")
        private val KEY_ACTIVE_SPACE = intPreferencesKey("active_space_id")
    }
}
