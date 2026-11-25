package com.maxai.jarvis.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.util.PreferenceManager
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject
import kotlin.time.Duration.Companion.milliseconds

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val systemRepository: SystemRepository,
    val preferenceManager: PreferenceManager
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
        val isDynamicColorEnabled: Boolean = false
    )

    private val _status = MutableStateFlow(SystemStatus())
    val status = _status.asStateFlow()

    init {
        startPolling()
    }

    fun toggleWakeWord() {
        viewModelScope.launch {
            val current = preferenceManager.isWakeWordEnabled.first()
            val next = !current
            preferenceManager.setWakeWordEnabled(next)

            val intent = Intent(context, com.maxai.jarvis.service.MaxWakeWordService::class.java)
            if (next) {
                if (systemRepository.hasMicrophonePermission()) {
                    context.startForegroundService(intent)
                }
            } else {
                context.stopService(intent)
            }
            refreshStatusNow()
        }
    }

    fun toggleDynamicColor() {
        viewModelScope.launch {
            val current = preferenceManager.isDynamicColorEnabled.first()
            preferenceManager.setDynamicColorEnabled(!current)
            refreshStatusNow()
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
                isDynamicColorEnabled = preferenceManager.isDynamicColorEnabled.first()
            )
            if (current != next) {
                _status.value = next
            }
        }
    }

    private fun startPolling() {
        viewModelScope.launch {
            while (true) {
                refreshStatusNow()
                delay(5000.milliseconds)
            }
        }
    }
}
