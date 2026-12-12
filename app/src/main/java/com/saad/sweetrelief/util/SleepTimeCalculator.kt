package com.saad.sweetrelief.util

import com.saad.sweetrelief.data.FrequencyPreset
import com.saad.sweetrelief.data.SleepSettings
import java.security.SecureRandom
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

data class RemainingSleepResult(
    val hours: Int,
    val minutes: Int,
    val totalMinutes: Int,
    val bannerText: String,
    val compactRemainingText: String
)

/**
 * Pure time-calculation helpers for stealth randomization and remaining sleep formatting.
 */
object SleepTimeCalculator {

    private val secureRandom = SecureRandom()
    private val displayTimeFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)
    private val alarmDigitsFormatter = DateTimeFormatter.ofPattern("h:mm", Locale.US)

    /**
     * Picks a hidden trigger timestamp inside a future night:
     * 1) Samples a day offset within [FrequencyPreset.minDays, FrequencyPreset.maxDays].
     * 2) Advances day-by-day until the target calendar date matches an enabled weekday.
     * 3) Samples a uniformly random second inside the Nightly Window [startMinutes, endMinutes).
     */
    fun computeRandomTriggerEpochMillis(
        now: ZonedDateTime = ZonedDateTime.now(),
        windowStartMinutes: Int,
        windowEndMinutes: Int,
        frequencyPreset: FrequencyPreset,
        activeDaysOfWeek: Set<Int>
    ): Long {
        val allowedDays = activeDaysOfWeek
            .filter { it in 1..7 }
            .toSet()
            .ifEmpty { SleepSettings.DEFAULT_ACTIVE_DAYS }

        val minDays = frequencyPreset.minDays
        val maxDays = frequencyPreset.maxDays.coerceAtLeast(minDays)
        val dayOffset = minDays + secureRandom.nextInt(maxDays - minDays + 1)

        var candidateDate = now.toLocalDate().plusDays(dayOffset.toLong())
        for (i in 0 until 7) {
            if (candidateDate.dayOfWeek.value in allowedDays) {
                break
            }
            candidateDate = candidateDate.plusDays(1)
        }

        val startSec = windowStartMinutes.coerceIn(0, 1439) * 60
        val endSec = windowEndMinutes.coerceIn(0, 1439) * 60
        val windowDurationSeconds = when {
            endSec > startSec -> endSec - startSec
            endSec < startSec -> (86_400 - startSec) + endSec
            else -> 60 // Degenerate identical start/end -> 1-minute slice
        }

        val randomOffsetSeconds = secureRandom.nextInt(windowDurationSeconds)
        val startHour = (startSec / 3600) % 24
        val startMinute = (startSec % 3600) / 60

        var triggerDateTime = candidateDate
            .atTime(startHour, startMinute, 0)
            .atZone(now.zone)
            .plusSeconds(randomOffsetSeconds.toLong())

        // Guarantee strictly future timestamp even if clock or dayOffset edge-case occurs.
        while (!triggerDateTime.isAfter(now.plusSeconds(5))) {
            triggerDateTime = triggerDateTime.plusDays(1)
            while (triggerDateTime.dayOfWeek.value !in allowedDays) {
                triggerDateTime = triggerDateTime.plusDays(1)
            }
        }

        return triggerDateTime.toInstant().toEpochMilli()
    }

    /**
     * Computes remaining sleep from [now] until the next occurrence of [realWakeUpMinutes].
     */
    fun calculateRemainingSleep(
        now: LocalTime,
        realWakeUpMinutes: Int
    ): RemainingSleepResult {
        val safeWakeMinutes = realWakeUpMinutes.coerceIn(0, 1439)
        val nowMinutes = now.hour * 60 + now.minute
        var diffMinutes = safeWakeMinutes - nowMinutes
        if (diffMinutes < 0) {
            diffMinutes += 1440
        }

        val hours = diffMinutes / 60
        val minutes = diffMinutes % 60

        val bannerText = when {
            diffMinutes == 0 -> "YOUR REAL WAKE-UP TIME IS RIGHT NOW"
            hours > 0 && minutes > 0 -> {
                val hrWord = if (hours == 1) "HR" else "HRS"
                val minWord = if (minutes == 1) "MIN" else "MINS"
                "YOU STILL HAVE $hours $hrWord $minutes $minWord LEFT TO SLEEP"
            }
            hours > 0 -> {
                val hrWord = if (hours == 1) "HR" else "HRS"
                "YOU STILL HAVE $hours $hrWord LEFT TO SLEEP"
            }
            else -> {
                val minWord = if (minutes == 1) "MIN" else "MINS"
                "YOU STILL HAVE $minutes $minWord LEFT TO SLEEP"
            }
        }

        val compactRemainingText = when {
            diffMinutes == 0 -> "Time to wake up"
            hours > 0 && minutes > 0 -> {
                val hrWord = if (hours == 1) "hr" else "hrs"
                val minWord = if (minutes == 1) "min" else "mins"
                "$hours $hrWord $minutes $minWord left to sleep"
            }
            hours > 0 -> {
                val hrWord = if (hours == 1) "hr" else "hrs"
                "$hours $hrWord left to sleep"
            }
            else -> {
                val minWord = if (minutes == 1) "min" else "mins"
                "$minutes $minWord left to sleep"
            }
        }

        return RemainingSleepResult(
            hours = hours,
            minutes = minutes,
            totalMinutes = diffMinutes,
            bannerText = bannerText,
            compactRemainingText = compactRemainingText
        )
    }

    fun formatMinutesOfDay(minutesOfDay: Int): String {
        val safe = minutesOfDay.coerceIn(0, 1439)
        val time = LocalTime.of(safe / 60, safe % 60)
        return time.format(displayTimeFormatter)
    }

    fun formatCurrentClock(zoneId: ZoneId = ZoneId.systemDefault()): String {
        return ZonedDateTime.now(zoneId).toLocalTime().format(displayTimeFormatter)
    }

    fun formatAlarmClockDigits(zoneId: ZoneId = ZoneId.systemDefault()): String {
        return ZonedDateTime.now(zoneId).toLocalTime().format(alarmDigitsFormatter)
    }
}
