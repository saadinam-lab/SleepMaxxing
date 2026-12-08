package com.saad.sweetrelief.data

import android.content.Context
import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.core.stringSetPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import java.io.IOException

private val Context.sleepSettingsDataStore: DataStore<Preferences> by preferencesDataStore(
    name = "sleep_maxxing_settings"
)

/**
 * Jetpack DataStore persistence for SleepMaxxing preferences.
 * Public UI flows emit only [SleepSettings] (never the hidden target epoch millis).
 */
class SleepSettingsDataStore(context: Context) {

    private val appContext = context.applicationContext

    private object Keys {
        val IS_ARMED = booleanPreferencesKey("is_armed")
        val WINDOW_START_MINUTES = intPreferencesKey("window_start_minutes")
        val WINDOW_END_MINUTES = intPreferencesKey("window_end_minutes")
        val REAL_WAKEUP_MINUTES = intPreferencesKey("real_wakeup_minutes")
        val FREQUENCY_PRESET = stringPreferencesKey("frequency_preset")
        val ACTIVE_DAYS_OF_WEEK = stringSetPreferencesKey("active_days_of_week")
        val HIDDEN_TARGET_EPOCH_MILLIS = longPreferencesKey("hidden_target_epoch_millis")
    }

    val settingsFlow: Flow<SleepSettings> = appContext.sleepSettingsDataStore.data
        .catch { exception ->
            if (exception is IOException) {
                emit(emptyPreferences())
            } else {
                throw exception
            }
        }
        .map { prefs -> prefs.toSleepSettings() }

    suspend fun getCurrentSettings(): SleepSettings {
        return settingsFlow.first()
    }

    suspend fun updateIsArmed(isArmed: Boolean) {
        appContext.sleepSettingsDataStore.edit { prefs ->
            prefs[Keys.IS_ARMED] = isArmed
        }
    }

    suspend fun updateNightlyWindow(startMinutes: Int, endMinutes: Int) {
        appContext.sleepSettingsDataStore.edit { prefs ->
            prefs[Keys.WINDOW_START_MINUTES] = startMinutes.coerceIn(0, 1439)
            prefs[Keys.WINDOW_END_MINUTES] = endMinutes.coerceIn(0, 1439)
        }
    }

    suspend fun updateRealWakeUpMinutes(minutes: Int) {
        appContext.sleepSettingsDataStore.edit { prefs ->
            prefs[Keys.REAL_WAKEUP_MINUTES] = minutes.coerceIn(0, 1439)
        }
    }

    suspend fun updateFrequencyPreset(preset: FrequencyPreset) {
        appContext.sleepSettingsDataStore.edit { prefs ->
            prefs[Keys.FREQUENCY_PRESET] = preset.key
        }
    }

    suspend fun updateActiveDays(days: Set<Int>) {
        val sanitized = days.filter { it in 1..7 }.map { it.toString() }.toSet()
        appContext.sleepSettingsDataStore.edit { prefs ->
            prefs[Keys.ACTIVE_DAYS_OF_WEEK] = sanitized
        }
    }

    internal suspend fun saveHiddenTargetBackup(targetEpochMillis: Long?) {
        appContext.sleepSettingsDataStore.edit { prefs ->
            if (targetEpochMillis == null || targetEpochMillis <= 0L) {
                prefs.remove(Keys.HIDDEN_TARGET_EPOCH_MILLIS)
            } else {
                prefs[Keys.HIDDEN_TARGET_EPOCH_MILLIS] = targetEpochMillis
            }
        }
    }

    internal suspend fun readHiddenTargetBackup(): Long? {
        val prefs = appContext.sleepSettingsDataStore.data
            .catch { exception ->
                if (exception is IOException) emit(emptyPreferences()) else throw exception
            }
            .first()
        return prefs[Keys.HIDDEN_TARGET_EPOCH_MILLIS]?.takeIf { it > 0L }
    }

    private fun Preferences.toSleepSettings(): SleepSettings {
        val parsedDays = this[Keys.ACTIVE_DAYS_OF_WEEK]
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 1..7 }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: SleepSettings.DEFAULT_ACTIVE_DAYS

        return SleepSettings(
            isArmed = this[Keys.IS_ARMED] ?: false,
            windowStartMinutes = this[Keys.WINDOW_START_MINUTES]
                ?: SleepSettings.DEFAULT_WINDOW_START_MINUTES,
            windowEndMinutes = this[Keys.WINDOW_END_MINUTES]
                ?: SleepSettings.DEFAULT_WINDOW_END_MINUTES,
            realWakeUpMinutes = this[Keys.REAL_WAKEUP_MINUTES]
                ?: SleepSettings.DEFAULT_REAL_WAKEUP_MINUTES,
            frequencyPreset = FrequencyPreset.fromKey(this[Keys.FREQUENCY_PRESET]),
            activeDaysOfWeek = parsedDays
        )
    }
}
