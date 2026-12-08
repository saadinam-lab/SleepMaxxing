package com.saad.sweetrelief.scheduler

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.PowerManager
import androidx.core.content.ContextCompat

/**
 * Receives exact wakeup broadcasts from AlarmManager, acquires a brief partial WakeLock so the CPU
 * cannot sleep mid-handoff, and elevates into [AlarmTriggerService].
 */
class AlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val isTestAlarm = intent.getBooleanExtra(StealthScheduler.EXTRA_IS_TEST_ALARM, false)

        val powerManager = context.getSystemService(PowerManager::class.java)
        val wakeLock = powerManager?.newWakeLock(
            PowerManager.PARTIAL_WAKE_LOCK,
            WAKELOCK_TAG
        )?.apply {
            setReferenceCounted(false)
            acquire(WAKELOCK_TIMEOUT_MS)
        }

        val serviceIntent = Intent(context, AlarmTriggerService::class.java).apply {
            action = AlarmTriggerService.ACTION_START_ALARM
            putExtra(StealthScheduler.EXTRA_IS_TEST_ALARM, isTestAlarm)
        }

        runCatching {
            ContextCompat.startForegroundService(context, serviceIntent)
        }.onFailure {
            wakeLock?.let { lock ->
                if (lock.isHeld) lock.release()
            }
        }
    }

    companion object {
        private const val WAKELOCK_TAG = "SleepMaxxing::AlarmReceiverWakeLock"
        private const val WAKELOCK_TIMEOUT_MS = 60_000L
    }
}
