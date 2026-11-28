package com.sargaverse.corecontrol.receiver

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.SystemClock
import android.util.Log
import com.sargaverse.corecontrol.data.cpu.CpuRepositoryImpl
import com.sargaverse.corecontrol.data.cpu.SysfsCpuReader
import com.sargaverse.corecontrol.data.history.OperationLogRepositoryImpl
import com.sargaverse.corecontrol.data.root.RootEngine
import com.sargaverse.corecontrol.data.root.RootRepositoryImpl
import com.sargaverse.corecontrol.data.settings.SettingsRepositoryImpl
import com.sargaverse.corecontrol.domain.usecase.RestoreCoresOnBootUseCase

/**
 * Shared boot-restore execution used by [BootCompletedReceiver] (immediate
 * path) and [BootApplyReceiver] (delayed AlarmManager path).
 *
 * The delayed path exists because a BOOT_COMPLETED receiver must not be held
 * open with `goAsync()` for the whole configured boot delay (up to 2 min):
 * instead [BootCompletedReceiver] schedules an exact alarm and finishes
 * immediately, and the alarm fires [BootApplyReceiver] after the delay.
 */
internal object BootRestoreRunner {

    const val ACTION_APPLY_BOOT_CORE_CONFIG =
        "com.sargaverse.corecontrol.ACTION_APPLY_BOOT_CORE_CONFIG"

    private const val TAG = "CoreControlBoot"

    suspend fun run(context: Context, applyDelay: Boolean) {
        try {
            Log.i(TAG, "Initializing boot restoration services...")
            val appContext = context.applicationContext
            val rootEngine = RootEngine()
            val sysfsReader = SysfsCpuReader(rootEngine)
            val cpuRepo = CpuRepositoryImpl(sysfsReader, rootEngine)
            val rootRepo = RootRepositoryImpl(rootEngine)
            val settingsRepo = SettingsRepositoryImpl(appContext)
            val logRepo = OperationLogRepositoryImpl()

            val useCase = RestoreCoresOnBootUseCase(
                cpuRepository = cpuRepo,
                rootRepository = rootRepo,
                settingsRepository = settingsRepo,
                logRepository = logRepo
            )

            useCase(applyDelay = applyDelay)
        } catch (e: Exception) {
            Log.e(TAG, "Exception during boot CPU restoration: ${e.message}", e)
        }
    }

    /**
     * Schedule the delayed boot apply via AlarmManager. During the delay
     * all cores stay ONLINE (kernel default) so boot loading is fast.
     */
    fun scheduleDelayedApply(context: Context, delayMs: Long) {
        val triggerAt = SystemClock.elapsedRealtime() + delayMs
        val intent = Intent(context, BootApplyReceiver::class.java).apply {
            action = ACTION_APPLY_BOOT_CORE_CONFIG
        }
        val pendingIntent = PendingIntent.getBroadcast(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val canScheduleExact =
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S || alarmManager.canScheduleExactAlarms()
        if (canScheduleExact) {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAt,
                pendingIntent
            )
        } else {
            // Exact-alarm permission revoked: fall back to an inexact alarm.
            alarmManager.setAndAllowWhileIdle(
                AlarmManager.ELAPSED_REALTIME_WAKEUP,
                triggerAt,
                pendingIntent
            )
        }
        Log.i(TAG, "Boot core config scheduled in ${delayMs}ms via AlarmManager (exact=$canScheduleExact).")
    }
}
