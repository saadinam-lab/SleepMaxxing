package com.saad.sweetrelief

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager

class SleepMaxxingApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createAlarmNotificationChannel()
    }

    private fun createAlarmNotificationChannel() {
        val notificationManager = getSystemService(NotificationManager::class.java) ?: return
        val existing = notificationManager.getNotificationChannel(ALARM_CHANNEL_ID)
        if (existing != null) return

        val channel = NotificationChannel(
            ALARM_CHANNEL_ID,
            getString(R.string.alarm_channel_name),
            NotificationManager.IMPORTANCE_HIGH
        ).apply {
            description = getString(R.string.alarm_channel_description)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            setBypassDnd(true)
            enableVibration(true)
            // Audio is handled directly by AlarmTriggerService on AudioAttributes.USAGE_ALARM.
            setSound(null, null)
        }
        notificationManager.createNotificationChannel(channel)
    }

    companion object {
        const val ALARM_CHANNEL_ID = "sleepmaxxing_alarm_channel"
    }
}
