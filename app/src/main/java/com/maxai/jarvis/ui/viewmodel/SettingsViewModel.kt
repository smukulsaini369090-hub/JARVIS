package com.maxai.jarvis.ui.viewmodel

import android.content.Context
import android.content.Intent
import androidx.compose.runtime.Stable
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.maxai.jarvis.data.remote.AppReleaseInfo
import com.maxai.jarvis.data.remote.AppUpdateRepository
import com.maxai.jarvis.data.remote.UpdateCheckResult
import com.maxai.jarvis.data.repository.LocalDataWiper
import com.maxai.jarvis.data.repository.SystemRepository
import com.maxai.jarvis.di.DefaultDirectDistributionPolicy
import com.maxai.jarvis.di.DistributionPolicy
import com.maxai.jarvis.service.MaxWakeWordService
import com.maxai.jarvis.ui.theme.MaxThemeMode
import com.maxai.jarvis.util.PreferenceManager
import com.maxai.jarvis.util.RestrictedSettingsHelper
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

sealed interface SettingsUpdateState {
    data object Idle : SettingsUpdateState
    data object Checking : SettingsUpdateState
    data class Available(val release: AppReleaseInfo) : SettingsUpdateState
    data class UpToDate(val currentVersion: String) : SettingsUpdateState
    data class Error(val message: String) : SettingsUpdateState
}

@HiltViewModel
class SettingsViewModel private constructor(
    private val context: Context,
    private val systemRepository: SystemRepository,
    val preferenceManager: PreferenceManager,
    private val localDataWiper: LocalDataWiper,
    val updateRepository: AppUpdateRepository?,
    private val distributionPolicy: DistributionPolicy,
    @Suppress("UNUSED_PARAMETER") unusedMarker: Boolean
) : ViewModel() {

    @Inject
    constructor(
        @ApplicationContext context: Context,
        systemRepository: SystemRepository,
        preferenceManager: PreferenceManager,
        localDataWiper: LocalDataWiper,
        updateRepository: AppUpdateRepository,
        distributionPolicy: DistributionPolicy
    ) : this(context, systemRepository, preferenceManager, localDataWiper, updateRepository, distributionPolicy, true)

    constructor(
        context: Context,
        systemRepository: SystemRepository,
        preferenceManager: PreferenceManager,
        localDataWiper: LocalDataWiper,
        updateRepository: AppUpdateRepository
    ) : this(context, systemRepository, preferenceManager, localDataWiper, updateRepository, DefaultDirectDistributionPolicy, false)

    constructor(
        context: Context,
        systemRepository: SystemRepository,
        preferenceManager: PreferenceManager,
        localDataWiper: LocalDataWiper
    ) : this(context, systemRepository, preferenceManager, localDataWiper, null, DefaultDirectDistributionPolicy, false)

    val canSelfUpdate: Boolean get() = distributionPolicy.canSelfUpdate
    val portalBaseUrl: String get() = distributionPolicy.portalBaseUrl
    val channelName: String get() = distributionPolicy.channelName
    val supportsDirectRestrictedSettingsGuide: Boolean get() = distributionPolicy.supportsDirectRestrictedSettingsGuide

    fun reopenReadinessChecklist() {
        viewModelScope.launch {
            runCatching { preferenceManager.setReadinessChecklistDismissed(false) }
        }
        refreshStatus()
    }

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
        val themeMode: MaxThemeMode = MaxThemeMode.SYSTEM,
        val showRestrictedSettingsHelp: Boolean = false
    )

    private val _status = MutableStateFlow(SystemStatus())
    val status = _status.asStateFlow()

    private val _updateState = MutableStateFlow<SettingsUpdateState>(SettingsUpdateState.Idle)
    val updateState = _updateState.asStateFlow()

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

    fun setThemeMode(mode: MaxThemeMode) {
        viewModelScope.launch {
            preferenceManager.setThemeMode(mode.storageValue)
        }
    }

    fun wipeAllLocalMemory(onComplete: () -> Unit = {}) {
        updateRepository?.cancelDownload()
        updateRepository?.resetDownloadState()
        _updateState.value = SettingsUpdateState.Idle
        viewModelScope.launch {
            localDataWiper.wipeAll()
            refreshStatusNow()
            onComplete()
        }
    }

    fun checkForUpdatesManually() {
        if (!distributionPolicy.canSelfUpdate) return
        val repo = updateRepository ?: return
        viewModelScope.launch {
            _updateState.value = SettingsUpdateState.Checking
            _updateState.value = when (val res = repo.checkForUpdates(forceManual = true)) {
                is UpdateCheckResult.Available -> SettingsUpdateState.Available(res.release)
                is UpdateCheckResult.Skipped -> SettingsUpdateState.Available(res.release)
                is UpdateCheckResult.UpToDate -> SettingsUpdateState.UpToDate(res.currentVersion)
                is UpdateCheckResult.Failed -> SettingsUpdateState.Error(res.message)
            }
        }
    }

    fun dismissManualUpdateDialog() {
        updateRepository?.resetDownloadState()
        _updateState.value = SettingsUpdateState.Idle
    }

    fun skipUpdateTag(tagName: String) {
        val repo = updateRepository ?: return
        viewModelScope.launch {
            repo.skipVersion(tagName)
        }
        repo.resetDownloadState()
        _updateState.value = SettingsUpdateState.Idle
    }

    fun acknowledgeUpdateNotice() {
        if (_updateState.value is SettingsUpdateState.UpToDate || _updateState.value is SettingsUpdateState.Error) {
            _updateState.value = SettingsUpdateState.Idle
        }
    }

    private suspend fun refreshStatusNow() {
        runCatching {
            val current = _status.value
            val isServiceEnabled = systemRepository.isAccessibilityEnabled()
            val hasNotificationAccess = systemRepository.hasNotificationAccess()
            val installSource = runCatching { RestrictedSettingsHelper.detectInstallSource(context) }
                .getOrDefault(com.maxai.jarvis.util.InstallSourceKind.SIDELOAD_OR_PACKAGE_INSTALLER)
            val next = SystemStatus(
                isServiceEnabled = isServiceEnabled,
                hasNotificationAccess = hasNotificationAccess,
                hasMicrophonePermission = systemRepository.hasMicrophonePermission(),
                hasOverlayPermission = systemRepository.hasOverlayPermission(),
                hasWriteSettings = systemRepository.hasWriteSettingsPermission(),
                isIgnoringBatteryOptimizations = systemRepository.isIgnoringBatteryOptimizations(),
                isWakeWordEnabled = preferenceManager.isWakeWordEnabled.first(),
                isDynamicColorEnabled = preferenceManager.isDynamicColorEnabled.first(),
                themeMode = MaxThemeMode.fromStorage(preferenceManager.themeMode.first()),
                showRestrictedSettingsHelp = RestrictedSettingsHelper.shouldShowRestrictedSettingsHelp(
                    supportsDirectRestrictedSettingsGuide = distributionPolicy.supportsDirectRestrictedSettingsGuide,
                    installSourceKind = installSource,
                    isAccessibilityEnabled = isServiceEnabled,
                    hasNotificationAccess = hasNotificationAccess
                )
            )
            if (current != next) {
                _status.value = next
            }
        }
    }
}
