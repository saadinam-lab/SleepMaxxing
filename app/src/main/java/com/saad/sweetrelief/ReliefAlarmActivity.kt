package com.saad.sweetrelief

import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Alarm
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saad.sweetrelief.data.SleepSettings
import com.saad.sweetrelief.scheduler.AlarmTriggerService
import com.saad.sweetrelief.ui.theme.SleepMaxxingTheme
import com.saad.sweetrelief.util.SleepTimeCalculator
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.LocalTime
import kotlin.math.roundToInt

/**
 * Full-screen lockscreen alarm modeled on Apple iOS 26.1+ (Liquid Glass "slide to stop")
 * and Samsung One UI 9's minimal alarm layout: pure OLED black, alarm label above giant
 * clean time digits, a single quiet remaining-sleep line below the clock, and a frosted
 * glass slide-to-stop bar at the bottom.
 */
class ReliefAlarmActivity : ComponentActivity() {

    private var fallbackWakeUpMinutes by mutableIntStateOf(SleepSettings.DEFAULT_REAL_WAKEUP_MINUTES)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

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

        onBackPressedDispatcher.addCallback(
            this,
            object : OnBackPressedCallback(true) {
                override fun handleOnBackPressed() {
                    // Prevent accidental back dismissal while alarm is ringing.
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

                NativeAlarmLockScreen(
                    realWakeUpMinutes = effectiveWakeMinutes,
                    onDismissToSleep = {
                        AlarmTriggerService.dismissRunningAlarm(this@ReliefAlarmActivity)
                        finishAndRemoveTask()
                    }
                )
            }
        }
    }

    override fun onResume() {
        super.onResume()
        AlarmTriggerService.notifyActivityVisible(this)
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
    }
}

@Composable
private fun NativeAlarmLockScreen(
    realWakeUpMinutes: Int,
    onDismissToSleep: () -> Unit
) {
    var clockDigits by remember { mutableStateOf(SleepTimeCalculator.formatAlarmClockDigits()) }
    var remainingSleep by remember(realWakeUpMinutes) {
        mutableStateOf(
            SleepTimeCalculator.calculateRemainingSleep(
                now = LocalTime.now(),
                realWakeUpMinutes = realWakeUpMinutes
            )
        )
    }

    LaunchedEffect(realWakeUpMinutes) {
        while (true) {
            clockDigits = SleepTimeCalculator.formatAlarmClockDigits()
            remainingSleep = SleepTimeCalculator.calculateRemainingSleep(
                now = LocalTime.now(),
                realWakeUpMinutes = realWakeUpMinutes
            )
            delay(500L)
        }
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black)
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 24.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Upper-third alarm block (Apple iOS 26.1+ & Samsung One UI 9 geometry)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 84.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Alarm,
                        contentDescription = null,
                        tint = Color(0xFF98989D),
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = "Alarm",
                        style = TextStyle(
                            fontFamily = FontFamily.SansSerif,
                            fontWeight = FontWeight.Medium,
                            fontSize = 18.sp,
                            color = Color(0xFF98989D)
                        )
                    )
                }

                Spacer(modifier = Modifier.height(4.dp))

                Text(
                    text = clockDigits,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Bold,
                        fontSize = 96.sp,
                        lineHeight = 100.sp,
                        letterSpacing = (-3).sp,
                        fontFeatureSettings = "tnum",
                        color = Color.White
                    ),
                    textAlign = TextAlign.Center
                )

                Spacer(modifier = Modifier.height(10.dp))

                Text(
                    text = remainingSleep.compactRemainingText,
                    style = TextStyle(
                        fontFamily = FontFamily.SansSerif,
                        fontWeight = FontWeight.Medium,
                        fontSize = 20.sp,
                        color = Color(0xFFA8A8AE)
                    ),
                    textAlign = TextAlign.Center
                )
            }

            // Bottom Liquid Glass "slide to stop" capsule (iOS 26.1 / 27)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 40.dp)
            ) {
                LiquidGlassSlideToStop(
                    onConfirmed = onDismissToSleep
                )
            }
        }
    }
}

@Composable
private fun LiquidGlassSlideToStop(
    onConfirmed: () -> Unit
) {
    val density = LocalDensity.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val trackHeight = 76.dp
    val thumbPadding = 6.dp
    val thumbSize = trackHeight - (thumbPadding * 2)

    val offsetPx = remember { Animatable(0f) }
    var triggered by remember { mutableStateOf(false) }

    val trackFill = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color(0xFF28282C),
                Color(0xFF19191C)
            )
        )
    }
    val trackBorder = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.24f),
                Color.White.copy(alpha = 0.06f)
            )
        )
    }
    val thumbFill = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.28f),
                Color.White.copy(alpha = 0.14f)
            )
        )
    }
    val thumbBorder = remember {
        Brush.verticalGradient(
            colors = listOf(
                Color.White.copy(alpha = 0.42f),
                Color.White.copy(alpha = 0.10f)
            )
        )
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(trackHeight)
            .clip(CircleShape)
            .background(trackFill)
            .border(width = 1.dp, brush = trackBorder, shape = CircleShape)
            .padding(thumbPadding),
        contentAlignment = Alignment.CenterStart
    ) {
        val maxDragPx = with(density) { (maxWidth - thumbSize).toPx().coerceAtLeast(1f) }
        val progress = (offsetPx.value / maxDragPx).coerceIn(0f, 1f)
        val labelAlpha = (1f - progress * 1.6f).coerceIn(0f, 1f)

        Text(
            text = "slide to stop",
            style = TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 19.sp,
                letterSpacing = 0.2.sp,
                color = Color.White.copy(alpha = 0.65f * labelAlpha)
            ),
            modifier = Modifier.align(Alignment.Center)
        )

        Box(
            modifier = Modifier
                .offset { IntOffset(offsetPx.value.roundToInt(), 0) }
                .size(thumbSize)
                .clip(CircleShape)
                .background(thumbFill)
                .border(width = 1.dp, brush = thumbBorder, shape = CircleShape)
                .pointerInput(maxDragPx) {
                    detectHorizontalDragGestures(
                        onHorizontalDrag = { change, dragAmount ->
                            if (triggered) return@detectHorizontalDragGestures
                            change.consume()
                            val next = (offsetPx.value + dragAmount).coerceIn(0f, maxDragPx)
                            scope.launch {
                                offsetPx.snapTo(next)
                            }
                            if (next >= maxDragPx * 0.72f) {
                                triggered = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onConfirmed()
                            }
                        },
                        onDragEnd = {
                            if (triggered) return@detectHorizontalDragGestures
                            if (offsetPx.value >= maxDragPx * 0.62f) {
                                triggered = true
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onConfirmed()
                            } else {
                                scope.launch {
                                    offsetPx.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                        },
                        onDragCancel = {
                            if (!triggered) {
                                scope.launch {
                                    offsetPx.animateTo(
                                        targetValue = 0f,
                                        animationSpec = spring(
                                            dampingRatio = Spring.DampingRatioNoBouncy,
                                            stiffness = Spring.StiffnessMediumLow
                                        )
                                    )
                                }
                            }
                        }
                    )
                },
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier
                    .size(20.dp)
                    .clip(RoundedCornerShape(5.dp))
                    .background(Color.White)
            )
        }
    }
}
