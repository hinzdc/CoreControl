package com.sargaverse.corecontrol.presentation.settings

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.sargaverse.corecontrol.domain.model.RootStatus
import com.sargaverse.corecontrol.data.update.GitHubUpdateRepository
import com.sargaverse.corecontrol.domain.model.AppUpdate
import com.sargaverse.corecontrol.domain.repository.SettingsRepository
import com.sargaverse.corecontrol.domain.repository.UpdateRepository
import com.sargaverse.corecontrol.domain.usecase.CheckRootUseCase
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SettingsUiState(
    val refreshIntervalMs: Long = 2000L,
    val confirmBulkActions: Boolean = true,
    val confirmIndividualAction: Boolean = false,
    val restoreOnBoot: Boolean = true,
    val bootRestoreDelayMs: Long = 60_000L,
    val rootStatus: RootStatus = RootStatus.Checking,
    val checkForUpdates: Boolean = true,
    val isCheckingForUpdate: Boolean = false,
    val availableUpdate: AppUpdate? = null,
    val updateCheckMessage: String? = null
)

class SettingsViewModel(
    private val settingsRepository: SettingsRepository,
    private val checkRootUseCase: CheckRootUseCase,
    private val updateRepository: UpdateRepository,
    private val currentVersion: String
) : ViewModel() {

    private val _uiState = MutableStateFlow(SettingsUiState())
    val uiState: StateFlow<SettingsUiState> = _uiState.asStateFlow()

    init {
        loadSettings()
        checkRoot()
    }

    private fun loadSettings() {
        viewModelScope.launch {
            settingsRepository.refreshIntervalMs.collect { interval ->
                _uiState.update { it.copy(refreshIntervalMs = interval) }
            }
        }
        viewModelScope.launch {
            settingsRepository.confirmBulkActions.collect { confirm ->
                _uiState.update { it.copy(confirmBulkActions = confirm) }
            }
        }
        viewModelScope.launch {
            settingsRepository.confirmIndividualAction.collect { confirm ->
                _uiState.update { it.copy(confirmIndividualAction = confirm) }
            }
        }
        viewModelScope.launch {
            settingsRepository.restoreOnBoot.collect { restore ->
                _uiState.update { it.copy(restoreOnBoot = restore) }
            }
        }
        viewModelScope.launch {
            settingsRepository.bootRestoreDelayMs.collect { delayMs ->
                _uiState.update { it.copy(bootRestoreDelayMs = delayMs) }
            }
        }
        viewModelScope.launch {
            settingsRepository.checkForUpdates.collect { enabled ->
                _uiState.update { it.copy(checkForUpdates = enabled) }
            }
        }
    }

    fun checkRoot() {
        viewModelScope.launch {
            _uiState.update { it.copy(rootStatus = RootStatus.Checking) }
            val status = checkRootUseCase()
            _uiState.update { it.copy(rootStatus = status) }
        }
    }

    fun setRefreshInterval(interval: Long) {
        viewModelScope.launch {
            settingsRepository.setRefreshIntervalMs(interval)
        }
    }

    fun setConfirmBulkActions(confirm: Boolean) {
        viewModelScope.launch {
            settingsRepository.setConfirmBulkActions(confirm)
        }
    }

    fun setConfirmIndividualAction(confirm: Boolean) {
        viewModelScope.launch {
            settingsRepository.setConfirmIndividualAction(confirm)
        }
    }

    fun setRestoreOnBoot(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setRestoreOnBoot(enabled)
        }
    }

    fun setBootRestoreDelay(delayMs: Long) {
        viewModelScope.launch {
            settingsRepository.setBootRestoreDelayMs(delayMs)
        }
    }

    fun setCheckForUpdates(enabled: Boolean) {
        viewModelScope.launch {
            settingsRepository.setCheckForUpdates(enabled)
        }
    }

    /** Manual update check from Settings; always reports a result. */
    fun checkForUpdateNow() {
        if (_uiState.value.isCheckingForUpdate) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(isCheckingForUpdate = true, updateCheckMessage = null)
            }
            val result = updateRepository.checkForUpdate(currentVersion)
            settingsRepository.setLastUpdateCheckMs(
                GitHubUpdateRepository.lastCheckTimestampFor(
                    System.currentTimeMillis(), result.isSuccess
                )
            )
            val update = result.getOrNull()
            _uiState.update {
                it.copy(
                    isCheckingForUpdate = false,
                    availableUpdate = update,
                    updateCheckMessage = when {
                        result.isFailure ->
                            "Could not check for updates. Check your connection and try again."
                        update != null ->
                            "Version ${update.version} is available."
                        else ->
                            "You are on the latest version (v$currentVersion)."
                    }
                )
            }
        }
    }

    class Factory(
        private val settingsRepository: SettingsRepository,
        private val checkRootUseCase: CheckRootUseCase,
        private val updateRepository: UpdateRepository,
        private val currentVersion: String
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            return SettingsViewModel(
                settingsRepository,
                checkRootUseCase,
                updateRepository,
                currentVersion
            ) as T
        }
    }
}
