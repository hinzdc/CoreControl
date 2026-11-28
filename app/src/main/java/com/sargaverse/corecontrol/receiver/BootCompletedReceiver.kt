package com.sargaverse.corecontrol.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import com.sargaverse.corecontrol.data.settings.SettingsRepositoryImpl
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch

/**
 * BroadcastReceiver triggered when Android finishes booting.
 *
 * Behaviour:
 * - Configured boot delay is 0: apply the boot core configuration now
 *   (the use case still waits a short 2.5s for system stabilisation).
 * - Configured boot delay > 0: schedule the apply with AlarmManager and
 *   finish immediately, so this receiver is not held open for the whole
 *   delay. All cores stay ONLINE during the delay for fast boot loading;
 *   [BootApplyReceiver] then applies the saved configuration.
 *
 * What is applied depends on Settings:
 * - "Restore All Cores on Boot" ON  -> all eligible cores ONLINE.
 * - "Restore All Cores on Boot" OFF -> the saved offline-core set is
 *   re-applied (cores the user turned OFF go OFFLINE again). This is the
 *   fix for cores coming back online after reboot despite the switch
 *   being OFF: the kernel onlines every core on boot, so doing nothing
 *   on boot could never keep them offline.
 */
class BootCompletedReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "CoreControlBoot"
    }

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        Log.i(TAG, "Received boot event action: $action")

        val validActions = setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_LOCKED_BOOT_COMPLETED,
            "android.intent.action.QUICKBOOT_POWERON",
            "com.htc.intent.action.QUICKBOOT_POWERON"
        )

        if (action !in validActions) {
            return
        }

        val pendingResult = goAsync()

        receiverScope.launch {
            try {
                val appContext = context.applicationContext
                val delayMs = try {
                    SettingsRepositoryImpl(appContext).bootRestoreDelayMs.first()
                } catch (e: Exception) {
                    Log.w(TAG, "Could not read boot delay, using default 60s: ${e.message}")
                    SettingsRepositoryImpl.DEFAULT_BOOT_RESTORE_DELAY_MS
                }

                if (delayMs > 0L) {
                    BootRestoreRunner.scheduleDelayedApply(appContext, delayMs)
                } else {
                    BootRestoreRunner.run(appContext, applyDelay = true)
                }
            } catch (e: Exception) {
                Log.e(TAG, "Exception during boot handling: ${e.message}", e)
            } finally {
                Log.i(TAG, "BootCompletedReceiver async execution finished.")
                pendingResult.finish()
            }
        }
    }
}
