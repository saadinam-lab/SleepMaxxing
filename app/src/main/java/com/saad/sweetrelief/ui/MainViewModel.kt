package com.saad.sweetrelief.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.saad.sweetrelief.data.FrequencyPreset
import com.saad.sweetrelief.data.HiddenTargetVault
import com.saad.sweetrelief.data.SleepSettings
import com.saad.sweetrelief.data.SleepSettingsDataStore
import com.saad.sweetrelief.scheduler.StealthScheduler
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val dataStore = SleepSettingsDataStore(appContext)
    private val vault = HiddenTargetVault(appContext)

    val settings: StateFlow<SleepSettings> = dataStore.settingsFlow.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = SleepSettings()
    )

    private val _permissionStatus = MutableStateFlow(PermissionHelper.checkStatus(appContext))
    val permissionStatus: StateFlow<PermissionStatus> = _permissionStatus.asStateFlow()

    private val _testCountdownSeconds = MutableStateFlow<Int?>(null)
    val testCountdownSeconds: StateFlow<Int?> = _testCountdownSeconds.asStateFlow()

    private var countdownJob: Job? = null

    fun refreshPermissions() {
        _permissionStatus.value = PermissionHelper.checkStatus(appContext)
    }

    fun setArmed(armed: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dataStore.getCurrentSettings()
            if (armed) {
                StealthScheduler.armAndScheduleNext(appContext, current)
            } else {
                StealthScheduler.disarm(appContext)
            }
        }
    }

    fun rerollHiddenNight() {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dataStore.getCurrentSettings()
            if (current.isArmed) {
                StealthScheduler.armAndScheduleNext(appContext, current)
            }
        }
    }

    fun updateNightlyWindow(startMinutes: Int, endMinutes: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            dataStore.updateNightlyWindow(startMinutes, endMinutes)
            val updated = dataStore.getCurrentSettings()
            vault.syncSettingsSnapshot(updated)
            if (updated.isArmed) {
                StealthScheduler.armAndScheduleNext(appContext, updated)
            }
        }
    }

    fun updateRealWakeUpMinutes(minutes: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            dataStore.updateRealWakeUpMinutes(minutes)
            val updated = dataStore.getCurrentSettings()
            vault.syncSettingsSnapshot(updated)
        }
    }

    fun updateFrequencyPreset(preset: FrequencyPreset) {
        viewModelScope.launch(Dispatchers.IO) {
            dataStore.updateFrequencyPreset(preset)
            val updated = dataStore.getCurrentSettings()
            vault.syncSettingsSnapshot(updated)
            if (updated.isArmed) {
                StealthScheduler.armAndScheduleNext(appContext, updated)
            }
        }
    }

    fun toggleDayOfWeek(isoDay: Int) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = dataStore.getCurrentSettings()
            val mutable = current.activeDaysOfWeek.toMutableSet()
            if (isoDay in mutable) {
                if (mutable.size <= 1) {
                    // Keep at least one weekday selected so scheduling always has a valid day.
                    return@launch
                }
                mutable.remove(isoDay)
            } else {
                mutable.add(isoDay)
            }
            dataStore.updateActiveDays(mutable)
            val updated = dataStore.getCurrentSettings()
            vault.syncSettingsSnapshot(updated)
            if (updated.isArmed) {
                StealthScheduler.armAndScheduleNext(appContext, updated)
            }
        }
    }

    fun scheduleTestIn60Seconds() {
        val triggerAtMillis = StealthScheduler.scheduleTestIn60Seconds(appContext)
        countdownJob?.cancel()
        countdownJob = viewModelScope.launch {
            while (true) {
                val remainingMs = triggerAtMillis - System.currentTimeMillis()
                if (remainingMs <= 0L) {
                    _testCountdownSeconds.value = null
                    break
                }
                _testCountdownSeconds.value = ((remainingMs + 999L) / 1000L).toInt()
                delay(250L)
            }
        }
    }

    fun cancelTestAlarm() {
        countdownJob?.cancel()
        countdownJob = null
        _testCountdownSeconds.value = null
        StealthScheduler.cancelTestAlarm(appContext)
    }

    override fun onCleared() {
        countdownJob?.cancel()
        super.onCleared()
    }
}
