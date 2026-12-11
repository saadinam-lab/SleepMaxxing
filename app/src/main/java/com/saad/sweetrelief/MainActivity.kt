package com.saad.sweetrelief

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TimePicker
import androidx.compose.material3.TimePickerDefaults
import androidx.compose.material3.rememberTimePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.saad.sweetrelief.data.FrequencyPreset
import com.saad.sweetrelief.data.SleepSettings
import com.saad.sweetrelief.ui.MainViewModel
import com.saad.sweetrelief.ui.PermissionStatus
import com.saad.sweetrelief.ui.theme.AlarmOledBg
import com.saad.sweetrelief.ui.theme.CharcoalElevated
import com.saad.sweetrelief.ui.theme.CharcoalSurface
import com.saad.sweetrelief.ui.theme.CharcoalTrack
import com.saad.sweetrelief.ui.theme.HairlineDivider
import com.saad.sweetrelief.ui.theme.InkMuted
import com.saad.sweetrelief.ui.theme.InkPrimary
import com.saad.sweetrelief.ui.theme.InkSecondary
import com.saad.sweetrelief.ui.theme.JddGold
import com.saad.sweetrelief.ui.theme.JddGoldBright
import com.saad.sweetrelief.ui.theme.JddGoldTint
import com.saad.sweetrelief.ui.theme.ObsidianBg
import com.saad.sweetrelief.ui.theme.SleepMaxxingTheme
import com.saad.sweetrelief.util.SleepTimeCalculator

class MainActivity : ComponentActivity() {

    private val viewModel: MainViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        setContent {
            SleepMaxxingTheme {
                val settings by viewModel.settings.collectAsStateWithLifecycle()
                val permissionStatus by viewModel.permissionStatus.collectAsStateWithLifecycle()
                val testCountdownSeconds by viewModel.testCountdownSeconds.collectAsStateWithLifecycle()

                val lifecycleOwner = LocalLifecycleOwner.current
                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        if (event == Lifecycle.Event.ON_RESUME) {
                            viewModel.refreshPermissions()
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose {
                        lifecycleOwner.lifecycle.removeObserver(observer)
                    }
                }

                SleepMaxxingDashboard(
                    settings = settings,
                    permissionStatus = permissionStatus,
                    testCountdownSeconds = testCountdownSeconds,
                    onRefreshPermissions = { viewModel.refreshPermissions() },
                    onToggleArmed = { viewModel.setArmed(it) },
                    onRerollNight = { viewModel.rerollHiddenNight() },
                    onUpdateNightlyWindow = { start, end ->
                        viewModel.updateNightlyWindow(start, end)
                    },
                    onUpdateRealWakeUp = { viewModel.updateRealWakeUpMinutes(it) },
                    onSelectFrequency = { viewModel.updateFrequencyPreset(it) },
                    onToggleDay = { viewModel.toggleDayOfWeek(it) },
                    onStartTestRun = { viewModel.scheduleTestRun() },
                    onCancelTest = { viewModel.cancelTestAlarm() }
                )
            }
        }
    }
}

private enum class TimePickerTarget {
    WINDOW_START,
    WINDOW_END,
    REAL_WAKEUP
}

@Composable
private fun SleepMaxxingDashboard(
    settings: SleepSettings,
    permissionStatus: PermissionStatus,
    testCountdownSeconds: Int?,
    onRefreshPermissions: () -> Unit,
    onToggleArmed: (Boolean) -> Unit,
    onRerollNight: () -> Unit,
    onUpdateNightlyWindow: (Int, Int) -> Unit,
    onUpdateRealWakeUp: (Int) -> Unit,
    onSelectFrequency: (FrequencyPreset) -> Unit,
    onToggleDay: (Int) -> Unit,
    onStartTestRun: () -> Unit,
    onCancelTest: () -> Unit
) {
    var activePickerTarget by remember { mutableStateOf<TimePickerTarget?>(null) }

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) {
        onRefreshPermissions()
    }

    // Request Android 13+ notification permission silently via native dialog if not yet granted.
    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            !permissionStatus.notificationsGranted
        ) {
            notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    Scaffold(
        containerColor = ObsidianBg
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(ObsidianBg)
                .padding(innerPadding)
                .statusBarsPadding()
                .navigationBarsPadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            // Minimal Header
            Text(
                text = "SleepMaxxing",
                style = MaterialTheme.typography.titleLarge.copy(
                    fontSize = 22.sp,
                    fontWeight = FontWeight.SemiBold
                ),
                color = InkPrimary,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 2.dp)
            )

            // 1. Active Hero Panel
            StealthHeroPanel(
                settings = settings,
                onToggleArmed = onToggleArmed,
                onRerollNight = onRerollNight
            )

            // 2. Schedule Group
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                JddSectionLabel("SCHEDULE")
                JddGroupedSurface {
                    JddSettingRow(
                        title = "Start",
                        value = SleepTimeCalculator.formatMinutesOfDay(settings.windowStartMinutes),
                        onClick = { activePickerTarget = TimePickerTarget.WINDOW_START }
                    )
                    JddInsetDivider()
                    JddSettingRow(
                        title = "End",
                        value = SleepTimeCalculator.formatMinutesOfDay(settings.windowEndMinutes),
                        onClick = { activePickerTarget = TimePickerTarget.WINDOW_END }
                    )
                    JddInsetDivider()
                    JddSettingRow(
                        title = "Actual Morning Wake-Up",
                        value = SleepTimeCalculator.formatMinutesOfDay(settings.realWakeUpMinutes),
                        valueColor = JddGoldBright,
                        onClick = { activePickerTarget = TimePickerTarget.REAL_WAKEUP }
                    )
                }
            }

            // 3. Frequency & Days Group
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                JddSectionLabel("FREQUENCY & DAYS")
                JddGroupedSurface {
                    FrequencyPreset.entries.forEachIndexed { index, preset ->
                        val selected = preset == settings.frequencyPreset
                        JddSelectablePresetRow(
                            title = preset.label,
                            selected = selected,
                            onClick = { onSelectFrequency(preset) }
                        )
                        if (index < FrequencyPreset.entries.lastIndex) {
                            JddInsetDivider()
                        }
                    }
                    JddInsetDivider()
                    ActiveDaysRow(
                        activeDays = settings.activeDaysOfWeek,
                        onToggleDay = onToggleDay
                    )
                }
            }

            // 4. Verification Group
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                JddSectionLabel("VERIFICATION")
                JddGroupedSurface {
                    TestRunRow(onClick = onStartTestRun)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (testCountdownSeconds != null) {
        FullScreenTestRunDialog(
            countdownSeconds = testCountdownSeconds,
            onCancel = onCancelTest
        )
    }

    val currentTarget = activePickerTarget
    if (currentTarget != null) {
        val initialMinutes = when (currentTarget) {
            TimePickerTarget.WINDOW_START -> settings.windowStartMinutes
            TimePickerTarget.WINDOW_END -> settings.windowEndMinutes
            TimePickerTarget.REAL_WAKEUP -> settings.realWakeUpMinutes
        }
        val title = when (currentTarget) {
            TimePickerTarget.WINDOW_START -> "Start"
            TimePickerTarget.WINDOW_END -> "End"
            TimePickerTarget.REAL_WAKEUP -> "Actual Morning Wake-Up"
        }
        TimePickerModalDialog(
            title = title,
            initialHour = initialMinutes / 60,
            initialMinute = initialMinutes % 60,
            onDismiss = { activePickerTarget = null },
            onConfirm = { hour, minute ->
                val newMinutes = hour * 60 + minute
                when (currentTarget) {
                    TimePickerTarget.WINDOW_START -> {
                        onUpdateNightlyWindow(newMinutes, settings.windowEndMinutes)
                    }
                    TimePickerTarget.WINDOW_END -> {
                        onUpdateNightlyWindow(settings.windowStartMinutes, newMinutes)
                    }
                    TimePickerTarget.REAL_WAKEUP -> {
                        onUpdateRealWakeUp(newMinutes)
                    }
                }
                activePickerTarget = null
            }
        )
    }
}

@Composable
private fun JddSectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelSmall,
        color = InkSecondary,
        modifier = Modifier.padding(horizontal = 4.dp)
    )
}

@Composable
private fun JddGroupedSurface(
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = CharcoalSurface
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            content = content
        )
    }
}

@Composable
private fun JddInsetDivider() {
    HorizontalDivider(
        modifier = Modifier.padding(start = 16.dp),
        thickness = 1.dp,
        color = HairlineDivider
    )
}

@Composable
private fun StealthHeroPanel(
    settings: SleepSettings,
    onToggleArmed: (Boolean) -> Unit,
    onRerollNight: () -> Unit
) {
    val startStr = remember(settings.windowStartMinutes) {
        SleepTimeCalculator.formatMinutesOfDay(settings.windowStartMinutes)
    }
    val endStr = remember(settings.windowEndMinutes) {
        SleepTimeCalculator.formatMinutesOfDay(settings.windowEndMinutes)
    }
    val wakeStr = remember(settings.realWakeUpMinutes) {
        SleepTimeCalculator.formatMinutesOfDay(settings.realWakeUpMinutes)
    }

    // Calculate visual proportion for the Nightly Window relative to a 12-hour night span (9 PM - 9 AM)
    val (startFrac, widthFrac) = remember(
        settings.windowStartMinutes,
        settings.windowEndMinutes
    ) {
        val anchorStart = 21 * 60 // 9:00 PM
        val span = 12 * 60f // 12 hours to 9:00 AM
        fun toNightOffset(minOfDay: Int): Float {
            val shifted = if (minOfDay >= anchorStart) {
                minOfDay - anchorStart
            } else {
                (1440 - anchorStart) + minOfDay
            }
            return (shifted / span).coerceIn(0f, 1f)
        }
        val s = toNightOffset(settings.windowStartMinutes)
        val e = toNightOffset(settings.windowEndMinutes)
        val w = if (e > s) (e - s).coerceAtLeast(0.06f) else 0.25f
        s to w.coerceAtMost(1f - s)
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = CharcoalSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 18.dp, vertical = 18.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = if (settings.isArmed) "Active" else "Off",
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontWeight = FontWeight.SemiBold
                    ),
                    color = if (settings.isArmed) JddGoldBright else InkPrimary,
                    modifier = Modifier.weight(1f)
                )

                Switch(
                    checked = settings.isArmed,
                    onCheckedChange = onToggleArmed,
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = InkPrimary,
                        checkedTrackColor = JddGold,
                        uncheckedThumbColor = InkSecondary,
                        uncheckedTrackColor = CharcoalElevated,
                        uncheckedBorderColor = HairlineDivider
                    )
                )
            }

            // Minimal Window Visualization Bar
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(5.dp)
                        .clip(CircleShape)
                        .background(CharcoalTrack)
                ) {
                    Row(modifier = Modifier.fillMaxSize()) {
                        if (startFrac > 0f) {
                            Spacer(modifier = Modifier.weight(startFrac))
                        }
                        Box(
                            modifier = Modifier
                                .weight(widthFrac.coerceAtLeast(0.05f))
                                .fillMaxHeight()
                                .clip(CircleShape)
                                .background(if (settings.isArmed) JddGold else InkMuted)
                        )
                        val tail = (1f - startFrac - widthFrac).coerceAtLeast(0f)
                        if (tail > 0f) {
                            Spacer(modifier = Modifier.weight(tail))
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "$startStr – $endStr",
                        style = MaterialTheme.typography.labelMedium,
                        color = InkSecondary
                    )

                    if (settings.isArmed) {
                        Row(
                            modifier = Modifier
                                .clip(RoundedCornerShape(6.dp))
                                .clickable(onClick = onRerollNight)
                                .padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Re-Roll Hidden Night",
                                tint = JddGoldBright,
                                modifier = Modifier.size(14.dp)
                            )
                            Text(
                                text = "Re-Roll",
                                style = MaterialTheme.typography.labelMedium,
                                color = JddGoldBright
                            )
                        }
                    } else {
                        Text(
                            text = "Real wake $wakeStr",
                            style = MaterialTheme.typography.labelMedium,
                            color = InkSecondary
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun JddSettingRow(
    title: String,
    value: String,
    valueColor: Color = InkSecondary,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge,
            color = InkPrimary,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = value,
                style = MaterialTheme.typography.bodyLarge,
                color = valueColor
            )
            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = InkMuted,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun JddSelectablePresetRow(
    title: String,
    selected: Boolean,
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(if (selected) JddGoldTint else Color.Transparent)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(
                fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal
            ),
            color = if (selected) JddGoldBright else InkPrimary,
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        )

        if (selected) {
            Icon(
                imageVector = Icons.Rounded.Check,
                contentDescription = "Selected",
                tint = JddGoldBright,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun ActiveDaysRow(
    activeDays: Set<Int>,
    onToggleDay: (Int) -> Unit
) {
    val dayEntries = remember {
        listOf(
            1 to "M",
            2 to "T",
            3 to "W",
            4 to "T",
            5 to "F",
            6 to "S",
            7 to "S"
        )
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Active Nights",
                style = MaterialTheme.typography.bodyLarge,
                color = InkPrimary
            )
            Text(
                text = "Before work/uni",
                style = MaterialTheme.typography.bodyMedium,
                color = InkSecondary
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            dayEntries.forEach { (isoDay, shortLabel) ->
                val isSelected = isoDay in activeDays
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(CircleShape)
                        .background(if (isSelected) JddGold else CharcoalTrack)
                        .clickable { onToggleDay(isoDay) },
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = shortLabel,
                        style = MaterialTheme.typography.labelLarge.copy(
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                        ),
                        color = if (isSelected) ObsidianBg else InkSecondary,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun TestRunRow(
    onClick: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 15.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = "Test Run",
            style = MaterialTheme.typography.bodyLarge,
            color = InkPrimary
        )
        Icon(
            imageVector = Icons.Rounded.ChevronRight,
            contentDescription = null,
            tint = InkMuted,
            modifier = Modifier.size(20.dp)
        )
    }
}

@Composable
private fun FullScreenTestRunDialog(
    countdownSeconds: Int,
    onCancel: () -> Unit
) {
    Dialog(
        onDismissRequest = onCancel,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
            dismissOnBackPress = true,
            dismissOnClickOutside = false
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(AlarmOledBg)
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(horizontal = 28.dp, vertical = 36.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxSize(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "TEST RUN",
                    style = MaterialTheme.typography.labelSmall.copy(letterSpacing = 2.0.sp),
                    color = InkMuted
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(20.dp)
                ) {
                    Text(
                        text = "${countdownSeconds}s",
                        style = MaterialTheme.typography.displayLarge.copy(
                            fontSize = 88.sp,
                            lineHeight = 92.sp,
                            fontWeight = FontWeight.Bold
                        ),
                        color = JddGoldBright,
                        textAlign = TextAlign.Center
                    )

                    Text(
                        text = "Lock your phone to verify full screen wake up and see if it's actually working.",
                        style = MaterialTheme.typography.bodyLarge.copy(
                            lineHeight = 24.sp
                        ),
                        color = InkSecondary,
                        textAlign = TextAlign.Center
                    )
                }

                OutlinedButton(
                    onClick = onCancel,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(54.dp),
                    shape = CircleShape,
                    border = BorderStroke(1.dp, HairlineDivider)
                ) {
                    Text(
                        text = "Cancel",
                        style = MaterialTheme.typography.titleMedium,
                        color = InkPrimary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun TimePickerModalDialog(
    title: String,
    initialHour: Int,
    initialMinute: Int,
    onDismiss: () -> Unit,
    onConfirm: (Int, Int) -> Unit
) {
    val pickerState = rememberTimePickerState(
        initialHour = initialHour,
        initialMinute = initialMinute,
        is24Hour = false
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = CharcoalSurface,
        titleContentColor = InkPrimary,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            TimePicker(
                state = pickerState,
                colors = TimePickerDefaults.colors(
                    clockDialColor = CharcoalElevated,
                    selectorColor = JddGold,
                    containerColor = CharcoalSurface,
                    periodSelectorBorderColor = HairlineDivider,
                    periodSelectorSelectedContainerColor = JddGoldTint,
                    periodSelectorSelectedContentColor = JddGoldBright,
                    periodSelectorUnselectedContentColor = InkSecondary,
                    timeSelectorSelectedContainerColor = JddGoldTint,
                    timeSelectorSelectedContentColor = JddGoldBright,
                    timeSelectorUnselectedContainerColor = CharcoalElevated,
                    timeSelectorUnselectedContentColor = InkPrimary
                )
            )
        },
        confirmButton = {
            TextButton(onClick = { onConfirm(pickerState.hour, pickerState.minute) }) {
                Text("Save", color = JddGoldBright, fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = InkSecondary)
            }
        }
    )
}
