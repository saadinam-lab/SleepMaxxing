package com.saad.sweetrelief.data

/**
 * Controls how many nights elapse between hidden surprise wakeups.
 */
enum class FrequencyPreset(
    val key: String,
    val label: String,
    val subtitle: String,
    val minDays: Int,
    val maxDays: Int
) {
    RARE(
        key = "RARE",
        label = "Rare (1-2x / month)",
        subtitle = "Random gap of 12 to 22 days",
        minDays = 12,
        maxDays = 22
    ),
    OCCASIONAL(
        key = "OCCASIONAL",
        label = "Occasional (1x / week)",
        subtitle = "Random gap of 4 to 9 days",
        minDays = 4,
        maxDays = 9
    ),
    FREQUENT(
        key = "FREQUENT",
        label = "Frequent (2-3x / week)",
        subtitle = "Random gap of 2 to 4 days",
        minDays = 2,
        maxDays = 4
    );

    companion object {
        fun fromKey(key: String?): FrequencyPreset {
            return entries.firstOrNull { it.key == key } ?: OCCASIONAL
        }
    }
}
