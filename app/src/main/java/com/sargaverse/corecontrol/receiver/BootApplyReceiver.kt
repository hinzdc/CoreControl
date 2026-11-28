package com.sargaverse.corecontrol.receiver

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * Fired by the AlarmManager alarm scheduled by [BootCompletedReceiver]
 * after the configured boot delay has elapsed. Applies the user's saved
 * core configuration (or restores all cores ONLINE when that is enabled).
 * The delay itself has already passed, so no further waiting is done here.
 */
class BootApplyReceiver : BroadcastReceiver() {

    companion object {
        private const val TAG = "CoreControlBoot"
    }

    private val receiverScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    override fun onReceive(context: Context, intent: Intent?) {
        if (intent?.action != BootRestoreRunner.ACTION_APPLY_BOOT_CORE_CONFIG) {
            return
        }
        Log.i(TAG, "Boot delay elapsed, applying saved core configuration.")

        val pendingResult = goAsync()
        receiverScope.launch {
            try {
                BootRestoreRunner.run(context, applyDelay = false)
            } finally {
                Log.i(TAG, "BootApplyReceiver async execution finished.")
                pendingResult.finish()
            }
        }
    }
}
