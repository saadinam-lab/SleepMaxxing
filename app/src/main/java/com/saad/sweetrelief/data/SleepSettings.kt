package com.saad.sweetrelief.data

/**
 * User-configurable preferences exposed to the UI.
 * Deliberately excludes any scheduled alarm timestamp so no spoiler can ever be rendered.
 */
data class SleepSettings(
    val isArmed: Boolean = false,
    val windowStartMinutes: Int = DEFAULT_WINDOW_START_MINUTES,
    val windowEndMinutes: Int = DEFAULT_WINDOW_END_MINUTES,
    val realWakeUpMinutes: Int = DEFAULT_REAL_WAKEUP_MINUTES,
    val frequencyPreset: FrequencyPreset = FrequencyPreset.OCCASIONAL,
    val activeDaysOfWeek: Set<Int> = DEFAULT_ACTIVE_DAYS
) {
    companion object {
        const val DEFAULT_WINDOW_START_MINUTES = 2 * 60 // 02:00 AM
        const val DEFAULT_WINDOW_END_MINUTES = 5 * 60 // 05:00 AM
        const val DEFAULT_REAL_WAKEUP_MINUTES = 7 * 60 // 07:00 AM
        val DEFAULT_ACTIVE_DAYS: Set<Int> = setOf(1, 2, 3, 4, 5) // Mon-Fri
    }
}
