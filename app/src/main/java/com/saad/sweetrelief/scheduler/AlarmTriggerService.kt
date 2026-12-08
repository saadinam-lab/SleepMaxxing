package com.saad.sweetrelief.scheduler

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import android.os.VibrationAttributes
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import androidx.core.app.NotificationCompat
import com.saad.sweetrelief.R
import com.saad.sweetrelief.ReliefAlarmActivity
import com.saad.sweetrelief.SleepMaxxingApp
import com.saad.sweetrelief.data.HiddenTargetVault
import com.saad.sweetrelief.data.SleepSettings
import com.saad.sweetrelief.data.SleepSettingsDataStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

data class ActiveAlarmState(
    val isRinging: Boolean = false,
    val startedAtElapsedMillis: Long = 0L,
    val autoStopDurationMillis: Long = AlarmTriggerService.AUTO_STOP_TIMEOUT_MS,
    val realWakeUpMinutes: Int = SleepSettings.DEFAULT_REAL_WAKEUP_MINUTES,
    val isTestAlarm: Boolean = false
)

/**
 * Foreground Service that fires the full-screen lockscreen relief experience, plays the user's
 * system alarm sound on USAGE_ALARM, vibrates, and auto-stops after 45 seconds.
 */
class AlarmTriggerService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var mediaPlayer: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var autoStopJob: Job? = null
    private var isStopping = false
    private var currentIsTestAlarm = false

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS_ALARM -> {
                stopAlarmAndScheduleNext()
                return START_NOT_STICKY
            }
            ACTION_START_ALARM, null -> {
                val isTestAlarm = intent?.getBooleanExtra(
                    StealthScheduler.EXTRA_IS_TEST_ALARM,
                    false
                ) ?: false
                startAlarmExperience(isTestAlarm)
                return START_NOT_STICKY
            }
            else -> return START_NOT_STICKY
        }
    }

    private fun startAlarmExperience(isTestAlarm: Boolean) {
        if (_activeAlarmState.value.isRinging) {
            return
        }
        isStopping = false
        currentIsTestAlarm = isTestAlarm

        acquireServiceWakeLock()

        val vault = HiddenTargetVault(this)
        val fallbackSettings = vault.readFallbackSettings()
        val notification = buildAlarmNotification(
            realWakeUpMinutes = fallbackSettings.realWakeUpMinutes,
            isTestAlarm = isTestAlarm
        )

        startForeground(
            NOTIFICATION_ID,
            notification,
            ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK
        )

        // Update state immediately and asynchronously refine realWakeUpMinutes from DataStore.
        val startedAt = System.currentTimeMillis()
        _activeAlarmState.value = ActiveAlarmState(
            isRinging = true,
            startedAtElapsedMillis = startedAt,
            autoStopDurationMillis = AUTO_STOP_TIMEOUT_MS,
            realWakeUpMinutes = fallbackSettings.realWakeUpMinutes,
            isTestAlarm = isTestAlarm
        )

        serviceScope.launch(Dispatchers.IO) {
            val latestSettings = runCatching {
                SleepSettingsDataStore(applicationContext).getCurrentSettings()
            }.getOrDefault(fallbackSettings)

            _activeAlarmState.value = _activeAlarmState.value.copy(
                realWakeUpMinutes = latestSettings.realWakeUpMinutes
            )
        }

        launchReliefActivity(fallbackSettings.realWakeUpMinutes, isTestAlarm)
        startAlarmAudio()
        startAlarmVibration()
        scheduleAutoStopCountdown()
    }

    private fun buildAlarmNotification(
        realWakeUpMinutes: Int,
        isTestAlarm: Boolean
    ): Notification {
        val fullScreenIntent = Intent(this, ReliefAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_CLEAR_TOP or
                Intent.FLAG_ACTIVITY_SINGLE_TOP
            putExtra(EXTRA_REAL_WAKEUP_MINUTES, realWakeUpMinutes)
            putExtra(StealthScheduler.EXTRA_IS_TEST_ALARM, isTestAlarm)
        }
        val fullScreenPendingIntent = PendingIntent.getActivity(
            this,
            REQUEST_CODE_FULL_SCREEN,
            fullScreenIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val dismissIntent = Intent(this, AlarmTriggerService::class.java).apply {
            action = ACTION_DISMISS_ALARM
        }
        val dismissPendingIntent = PendingIntent.getService(
            this,
            REQUEST_CODE_DISMISS,
            dismissIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        return NotificationCompat.Builder(this, SleepMaxxingApp.ALARM_CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification_moon)
            .setContentTitle("SleepMaxxing Alarm")
            .setContentText("Check your clock — sweet relief awaits")
            .setCategory(NotificationCompat.CATEGORY_ALARM)
            .setPriority(NotificationCompat.PRIORITY_MAX)
            .setVisibility(NotificationCompat.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setAutoCancel(false)
            .setFullScreenIntent(fullScreenPendingIntent, true)
            .setContentIntent(fullScreenPendingIntent)
            .addAction(
                R.drawable.ic_notification_moon,
                "Back to Sleep",
                dismissPendingIntent
            )
            .build()
    }

    private fun launchReliefActivity(realWakeUpMinutes: Int, isTestAlarm: Boolean) {
        val activityIntent = Intent(this, ReliefAlarmActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or
                Intent.FLAG_ACTIVITY_NO_USER_ACTION or
                Intent.FLAG_ACTIVITY_SINGLE_TOP or
                Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_REAL_WAKEUP_MINUTES, realWakeUpMinutes)
            putExtra(StealthScheduler.EXTRA_IS_TEST_ALARM, isTestAlarm)
        }
        runCatching { startActivity(activityIntent) }
    }

    private fun startAlarmAudio() {
        stopAlarmAudio()

        val alarmUri = resolveDefaultAlarmUri() ?: return
        val alarmAttributes = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_ALARM)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()

        runCatching {
            mediaPlayer = MediaPlayer().apply {
                setDataSource(applicationContext, alarmUri)
                setAudioAttributes(alarmAttributes)
                isLooping = true
                prepare()
                start()
            }
        }
    }

    private fun resolveDefaultAlarmUri(): Uri? {
        return RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)
            ?: RingtoneManager.getDefaultUri(RingtoneManager.TYPE_NOTIFICATION)
    }

    private fun startAlarmVibration() {
        stopAlarmVibration()

        vibrator = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            getSystemService(VibratorManager::class.java)?.defaultVibrator
        } else {
            @Suppress("DEPRECATION")
            getSystemService(Context.VIBRATOR_SERVICE) as? Vibrator
        }

        val activeVibrator = vibrator ?: return
        if (!activeVibrator.hasVibrator()) return

        val pattern = longArrayOf(0L, 500L, 350L, 500L, 850L)
        val effect = VibrationEffect.createWaveform(pattern, 0)

        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val vibrationAttrs = VibrationAttributes.Builder()
                .setUsage(VibrationAttributes.USAGE_ALARM)
                .build()
            activeVibrator.vibrate(effect, vibrationAttrs)
        } else {
            @Suppress("DEPRECATION")
            val audioAttrs = AudioAttributes.Builder()
                .setUsage(AudioAttributes.USAGE_ALARM)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                .build()
            @Suppress("DEPRECATION")
            activeVibrator.vibrate(effect, audioAttrs)
        }
    }

    private fun scheduleAutoStopCountdown() {
        autoStopJob?.cancel()
        autoStopJob = serviceScope.launch {
            delay(AUTO_STOP_TIMEOUT_MS)
            stopAlarmAndScheduleNext()
        }
    }

    private fun stopAlarmAndScheduleNext() {
        if (isStopping) return
        isStopping = true

        autoStopJob?.cancel()
        stopAlarmAudio()
        stopAlarmVibration()
        _activeAlarmState.value = ActiveAlarmState(isRinging = false)

        val wasTest = currentIsTestAlarm
        serviceScope.launch(Dispatchers.IO) {
            runCatching {
                StealthScheduler.scheduleNextAfterTrigger(
                    context = applicationContext,
                    wasTestAlarm = wasTest
                )
            }
            launch(Dispatchers.Main.immediate) {
                releaseServiceWakeLock()
                stopForeground(STOP_FOREGROUND_REMOVE)
                val notificationManager = getSystemService(NotificationManager::class.java)
                notificationManager?.cancel(NOTIFICATION_ID)
                stopSelf()
            }
        }
    }

    private fun stopAlarmAudio() {
        runCatching {
            mediaPlayer?.let { player ->
                if (player.isPlaying) {
                    player.stop()
                }
                player.release()
            }
        }
        mediaPlayer = null
    }

    private fun stopAlarmVibration() {
        runCatching { vibrator?.cancel() }
        vibrator = null
    }

    private fun acquireServiceWakeLock() {
        val powerManager = getSystemService(PowerManager::class.java) ?: return
        if (wakeLock == null) {
            wakeLock = powerManager.newWakeLock(
                PowerManager.PARTIAL_WAKE_LOCK,
                WAKELOCK_TAG
            ).apply {
                setReferenceCounted(false)
            }
        }
        wakeLock?.let { lock ->
            if (!lock.isHeld) {
                lock.acquire(AUTO_STOP_TIMEOUT_MS + 15_000L)
            }
        }
    }

    private fun releaseServiceWakeLock() {
        runCatching {
            wakeLock?.let { lock ->
                if (lock.isHeld) {
                    lock.release()
                }
            }
        }
        wakeLock = null
    }

    override fun onDestroy() {
        autoStopJob?.cancel()
        stopAlarmAudio()
        stopAlarmVibration()
        releaseServiceWakeLock()
        _activeAlarmState.value = ActiveAlarmState(isRinging = false)
        serviceScope.cancel()
        super.onDestroy()
    }

    companion object {
        const val ACTION_START_ALARM = "com.saad.sweetrelief.ACTION_START_ALARM"
        const val ACTION_DISMISS_ALARM = "com.saad.sweetrelief.ACTION_DISMISS_ALARM"
        const val EXTRA_REAL_WAKEUP_MINUTES = "extra_real_wakeup_minutes"
        const val AUTO_STOP_TIMEOUT_MS = 45_000L

        private const val NOTIFICATION_ID = 4041
        private const val REQUEST_CODE_FULL_SCREEN = 2001
        private const val REQUEST_CODE_DISMISS = 2002
        private const val WAKELOCK_TAG = "SleepMaxxing::AlarmTriggerServiceWakeLock"

        private val _activeAlarmState = MutableStateFlow(ActiveAlarmState())
        val activeAlarmState: StateFlow<ActiveAlarmState> = _activeAlarmState.asStateFlow()

        fun dismissRunningAlarm(context: Context) {
            val intent = Intent(context, AlarmTriggerService::class.java).apply {
                action = ACTION_DISMISS_ALARM
            }
            context.startService(intent)
        }
    }
}
