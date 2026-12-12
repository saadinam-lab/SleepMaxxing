package com.saad.sweetrelief

import com.saad.sweetrelief.data.FrequencyPreset
import com.saad.sweetrelief.util.SleepTimeCalculator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class SleepTimeCalculatorTest {

    @Test
    fun calculateRemainingSleep_exactPromptExample() {
        val result = SleepTimeCalculator.calculateRemainingSleep(
            now = LocalTime.of(3, 18),
            realWakeUpMinutes = 7 * 60
        )
        assertEquals(3, result.hours)
        assertEquals(42, result.minutes)
        assertEquals("YOU STILL HAVE 3 HRS 42 MINS LEFT TO SLEEP", result.bannerText)
        assertEquals("3 hrs 42 mins left to sleep", result.compactRemainingText)
    }

    @Test
    fun calculateRemainingSleep_wrapsAcrossMidnight() {
        val result = SleepTimeCalculator.calculateRemainingSleep(
            now = LocalTime.of(23, 30),
            realWakeUpMinutes = 7 * 60
        )
        assertEquals(7, result.hours)
        assertEquals(30, result.minutes)
        assertEquals("YOU STILL HAVE 7 HRS 30 MINS LEFT TO SLEEP", result.bannerText)
        assertEquals("7 hrs 30 mins left to sleep", result.compactRemainingText)
    }

    @Test
    fun computeRandomTriggerEpochMillis_respectsWindowAndWeekdays() {
        val zone = ZoneId.of("UTC")
        val now = ZonedDateTime.of(2026, 11, 16, 22, 0, 0, 0, zone)
        val activeWeekdays = setOf(1, 2, 3, 4, 5) // Mon-Fri only

        repeat(100) {
            val triggerMillis = SleepTimeCalculator.computeRandomTriggerEpochMillis(
                now = now,
                windowStartMinutes = 2 * 60,
                windowEndMinutes = 5 * 60,
                frequencyPreset = FrequencyPreset.FREQUENT,
                activeDaysOfWeek = activeWeekdays
            )

            assertTrue(triggerMillis > now.toInstant().toEpochMilli())

            val scheduled = ZonedDateTime.ofInstant(Instant.ofEpochMilli(triggerMillis), zone)
            assertTrue(scheduled.dayOfWeek.value in activeWeekdays)

            val minuteOfDay = scheduled.hour * 60 + scheduled.minute
            assertTrue(minuteOfDay in 120 until 300)
        }
    }
}
