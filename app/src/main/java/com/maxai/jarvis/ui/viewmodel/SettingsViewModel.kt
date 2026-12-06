package com.maxai.jarvis.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxai.jarvis.data.repository.LocalDataWiper
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.ui.theme.MaxThemeMode
import com.maxai.jarvis.util.PreferenceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import timber.log.Timber
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val systemRepository: SystemRepository,
    val preferenceManager: PreferenceManager,
    private val localDataWiper: LocalDataWiper
) : ViewModel() {

    @Stable
    data class SystemStatus(
        val isServiceEnabled: Boolean = false,
        val hasNotificationAccess: Boolean = false,
        val hasMicrophonePermission: Boolean = false,
        val hasOverlayPermission: Boolean = false,
        val hasWriteSettings: Boolean = false,
        val isIgnoringBatteryOptimizations: Boolean = false,
        val isWakeWordEnabled: Boolean = false,
        val isDynamicColorEnabled: Boolean = false,
        val themeMode: MaxThemeMode = MaxThemeMode.SYSTEM
    )

    private val _status = MutableStateFlow(SystemStatus())
    val status = _status.asStateFlow()

    init {
        refreshStatus()
        combine(
            preferenceManager.isWakeWordEnabled,
            preferenceManager.isDynamicColorEnabled,
            preferenceManager.themeMode
        ) { wakeEnabled, dynamicEnabled, rawMode ->
            Triple(wakeEnabled, dynamicEnabled, MaxThemeMode.fromStorage(rawMode))
        }.onEach { (wakeEnabled, dynamicEnabled, themeMode) ->
            _status.value = _status.value.copy(
                isWakeWordEnabled = wakeEnabled,
                isDynamicColorEnabled = dynamicEnabled,
                themeMode = themeMode
            )
        }.launchIn(viewModelScope)
    }

    fun refreshStatus() {
        viewModelScope.launch {
            refreshStatusNow()
        }
    }

    fun toggleWakeWord(onMissingMicPermission: () -> Unit = {}) {
        viewModelScope.launch {
            val current = preferenceManager.isWakeWordEnabled.first()
            val next = !current
            if (next && !systemRepository.hasMicrophonePermission()) {
                onMissingMicPermission()
                refreshStatusNow()
                return@launch
            }
            applyWakeWordState(next)
        }
    }

    fun enableWakeWordAfterPermissionGrant() {
        viewModelScope.launch {
            if (systemRepository.hasMicrophonePermission()) {
                applyWakeWordState(true)
            }
        }
    }

    private suspend fun applyWakeWordState(enabled: Boolean) {
        preferenceManager.setWakeWordEnabled(enabled)
        val intent = Intent(context, MaxWakeWordService::class.java)
        if (enabled) {
            runCatching { context.startForegroundService(intent) }
                .onFailure { Timber.w(it, "Failed to start MaxWakeWordService") }
        } else {
            runCatching { context.stopService(intent) }
                .onFailure { Timber.w(it, "Failed to stop MaxWakeWordService") }
        }
        refreshStatusNow()
    }

    fun toggleDynamicColor() {
        viewModelScope.launch {
            val current = preferenceManager.isDynamicColorEnabled.first()
            preferenceManager.setDynamicColorEnabled(!current)
            refreshStatusNow()
        }
    }

    fun cycleThemeMode() {
        viewModelScope.launch {
            val entries = MaxThemeMode.entries
            val next = entries[(_status.value.themeMode.ordinal + 1) % entries.size]
            preferenceManager.setThemeMode(next.storageValue)
        }
    }

    fun wipeAllLocalMemory(onComplete: () -> Unit = {}) {
        viewModelScope.launch {
            localDataWiper.wipeAll()
            refreshStatusNow()
            onComplete()
        }
    }

    private suspend fun refreshStatusNow() {
        runCatching {
            val current = _status.value
            val next = SystemStatus(
                isServiceEnabled = systemRepository.isAccessibilityEnabled(),
                hasNotificationAccess = systemRepository.hasNotificationAccess(),
                hasMicrophonePermission = systemRepository.hasMicrophonePermission(),
                hasOverlayPermission = systemRepository.hasOverlayPermission(),
                hasWriteSettings = systemRepository.hasWriteSettingsPermission(),
                isIgnoringBatteryOptimizations = systemRepository.isIgnoringBatteryOptimizations(),
                isWakeWordEnabled = preferenceManager.isWakeWordEnabled.first(),
                isDynamicColorEnabled = preferenceManager.isDynamicColorEnabled.first(),
                themeMode = MaxThemeMode.fromStorage(preferenceManager.themeMode.first())
            )
            if (current != next) {
                _status.value = next
            }
        }
    }
}
