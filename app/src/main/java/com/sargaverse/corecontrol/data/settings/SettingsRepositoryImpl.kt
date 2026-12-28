package com.sargaverse.corecontrol.data.settings

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import com.sargaverse.corecontrol.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.map
import java.io.IOException

val Context.dataStore: DataStore<Preferences> by preferencesDataStore(name = "core_control_settings")

class SettingsRepositoryImpl(
    private val context: Context
) : SettingsRepository {

    companion object {
        val KEY_REFRESH_INTERVAL_MS = longPreferencesKey("refresh_interval_ms")
        val KEY_CONFIRM_BULK_ACTIONS = booleanPreferencesKey("confirm_bulk_actions")
        val KEY_CONFIRM_INDIVIDUAL_ACTION = booleanPreferencesKey("confirm_individual_action")
        val KEY_RESTORE_ON_BOOT = booleanPreferencesKey("restore_on_boot")
        val KEY_OFFLINE_CORE_IDS = stringPreferencesKey("offline_core_ids")
        val KEY_BOOT_RESTORE_DELAY_MS = longPreferencesKey("boot_restore_delay_ms")
        val KEY_CHECK_FOR_UPDATES = booleanPreferencesKey("check_for_updates")
        val KEY_LAST_UPDATE_CHECK_MS = longPreferencesKey("last_update_check_ms")
        val KEY_SKIPPED_UPDATE_VERSION = stringPreferencesKey("skipped_update_version")

        const val DEFAULT_REFRESH_INTERVAL_MS = 2000L
        const val DEFAULT_RESTORE_ON_BOOT = true

        /** Default boot delay: 60s of all-cores-online for fast boot load. */
        const val DEFAULT_BOOT_RESTORE_DELAY_MS = 60_000L

        fun encodeOfflineCoreIds(ids: Set<Int>): String =
            ids.filter { it != 0 }.sorted().joinToString(",")

        fun decodeOfflineCoreIds(raw: String?): Set<Int> =
            raw.orEmpty().split(",")
                .mapNotNull { it.trim().toIntOrNull() }
                .filter { it in 1..127 }
                .toSet()
    }

    override val refreshIntervalMs: Flow<Long> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            (preferences[KEY_REFRESH_INTERVAL_MS] ?: DEFAULT_REFRESH_INTERVAL_MS)
                .coerceIn(500L, 60_000L)
        }

    override val confirmBulkActions: Flow<Boolean> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[KEY_CONFIRM_BULK_ACTIONS] ?: true
        }

    override val confirmIndividualAction: Flow<Boolean> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[KEY_CONFIRM_INDIVIDUAL_ACTION] ?: false
        }

    override val restoreOnBoot: Flow<Boolean> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[KEY_RESTORE_ON_BOOT] ?: DEFAULT_RESTORE_ON_BOOT
        }

    override val offlineCoreIds: Flow<Set<Int>> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            decodeOfflineCoreIds(preferences[KEY_OFFLINE_CORE_IDS])
        }

    override val bootRestoreDelayMs: Flow<Long> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            (preferences[KEY_BOOT_RESTORE_DELAY_MS] ?: DEFAULT_BOOT_RESTORE_DELAY_MS)
                .coerceAtLeast(0L)
        }

    override val checkForUpdates: Flow<Boolean> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[KEY_CHECK_FOR_UPDATES] ?: true
        }

    override val lastUpdateCheckMs: Flow<Long> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[KEY_LAST_UPDATE_CHECK_MS] ?: 0L
        }

    override val skippedUpdateVersion: Flow<String?> = context.dataStore.data
        .catch { exception ->
            if (exception is IOException) emit(emptyPreferences()) else throw exception
        }
        .map { preferences ->
            preferences[KEY_SKIPPED_UPDATE_VERSION]
        }

    override suspend fun setRefreshIntervalMs(interval: Long) {
        context.dataStore.edit { preferences ->
            preferences[KEY_REFRESH_INTERVAL_MS] = interval.coerceIn(500L, 60_000L)
        }
    }

    override suspend fun setConfirmBulkActions(confirm: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_CONFIRM_BULK_ACTIONS] = confirm
        }
    }

    override suspend fun setConfirmIndividualAction(confirm: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_CONFIRM_INDIVIDUAL_ACTION] = confirm
        }
    }

    override suspend fun setRestoreOnBoot(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_RESTORE_ON_BOOT] = enabled
        }
    }

    override suspend fun setOfflineCoreIds(ids: Set<Int>) {
        context.dataStore.edit { preferences ->
            preferences[KEY_OFFLINE_CORE_IDS] = encodeOfflineCoreIds(ids)
        }
    }

    override suspend fun setBootRestoreDelayMs(delayMs: Long) {
        context.dataStore.edit { preferences ->
            preferences[KEY_BOOT_RESTORE_DELAY_MS] = delayMs.coerceAtLeast(0L)
        }
    }

    override suspend fun setCheckForUpdates(enabled: Boolean) {
        context.dataStore.edit { preferences ->
            preferences[KEY_CHECK_FOR_UPDATES] = enabled
        }
    }

    override suspend fun setLastUpdateCheckMs(timestampMs: Long) {
        context.dataStore.edit { preferences ->
            preferences[KEY_LAST_UPDATE_CHECK_MS] = timestampMs.coerceAtLeast(0L)
        }
    }

    override suspend fun setSkippedUpdateVersion(version: String?) {
        context.dataStore.edit { preferences ->
            if (version.isNullOrBlank()) {
                preferences.remove(KEY_SKIPPED_UPDATE_VERSION)
            } else {
                preferences[KEY_SKIPPED_UPDATE_VERSION] = version
            }
        }
    }
}
