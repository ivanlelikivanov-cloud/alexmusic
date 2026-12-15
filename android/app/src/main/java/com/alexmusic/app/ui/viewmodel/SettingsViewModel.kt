package com.alexmusic.app.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.alexmusic.app.network.NetworkConfig
import com.alexmusic.app.network.NetworkDiagnosticsReport
import com.alexmusic.app.network.SmartRouter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val networkConfig: NetworkConfig,
    private val smartRouter: SmartRouter
) : ViewModel() {

    data class SettingsState(
        val isRunningDiagnostics: Boolean = false,
        val diagnosticsReport: NetworkDiagnosticsReport? = null,
        val dpiDetected: Boolean = false,
        val dpiEvidence: String = "",
        val enabledSources: Map<String, Boolean> = emptyMap(),
        val proxyEnabled: Boolean = false,
        val proxyHost: String = "",
        val proxyPort: Int = 0
    )

    private val _state = MutableStateFlow(SettingsState())
    val state: StateFlow<SettingsState> = _state.asStateFlow()

    init {
        _state.value = _state.value.copy(
            dpiDetected = networkConfig.dpiDiagnostics.isDpiDetected,
            dpiEvidence = networkConfig.dpiDiagnostics.evidence,
            enabledSources = mapOf(
                "Jamendo" to true,
                "SoundCloud" to true,
                "Audius" to true,
                "Deezer" to true,
                "Internet Archive" to true,
                "Radio Browser" to true,
                "SomaFM" to true
            )
        )
    }

    fun runDiagnostics() {
        viewModelScope.launch {
            _state.value = _state.value.copy(isRunningDiagnostics = true)
            try {
                val report = smartRouter.runDiagnostics()
                _state.value = _state.value.copy(
                    isRunningDiagnostics = false,
                    diagnosticsReport = report,
                    dpiDetected = report.dpiDetected,
                    dpiEvidence = report.dpiEvidence
                )
            } catch (e: Exception) {
                _state.value = _state.value.copy(isRunningDiagnostics = false)
            }
        }
    }

    fun toggleSource(sourceName: String, enabled: Boolean) {
        val current = _state.value.enabledSources.toMutableMap()
        current[sourceName] = enabled
        _state.value = _state.value.copy(enabledSources = current)
    }

    fun setProxy(enabled: Boolean, host: String, port: Int) {
        _state.value = _state.value.copy(
            proxyEnabled = enabled,
            proxyHost = host,
            proxyPort = port
        )
    }
}
