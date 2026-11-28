package com.sargaverse.corecontrol.domain.usecase

import com.sargaverse.corecontrol.domain.model.OperationAction
import com.sargaverse.corecontrol.domain.model.OperationLog
import com.sargaverse.corecontrol.domain.model.OperationResult
import com.sargaverse.corecontrol.domain.repository.CpuRepository
import com.sargaverse.corecontrol.domain.repository.OperationLogRepository
import com.sargaverse.corecontrol.domain.repository.SettingsRepository
import kotlinx.coroutines.flow.first

/**
 * Use case to perform bulk online or bulk offline operations on eligible CPU cores.
 *
 * On success, the resulting desired state is persisted in
 * [SettingsRepository] so the boot service can re-apply it after a reboot.
 * Only cores whose transition was verified successful update the saved set;
 * preserved cores (CPU0 and one head per cluster) stay ONLINE and are never
 * recorded as offline.
 */
class BulkCpuControlUseCase(
    private val cpuRepository: CpuRepository,
    private val logRepository: OperationLogRepository,
    private val settingsRepository: SettingsRepository
) {
    suspend fun turnAllOn(): List<OperationResult> {
        val startTime = System.currentTimeMillis()
        val results = cpuRepository.bulkSetCpus(targetOnline = true)
        val duration = System.currentTimeMillis() - startTime

        persistSuccessfulResults(results)
        for (res in results) {
            val cpuId = when (res) {
                is OperationResult.Success -> res.cpuId
                is OperationResult.Failure -> res.cpuId
            }
            logRepository.addLog(
                OperationLog(
                    cpuId = cpuId,
                    action = OperationAction.BULK_ALL_ON,
                    result = res,
                    durationMs = duration
                )
            )
        }
        return results
    }

    suspend fun turnAllOff(): List<OperationResult> {
        val startTime = System.currentTimeMillis()
        val results = cpuRepository.bulkSetCpus(targetOnline = false)
        val duration = System.currentTimeMillis() - startTime

        persistSuccessfulResults(results)
        for (res in results) {
            val cpuId = when (res) {
                is OperationResult.Success -> res.cpuId
                is OperationResult.Failure -> res.cpuId
            }
            logRepository.addLog(
                OperationLog(
                    cpuId = cpuId,
                    action = OperationAction.BULK_ALL_OFF,
                    result = res,
                    durationMs = duration
                )
            )
        }
        return results
    }

    private suspend fun persistSuccessfulResults(results: List<OperationResult>) {
        val saved = settingsRepository.offlineCoreIds.first().toMutableSet()
        var changed = false
        for (res in results) {
            if (res !is OperationResult.Success) continue
            if (res.targetOnline) {
                changed = saved.remove(res.cpuId) || changed
            } else {
                changed = saved.add(res.cpuId) || changed
            }
        }
        if (changed) settingsRepository.setOfflineCoreIds(saved)
    }
}
