package com.sargaverse.corecontrol.domain.repository

import kotlinx.coroutines.flow.Flow

/**
 * Repository for managing application preferences and safety settings via DataStore.
 *
 * The saved offline-core set is the user's desired core configuration: it is
 * written every time a core is successfully turned OFF/ON (individually or in
 * bulk) and is what the boot service re-applies after a reboot. sysfs
 * `/sys/devices/system/cpu/cpu<N>/online` itself is volatile — the kernel
 * brings every core back ONLINE on boot — so without this persisted set
 * there is nothing to restore and "Restore All Cores on Boot: OFF" can only
 * mean "do nothing", which is exactly the reported bug.
 */
interface SettingsRepository {
    val refreshIntervalMs: Flow<Long>
    val confirmBulkActions: Flow<Boolean>
    val confirmIndividualAction: Flow<Boolean>
    val restoreOnBoot: Flow<Boolean>

    /** CPU ids the user last left OFFLINE (never contains CPU 0). */
    val offlineCoreIds: Flow<Set<Int>>

    /**
     * Delay after BOOT_COMPLETED before the boot core configuration is
     * applied. During the delay all cores stay ONLINE (kernel default) so
     * boot / app loading is fast; afterwards the saved configuration is
     * applied (or all cores are restored ONLINE when [restoreOnBoot] is on).
     */
    val bootRestoreDelayMs: Flow<Long>

    /** Whether the app may check GitHub Releases for a newer version. */
    val checkForUpdates: Flow<Boolean>

    /** Epoch millis of the last automatic update check (0 = never). */
    val lastUpdateCheckMs: Flow<Long>

    /** Release version the user chose to skip, if any (e.g. "1.2.0"). */
    val skippedUpdateVersion: Flow<String?>

    suspend fun setRefreshIntervalMs(interval: Long)
    suspend fun setConfirmBulkActions(confirm: Boolean)
    suspend fun setConfirmIndividualAction(confirm: Boolean)
    suspend fun setRestoreOnBoot(enabled: Boolean)
    suspend fun setOfflineCoreIds(ids: Set<Int>)
    suspend fun setBootRestoreDelayMs(delayMs: Long)
    suspend fun setCheckForUpdates(enabled: Boolean)
    suspend fun setLastUpdateCheckMs(timestampMs: Long)
    suspend fun setSkippedUpdateVersion(version: String?)
}
