package com.saad.sweetrelief.scheduler

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import com.saad.sweetrelief.data.HiddenTargetVault
import com.saad.sweetrelief.data.SleepSettings
import com.saad.sweetrelief.data.SleepSettingsDataStore
import com.saad.sweetrelief.util.SleepTimeCalculator

/**
 * Schedules hidden exact wakeups without ever calling AlarmManager.setAlarmClock().
 *
 * Calling setAlarmClock() displays a status-bar alarm icon and shows the next alarm timestamp on
 * Samsung One UI / Android lock screens, which spoils the surprise. Instead, we exclusively use
 * AlarmManager.setExactAndAllowWhileIdle(RTC_WAKEUP, ...) backed by USE_EXACT_ALARM.
 */
object StealthScheduler {

    private const val REQUEST_CODE_STEALTH_ALARM = 1001
    private const val REQUEST_CODE_TEST_ALARM = 1002
    private const val TEST_DELAY_MILLIS = 60_000L

    /**
     * Picks a new random future trigger timestamp inside the user's Nightly Window, persists it
     * in EncryptedSharedPreferences + DataStore backup, and arms AlarmManager stealthily.
     */
    suspend fun armAndScheduleNext(context: Context, settings: SleepSettings) {
        val appContext = context.applicationContext
        val dataStore = SleepSettingsDataStore(appContext)
        val vault = HiddenTargetVault(appContext)

        val armedSettings = settings.copy(isArmed = true)
        val triggerAtMillis = SleepTimeCalculator.computeRandomTriggerEpochMillis(
            windowStartMinutes = armedSettings.windowStartMinutes,
            windowEndMinutes = armedSettings.windowEndMinutes,
            frequencyPreset = armedSettings.frequencyPreset,
            activeDaysOfWeek = armedSettings.activeDaysOfWeek
        )

        dataStore.updateIsArmed(true)
        dataStore.saveHiddenTargetBackup(triggerAtMillis)
        vault.saveHiddenSchedule(triggerAtMillis, armedSettings)

        scheduleExactStealthWakeup(
            context = appContext,
            triggerAtMillis = triggerAtMillis,
            requestCode = REQUEST_CODE_STEALTH_ALARM,
            isTestAlarm = false
        )
    }

    /**
     * Cancels any active hidden alarm and clears the stored trigger timestamp.
     */
    suspend fun disarm(context: Context) {
        val appContext = context.applicationContext
        val dataStore = SleepSettingsDataStore(appContext)
        val vault = HiddenTargetVault(appContext)

        cancelAlarm(appContext, REQUEST_CODE_STEALTH_ALARM, isTestAlarm = false)
        dataStore.updateIsArmed(false)
        dataStore.saveHiddenTargetBackup(null)
        vault.clearHiddenTarget(isArmed = false)
    }

    /**
     * Schedules a one-off debug test alarm exactly 60 seconds from now via setExactAndAllowWhileIdle.
     * Returns the trigger epoch millis for local UI countdown display of the 60-second debug timer.
     */
    fun scheduleTestIn60Seconds(context: Context): Long {
        val appContext = context.applicationContext
        val triggerAtMillis = System.currentTimeMillis() + TEST_DELAY_MILLIS
        scheduleExactStealthWakeup(
            context = appContext,
            triggerAtMillis = triggerAtMillis,
            requestCode = REQUEST_CODE_TEST_ALARM,
            isTestAlarm = true
        )
        return triggerAtMillis
    }

    fun cancelTestAlarm(context: Context) {
        cancelAlarm(context.applicationContext, REQUEST_CODE_TEST_ALARM, isTestAlarm = true)
    }

    /**
     * Called on device reboot or app update (and when settings change while armed).
     * Re-registers the persisted hidden target timestamp if still in the future, or picks a fresh
     * random night if the stored target already elapsed while the phone was powered off.
     */
    suspend fun reconcileOnBootOrUpdate(context: Context) {
        val appContext = context.applicationContext
        val vault = HiddenTargetVault(appContext)
        val dataStore = SleepSettingsDataStore(appContext)

        val settings = runCatching { dataStore.getCurrentSettings() }
            .getOrElse { vault.readFallbackSettings() }

        if (!settings.isArmed) {
            return
        }

        val storedTarget = vault.readHiddenTargetEpochMillis()
            ?: runCatching { dataStore.readHiddenTargetBackup() }.getOrNull()

        val nowMillis = System.currentTimeMillis()
        if (storedTarget != null && storedTarget > nowMillis + 5_000L) {
            scheduleExactStealthWakeup(
                context = appContext,
                triggerAtMillis = storedTarget,
                requestCode = REQUEST_CODE_STEALTH_ALARM,
                isTestAlarm = false
            )
            vault.syncSettingsSnapshot(settings)
        } else {
            armAndScheduleNext(appContext, settings)
        }
    }

    /**
     * Called after an alarm fires or is dismissed so an armed schedule immediately rolls the next
     * surprise night.
     */
    suspend fun scheduleNextAfterTrigger(context: Context, wasTestAlarm: Boolean) {
        val appContext = context.applicationContext
        val dataStore = SleepSettingsDataStore(appContext)
        val vault = HiddenTargetVault(appContext)

        val settings = runCatching { dataStore.getCurrentSettings() }
            .getOrElse { vault.readFallbackSettings() }

        if (!settings.isArmed) {
            return
        }

        if (wasTestAlarm) {
            // Preserve an already-scheduled future night if one exists; otherwise pick one now.
            reconcileOnBootOrUpdate(appContext)
        } else {
            armAndScheduleNext(appContext, settings)
        }
    }

    private fun scheduleExactStealthWakeup(
        context: Context,
        triggerAtMillis: Long,
        requestCode: Int,
        isTestAlarm: Boolean
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            requestCode = requestCode,
            isTestAlarm = isTestAlarm
        )

        runCatching {
            alarmManager.setExactAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                triggerAtMillis,
                pendingIntent
            )
        }
    }

    private fun cancelAlarm(
        context: Context,
        requestCode: Int,
        isTestAlarm: Boolean
    ) {
        val alarmManager = context.getSystemService(AlarmManager::class.java) ?: return
        val pendingIntent = buildAlarmPendingIntent(
            context = context,
            requestCode = requestCode,
            isTestAlarm = isTestAlarm
        )
        alarmManager.cancel(pendingIntent)
        pendingIntent.cancel()
    }

    private fun buildAlarmPendingIntent(
        context: Context,
        requestCode: Int,
        isTestAlarm: Boolean
    ): PendingIntent {
        val intent = Intent(context, AlarmReceiver::class.java).apply {
            action = if (isTestAlarm) ACTION_TRIGGER_TEST_ALARM else ACTION_TRIGGER_STEALTH_ALARM
            putExtra(EXTRA_IS_TEST_ALARM, isTestAlarm)
        }
        return PendingIntent.getBroadcast(
            context,
            requestCode,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
    }

    const val ACTION_TRIGGER_STEALTH_ALARM = "com.saad.sweetrelief.ACTION_TRIGGER_STEALTH_ALARM"
    const val ACTION_TRIGGER_TEST_ALARM = "com.saad.sweetrelief.ACTION_TRIGGER_TEST_ALARM"
    const val EXTRA_IS_TEST_ALARM = "extra_is_test_alarm"
}
