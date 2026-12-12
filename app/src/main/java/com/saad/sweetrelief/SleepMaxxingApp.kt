package com.saad.sweetrelief

import android.app.Application
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager

class SleepMaxxingApp : Application() {

    override fun onCreate() {
        super.onCreate()
        createAlarmNotificationChannels()
    }

    private fun createAlarmNotificationChannels() {
        val notificationManager = getSystemService(NotificationManager::class.java) ?: return

        if (notificationManager.getNotificationChannel(ALARM_CHANNEL_ID) == null) {
            val triggerChannel = NotificationChannel(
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
            notificationManager.createNotificationChannel(triggerChannel)
        }

        if (notificationManager.getNotificationChannel(ALARM_ONGOING_CHANNEL_ID) == null) {
            val ongoingChannel = NotificationChannel(
                ALARM_ONGOING_CHANNEL_ID,
                "Active Alarm",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Silent notification while the alarm screen is open"
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
                enableVibration(false)
                setSound(null, null)
            }
            notificationManager.createNotificationChannel(ongoingChannel)
        }
    }

    companion object {
        const val ALARM_CHANNEL_ID = "sleepmaxxing_alarm_channel"
        const val ALARM_ONGOING_CHANNEL_ID = "sleepmaxxing_alarm_ongoing"
    }
}
