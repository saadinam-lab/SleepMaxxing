package com.saad.sweetrelief

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saad.sweetrelief.data.SleepSettings
import com.saad.sweetrelief.scheduler.AlarmTriggerService
import com.saad.sweetrelief.scheduler.StealthScheduler
import com.saad.sweetrelief.ui.theme.AlarmOledBg
import com.saad.sweetrelief.ui.theme.CharcoalTrack
import com.saad.sweetrelief.ui.theme.InkMuted
import com.saad.sweetrelief.ui.theme.InkPrimary
import com.saad.sweetrelief.ui.theme.InkSecondary
import com.saad.sweetrelief.ui.theme.JddGold
import com.saad.sweetrelief.ui.theme.ObsidianBg
import com.saad.sweetrelief.ui.theme.SleepMaxxingTheme
import com.saad.sweetrelief.util.SleepTimeCalculator
import kotlinx.coroutines.delay
import java.time.LocalTime

/**
 * Full-screen lockscreen relief activity displayed when a surprise alarm fires.
 * Calm, zero-glare 3:00 AM OLED layout inspired by JDD JP+UI Kit's charcoal + warm gold system.
 */
class ReliefAlarmActivity : ComponentActivity() {

    private var fallbackWakeUpMinutes by mutableIntStateOf(SleepSettings.DEFAULT_REAL_WAKEUP_MINUTES)
    private var isTestAlarmExtra by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        // Render immediately over the lock screen and wake the display.
        setShowWhenLocked(true)
        setTurnScreenOn(true)
        window.addFlags(
            WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON or
                WindowManager.LayoutParams.FLAG_ALLOW_LOCK_WHILE_SCREEN_ON
        )

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        readIntentExtras(intent)

        // Prevent accidental back-button dismissal leaving the alarm service running unseen.
        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // Intentional no-op: user taps the big button or waits for 45s auto-stop.
                }
            }
        )

        setContent {
            SleepMaxxingTheme {
                val serviceState by AlarmTriggerService.activeAlarmState.collectAsStateWithLifecycle()
                var hasObservedRinging by remember { mutableStateOf(false) }

                LaunchedEffect(serviceState.isRinging) {
                    if (serviceState.isRinging) {
                        hasObservedRinging = true
                    } else if (hasObservedRinging) {
                        finishAndRemoveTask()
                    }
                }

                val effectiveWakeMinutes = if (serviceState.isRinging) {
                    serviceState.realWakeUpMinutes
                } else {
                    fallbackWakeUpMinutes
                }
                val isTestMode = if (serviceState.isRinging) {
                    serviceState.isTestAlarm
                } else {
                    isTestAlarmExtra
                }

                ReliefWakeupScreen(
                    realWakeUpMinutes = effectiveWakeMinutes,
                    startedAtMillis = serviceState.startedAtElapsedMillis,
                    autoStopDurationMillis = serviceState.autoStopDurationMillis,
                    isTestAlarm = isTestMode,
                    onDismissToSleep = {
                        AlarmTriggerService.dismissRunningAlarm(this@ReliefAlarmActivity)
                        finishAndRemoveTask()
                    }
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        readIntentExtras(intent)
    }

    private fun readIntentExtras(intent: Intent?) {
        if (intent == null) return
        fallbackWakeUpMinutes = intent.getIntExtra(
            AlarmTriggerService.EXTRA_REAL_WAKEUP_MINUTES,
            SleepSettings.DEFAULT_REAL_WAKEUP_MINUTES
        )
        isTestAlarmExtra = intent.getBooleanExtra(StealthScheduler.EXTRA_IS_TEST_ALARM, false)
    }
}

@Composable
private fun ReliefWakeupScreen(
    realWakeUpMinutes: Int,
    startedAtMillis: Long,
    autoStopDurationMillis: Long,
    isTestAlarm: Boolean,
    onDismissToSleep: () -> Unit
) {
    var currentClockText by remember { mutableStateOf(SleepTimeCalculator.formatCurrentClock()) }
    var remainingSleep by remember(realWakeUpMinutes) {
        mutableStateOf(
            SleepTimeCalculator.calculateRemainingSleep(
                now = LocalTime.now(),
                realWakeUpMinutes = realWakeUpMinutes
            )
        )
    }
    var remainingAutoStopMs by remember(startedAtMillis, autoStopDurationMillis) {
        mutableLongStateOf(autoStopDurationMillis)
    }

    LaunchedEffect(realWakeUpMinutes, startedAtMillis) {
        while (true) {
            currentClockText = SleepTimeCalculator.formatCurrentClock()
            remainingSleep = SleepTimeCalculator.calculateRemainingSleep(
                now = LocalTime.now(),
                realWakeUpMinutes = realWakeUpMinutes
            )
            if (startedAtMillis > 0L) {
                val elapsed = System.currentTimeMillis() - startedAtMillis
                remainingAutoStopMs = (autoStopDurationMillis - elapsed).coerceAtLeast(0L)
            }
            delay(500L)
        }
    }

    val realWakeFormatted = remember(realWakeUpMinutes) {
        SleepTimeCalculator.formatMinutesOfDay(realWakeUpMinutes)
    }

    val progressFraction = if (autoStopDurationMillis > 0L) {
        (remainingAutoStopMs.toFloat() / autoStopDurationMillis.toFloat()).coerceIn(0f, 1f)
    } else {
        0f
    }
    val remainingAutoStopSeconds = ((remainingAutoStopMs + 999L) / 1000L).toInt()

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(AlarmOledBg)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp, vertical = 32.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Subtle Top Eyebrow
            Text(
                text = if (isTestAlarm) "SLEEPMAXXING · 60S TEST" else "SLEEPMAXXING",
                style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.0.sp),
                color = InkMuted
            )

            // Centerpiece Clock + Editorial Warm-Gold Relief Banner
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = currentClockText,
                    style = MaterialTheme.typography.displayLarge.copy(
                        fontSize = 76.sp,
                        lineHeight = 80.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = (-2.5).sp
                    ),
                    color = InkPrimary,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(26.dp))

                // Centered JDD warm-gold hairline rule
                Box(
                    modifier = Modifier
                        .width(48.dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(JddGold)
                )

                Spacer(modifier = Modifier.height(26.dp))

                Text(
                    text = "FALSE ALARM — GO BACK TO SLEEP",
                    style = MaterialTheme.typography.labelSmall.copy(
                        letterSpacing = 1.8.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = JddGold,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(12.dp))

                Text(
                    text = remainingSleep.bannerText,
                    style = MaterialTheme.typography.headlineMedium.copy(
                        fontSize = 26.sp,
                        lineHeight = 34.sp,
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = Color.White,
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = "Real alarm at $realWakeFormatted",
                    style = MaterialTheme.typography.bodyMedium,
                    color = InkSecondary,
                    textAlign = TextAlign.Center
                )
            }

            // Bottom Auto-Silence Indicator + Single-Tap Warm-Gold Dismissal Pill
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(
                    text = "Auto-silencing in ${remainingAutoStopSeconds}s",
                    style = MaterialTheme.typography.labelMedium,
                    color = InkMuted
                )

                Spacer(modifier = Modifier.height(8.dp))

                LinearProgressIndicator(
                    progress = { progressFraction },
                    modifier = Modifier
                        .fillMaxWidth(0.5f)
                        .height(2.dp)
                        .clip(CircleShape),
                    color = JddGold,
                    trackColor = CharcoalTrack
                )

                Spacer(modifier = Modifier.height(22.dp))

                Button(
                    onClick = onDismissToSleep,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(64.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = JddGold,
                        contentColor = ObsidianBg
                    )
                ) {
                    Text(
                        text = "Thank God — Back to Sleep",
                        style = MaterialTheme.typography.titleMedium.copy(
                            fontSize = 17.sp,
                            fontWeight = FontWeight.Bold
                        )
                    )
                }
            }
        }
    }
}
