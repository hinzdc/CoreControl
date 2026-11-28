package com.sargaverse.corecontrol.domain.usecase

import android.util.Log
import com.sargaverse.corecontrol.domain.model.CpuCore
import com.sargaverse.corecontrol.domain.model.OperationAction
import com.sargaverse.corecontrol.domain.model.OperationLog
import com.sargaverse.corecontrol.domain.model.OperationResult
import com.sargaverse.corecontrol.domain.repository.CpuRepository
import com.sargaverse.corecontrol.domain.repository.OperationLogRepository
import com.sargaverse.corecontrol.domain.repository.RootRepository
import com.sargaverse.corecontrol.domain.repository.SettingsRepository
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first

/**
 * UseCase executed on system boot to apply the user's core configuration.
 *
 * Why this exists (the reported bug): sysfs `cpu<N>/online` is volatile —
 * the kernel brings every core back ONLINE on boot, and before this fix the
 * app never persisted which cores the user had turned OFF. So with
 * "Restore All Cores on Boot" disabled the boot receiver simply did nothing
 * and the cores came back online anyway. "Disabled" must mean "re-apply my
 * saved configuration", not "do nothing".
 *
 * Behaviour:
 * - Waits [bootRestoreDelayMs] after BOOT_COMPLETED (default 60s). During
 *   the delay all cores stay ONLINE (kernel default) so boot and app
 *   loading run at full speed. With a 0s delay only a short 2.5s
 *   stabilisation wait is used.
 * - Then checks root, scans sysfs, and:
 *   - [restoreOnBoot] ON  -> bring every eligible offline core ONLINE
 *     (previous behaviour) and drop those cores from the saved offline set.
 *   - [restoreOnBoot] OFF -> re-apply the saved offline set: every saved
 *     core that the kernel brought back ONLINE is turned OFF again.
 *     Cores already OFFLINE are left untouched (no-op).
 * - CPU0 is never touched in either mode.
 *
 * @param applyDelay false when the caller already waited (e.g. the
 *   AlarmManager path in [BootCompletedReceiver], which schedules the
 *   delayed apply so the BOOT_COMPLETED receiver itself is not held open
 *   for up to 2 minutes).
 */
class RestoreCoresOnBootUseCase(
    private val cpuRepository: CpuRepository,
    private val rootRepository: RootRepository,
    private val settingsRepository: SettingsRepository,
    private val logRepository: OperationLogRepository
) {
    companion object {
        private const val TAG = "BootRestore"

        /** Short stabilisation wait used when the configured delay is 0. */
        private const val MIN_STARTUP_DELAY_MS = 2500L
        private const val RETRY_DELAY_MS = 1500L
        private const val MAX_RETRIES = 2

        private fun logI(tag: String, msg: String) {
            try {
                Log.i(tag, msg)
            } catch (_: Throwable) {
                println("[$tag] $msg")
            }
        }

        private fun logW(tag: String, msg: String) {
            try {
                Log.w(tag, msg)
            } catch (_: Throwable) {
                println("[$tag] WARN: $msg")
            }
        }
    }

    suspend operator fun invoke(applyDelay: Boolean = true): List<OperationResult> {
        val startTime = System.currentTimeMillis()

        val restoreAllOnBoot = settingsRepository.restoreOnBoot.first()
        val configuredDelayMs = settingsRepository.bootRestoreDelayMs.first()
        val savedOfflineIds = settingsRepository.offlineCoreIds.first()

        // 1. Wait out the configured boot delay so the system can load fast
        //    with all cores online. The delay is skipped when the caller
        //    (AlarmManager path) already waited for it.
        if (applyDelay) {
            val waitMs = maxOf(configuredDelayMs, MIN_STARTUP_DELAY_MS)
            logI(TAG, "Boot config: waiting ${waitMs}ms after boot (all cores ONLINE meanwhile)...")
            delay(waitMs)
        }

        // 2. Check root access (KernelSU / SU)
        val rootStatus = rootRepository.checkRootStatus()
        if (!rootStatus.isGranted) {
            logW(TAG, "Boot restore aborted: Root access not granted.")
            return emptyList()
        }

        // 3. Scan available CPU cores
        val detectedCores = cpuRepository.detectCpus()

        return if (restoreAllOnBoot) {
            restoreAllOnline(detectedCores, startTime)
        } else {
            reapplySavedOffline(detectedCores, savedOfflineIds, startTime)
        }
    }

    /** Previous behaviour: bring every eligible offline core ONLINE. */
    private suspend fun restoreAllOnline(
        detectedCores: List<CpuCore>,
        startTime: Long
    ): List<OperationResult> {
        // Eligible cores: must be currently offline, support hotplug, and NOT be CPU0
        val eligibleOfflineCores = detectedCores.filter { core ->
            !core.isOnline && core.hotplugSupported && core.cpuId != 0
        }

        if (eligibleOfflineCores.isEmpty()) {
            logI(TAG, "Boot restore: All eligible cores are already ONLINE.")
            return emptyList()
        }

        logI(TAG, "Boot restore: Found ${eligibleOfflineCores.size} offline cores to activate: ${eligibleOfflineCores.map { it.cpuId }}")
        val results = applyWithRetries(
            cores = eligibleOfflineCores,
            targetOnline = true,
            action = OperationAction.BOOT_RESTORE,
            startTime = startTime
        )

        // These cores are now ONLINE by user choice: drop them from the
        // saved offline set so a later boot with restore-all OFF does not
        // unexpectedly turn them OFF again.
        val broughtOnline = results
            .filterIsInstance<OperationResult.Success>()
            .map { it.cpuId }
            .toSet()
        if (broughtOnline.isNotEmpty()) {
            val saved = settingsRepository.offlineCoreIds.first().toMutableSet()
            if (saved.removeAll(broughtOnline)) {
                settingsRepository.setOfflineCoreIds(saved)
            }
        }

        logI(TAG, "Boot restore completed. Activated ${results.count { it is OperationResult.Success }} of ${eligibleOfflineCores.size} cores.")
        return results
    }

    /**
     * New behaviour (the bug fix): re-apply the saved offline set.
     * Only saved cores that are currently ONLINE are touched — a core the
     * kernel left OFFLINE is already in the desired state.
     */
    private suspend fun reapplySavedOffline(
        detectedCores: List<CpuCore>,
        savedOfflineIds: Set<Int>,
        startTime: Long
    ): List<OperationResult> {
        if (savedOfflineIds.isEmpty()) {
            logI(TAG, "Boot restore: No saved offline cores to re-apply.")
            return emptyList()
        }

        val toOffline = detectedCores.filter { core ->
            core.cpuId in savedOfflineIds &&
                core.isOnline && core.hotplugSupported && core.cpuId != 0
        }

        if (toOffline.isEmpty()) {
            logI(TAG, "Boot restore: Saved offline cores are already OFFLINE: $savedOfflineIds")
            return emptyList()
        }

        logI(TAG, "Boot restore: Re-applying saved offline cores after boot delay: ${toOffline.map { it.cpuId }}")
        val results = applyWithRetries(
            cores = toOffline,
            targetOnline = false,
            action = OperationAction.BOOT_APPLY_SAVED,
            startTime = startTime
        )
        logI(TAG, "Boot restore completed. Took offline ${results.count { it is OperationResult.Success }} of ${toOffline.size} saved cores.")
        return results
    }

    private suspend fun applyWithRetries(
        cores: List<CpuCore>,
        targetOnline: Boolean,
        action: OperationAction,
        startTime: Long
    ): List<OperationResult> {
        val results = mutableListOf<OperationResult>()
        for (core in cores) {
            var attempt = 0
            var result: OperationResult? = null

            while (attempt < MAX_RETRIES) {
                attempt++
                result = cpuRepository.toggleCpuCore(core.cpuId, targetOnline = targetOnline)
                if (result is OperationResult.Success) {
                    break
                }
                if (attempt < MAX_RETRIES) {
                    delay(RETRY_DELAY_MS)
                }
            }

            val finalResult = result ?: OperationResult.Failure(
                cpuId = core.cpuId,
                targetOnline = targetOnline,
                errorMessage = "Boot restore failed after $MAX_RETRIES attempts."
            )
            results.add(finalResult)

            // Audit log
            logRepository.addLog(
                OperationLog(
                    cpuId = core.cpuId,
                    action = action,
                    result = finalResult,
                    durationMs = System.currentTimeMillis() - startTime
                )
            )
        }
        return results
    }
}
