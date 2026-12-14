package com.callscope.app.presentation.m0

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.DeviceInstallDiagnostics
import com.callscope.app.data.platform.calllog.CallLogMetadataSummary
import com.callscope.app.data.platform.calllog.CallLogReader
import com.callscope.app.data.platform.calllog.CallLogSampleRecord
import com.callscope.app.data.platform.calllog.CallLogSampleResult
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CallLogProofUiState(
    val permissionState: CallLogPermissionState = CallLogPermissionState.NOT_REQUESTED,
    val diagnostics: DeviceInstallDiagnostics? = null,
    val isLoading: Boolean = false,
    val records: List<CallLogSampleRecord> = emptyList(),
    val metadataSummary: CallLogMetadataSummary? = null,
    val errorMessage: String? = null,
    val hasLoadedOnce: Boolean = false,
)

class CallLogProofViewModel(
    private val callLogReader: CallLogReader,
) : ViewModel() {

    private val _uiState = MutableStateFlow(CallLogProofUiState())
    val uiState: StateFlow<CallLogProofUiState> = _uiState.asStateFlow()

    fun updateEnvironmentAndPermission(
        permissionState: CallLogPermissionState,
        diagnostics: DeviceInstallDiagnostics,
    ) {
        val previousState = _uiState.value.permissionState
        _uiState.update { current ->
            if (permissionState == CallLogPermissionState.GRANTED) {
                current.copy(
                    permissionState = permissionState,
                    diagnostics = diagnostics,
                )
            } else {
                current.copy(
                    permissionState = permissionState,
                    diagnostics = diagnostics,
                    isLoading = false,
                    records = emptyList(),
                    metadataSummary = null,
                    errorMessage = null,
                    hasLoadedOnce = false,
                )
            }
        }

        if (permissionState == CallLogPermissionState.GRANTED &&
            (previousState != CallLogPermissionState.GRANTED || !_uiState.value.hasLoadedOnce)
        ) {
            refreshSample()
        }
    }

    fun refreshSample() {
        if (_uiState.value.permissionState != CallLogPermissionState.GRANTED) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    records = emptyList(),
                    metadataSummary = null,
                    errorMessage = null,
                )
            }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isLoading = true, errorMessage = null) }
            when (val result = callLogReader.readSample()) {
                is CallLogSampleResult.Success -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            records = result.records,
                            metadataSummary = result.summary,
                            errorMessage = null,
                            hasLoadedOnce = true,
                        )
                    }
                }

                CallLogSampleResult.PermissionMissing -> {
                    _uiState.update {
                        it.copy(
                            permissionState = CallLogPermissionState.DENIED_CAN_RETRY,
                            isLoading = false,
                            records = emptyList(),
                            metadataSummary = null,
                            errorMessage = "READ_CALL_LOG permission is not currently granted.",
                            hasLoadedOnce = false,
                        )
                    }
                }

                is CallLogSampleResult.Error -> {
                    _uiState.update {
                        it.copy(
                            isLoading = false,
                            errorMessage = result.message,
                            hasLoadedOnce = true,
                        )
                    }
                }
            }
        }
    }

    class Factory(
        private val callLogReader: CallLogReader,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(CallLogProofViewModel::class.java)) {
                "Unsupported ViewModel class: ${modelClass.name}"
            }
            return CallLogProofViewModel(callLogReader) as T
        }
    }
}
