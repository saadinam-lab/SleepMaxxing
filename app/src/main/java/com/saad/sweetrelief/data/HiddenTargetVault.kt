package com.saad.sweetrelief.data

import android.content.Context
import android.content.SharedPreferences
import android.os.UserManager
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

/**
 * Encrypted storage vault for the hidden stealth trigger timestamp and reboot-recovery snapshot.
 *
 * Intentionally isolated from the UI layer so the exact scheduled wakeup timestamp can never
 * leak into ViewModels or Compose state.
 */
class HiddenTargetVault(context: Context) {

    private val appContext = context.applicationContext

    private val encryptedPrefs: SharedPreferences? by lazy {
        runCatching {
            val masterKey = MasterKey.Builder(appContext)
                .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
                .build()
            EncryptedSharedPreferences.create(
                appContext,
                ENCRYPTED_PREFS_FILE,
                masterKey,
                EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
                EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
            )
        }.getOrNull()
    }

    private val directBootMirrorPrefs: SharedPreferences by lazy {
        val deviceProtectedContext = appContext.createDeviceProtectedStorageContext()
        deviceProtectedContext.getSharedPreferences(DIRECT_BOOT_MIRROR_FILE, Context.MODE_PRIVATE)
    }

    private fun isUserUnlocked(): Boolean {
        val userManager = appContext.getSystemService(UserManager::class.java)
        return userManager?.isUserUnlocked ?: true
    }

    fun saveHiddenSchedule(targetEpochMillis: Long, settings: SleepSettings) {
        if (isUserUnlocked()) {
            encryptedPrefs?.edit()?.apply {
                putLong(KEY_HIDDEN_TARGET_EPOCH_MILLIS, targetEpochMillis)
                putBoolean(KEY_IS_ARMED, settings.isArmed)
                putInt(KEY_WINDOW_START_MIN, settings.windowStartMinutes)
                putInt(KEY_WINDOW_END_MIN, settings.windowEndMinutes)
                putInt(KEY_REAL_WAKEUP_MIN, settings.realWakeUpMinutes)
                putString(KEY_FREQUENCY_PRESET, settings.frequencyPreset.key)
                putStringSet(
                    KEY_ACTIVE_DAYS,
                    settings.activeDaysOfWeek.map { it.toString() }.toSet()
                )
                apply()
            }
        }

        // Maintain a direct-boot mirror so LOCKED_BOOT_COMPLETED can re-arm immediately on reboot.
        directBootMirrorPrefs.edit().apply {
            putLong(KEY_HIDDEN_TARGET_EPOCH_MILLIS, targetEpochMillis)
            putBoolean(KEY_IS_ARMED, settings.isArmed)
            putInt(KEY_WINDOW_START_MIN, settings.windowStartMinutes)
            putInt(KEY_WINDOW_END_MIN, settings.windowEndMinutes)
            putInt(KEY_REAL_WAKEUP_MIN, settings.realWakeUpMinutes)
            putString(KEY_FREQUENCY_PRESET, settings.frequencyPreset.key)
            putStringSet(
                KEY_ACTIVE_DAYS,
                settings.activeDaysOfWeek.map { it.toString() }.toSet()
            )
            apply()
        }
    }

    fun clearHiddenTarget(isArmed: Boolean = false) {
        if (isUserUnlocked()) {
            encryptedPrefs?.edit()?.apply {
                remove(KEY_HIDDEN_TARGET_EPOCH_MILLIS)
                putBoolean(KEY_IS_ARMED, isArmed)
                apply()
            }
        }
        directBootMirrorPrefs.edit().apply {
            remove(KEY_HIDDEN_TARGET_EPOCH_MILLIS)
            putBoolean(KEY_IS_ARMED, isArmed)
            apply()
        }
    }

    fun readHiddenTargetEpochMillis(): Long? {
        if (isUserUnlocked()) {
            val fromEncrypted = encryptedPrefs
                ?.getLong(KEY_HIDDEN_TARGET_EPOCH_MILLIS, -1L)
                ?.takeIf { it > 0L }
            if (fromEncrypted != null) return fromEncrypted
        }
        return directBootMirrorPrefs
            .getLong(KEY_HIDDEN_TARGET_EPOCH_MILLIS, -1L)
            .takeIf { it > 0L }
    }

    fun readFallbackSettings(): SleepSettings {
        val prefs = if (isUserUnlocked()) {
            encryptedPrefs ?: directBootMirrorPrefs
        } else {
            directBootMirrorPrefs
        }
        val activeDays = prefs.getStringSet(KEY_ACTIVE_DAYS, null)
            ?.mapNotNull { it.toIntOrNull() }
            ?.filter { it in 1..7 }
            ?.toSet()
            ?.takeIf { it.isNotEmpty() }
            ?: SleepSettings.DEFAULT_ACTIVE_DAYS

        return SleepSettings(
            isArmed = prefs.getBoolean(KEY_IS_ARMED, false),
            windowStartMinutes = prefs.getInt(
                KEY_WINDOW_START_MIN,
                SleepSettings.DEFAULT_WINDOW_START_MINUTES
            ),
            windowEndMinutes = prefs.getInt(
                KEY_WINDOW_END_MIN,
                SleepSettings.DEFAULT_WINDOW_END_MINUTES
            ),
            realWakeUpMinutes = prefs.getInt(
                KEY_REAL_WAKEUP_MIN,
                SleepSettings.DEFAULT_REAL_WAKEUP_MINUTES
            ),
            frequencyPreset = FrequencyPreset.fromKey(prefs.getString(KEY_FREQUENCY_PRESET, null)),
            activeDaysOfWeek = activeDays
        )
    }

    fun syncSettingsSnapshot(settings: SleepSettings) {
        if (isUserUnlocked()) {
            encryptedPrefs?.edit()?.apply {
                putBoolean(KEY_IS_ARMED, settings.isArmed)
                putInt(KEY_WINDOW_START_MIN, settings.windowStartMinutes)
                putInt(KEY_WINDOW_END_MIN, settings.windowEndMinutes)
                putInt(KEY_REAL_WAKEUP_MIN, settings.realWakeUpMinutes)
                putString(KEY_FREQUENCY_PRESET, settings.frequencyPreset.key)
                putStringSet(
                    KEY_ACTIVE_DAYS,
                    settings.activeDaysOfWeek.map { it.toString() }.toSet()
                )
                apply()
            }
        }
        directBootMirrorPrefs.edit().apply {
            putBoolean(KEY_IS_ARMED, settings.isArmed)
            putInt(KEY_WINDOW_START_MIN, settings.windowStartMinutes)
            putInt(KEY_WINDOW_END_MIN, settings.windowEndMinutes)
            putInt(KEY_REAL_WAKEUP_MIN, settings.realWakeUpMinutes)
            putString(KEY_FREQUENCY_PRESET, settings.frequencyPreset.key)
            putStringSet(
                KEY_ACTIVE_DAYS,
                settings.activeDaysOfWeek.map { it.toString() }.toSet()
            )
            apply()
        }
    }

    companion object {
        private const val ENCRYPTED_PREFS_FILE = "sleepmaxxing_secret_vault"
        private const val DIRECT_BOOT_MIRROR_FILE = "sleepmaxxing_direct_boot_vault"
        private const val KEY_HIDDEN_TARGET_EPOCH_MILLIS = "hidden_target_epoch_millis"
        private const val KEY_IS_ARMED = "is_armed"
        private const val KEY_WINDOW_START_MIN = "window_start_min"
        private const val KEY_WINDOW_END_MIN = "window_end_min"
        private const val KEY_REAL_WAKEUP_MIN = "real_wakeup_min"
        private const val KEY_FREQUENCY_PRESET = "frequency_preset"
        private const val KEY_ACTIVE_DAYS = "active_days"
    }
}
