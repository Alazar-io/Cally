package com.callscope.app.presentation.m1

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.DeviceInstallDiagnostics
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.SyncStatusSnapshot
import com.callscope.app.domain.repository.CallArchiveRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CallArchiveUiState(
    val permissionState: CallLogPermissionState = CallLogPermissionState.NOT_REQUESTED,
    val diagnostics: DeviceInstallDiagnostics? = null,
    val isImporting: Boolean = false,
    val maskNumbers: Boolean = true,
    val totalArchivedCount: Int = 0,
    val archivedRecords: List<ArchivedCallRecord> = emptyList(),
    val syncStatus: SyncStatusSnapshot? = null,
    val lastRunSummary: String? = null,
    val errorMessage: String? = null,
)

private data class ControlState(
    val permissionState: CallLogPermissionState = CallLogPermissionState.NOT_REQUESTED,
    val diagnostics: DeviceInstallDiagnostics? = null,
    val isImporting: Boolean = false,
    val maskNumbers: Boolean = true,
    val lastRunSummary: String? = null,
    val errorMessage: String? = null,
)

class CallArchiveViewModel(
    private val repository: CallArchiveRepository,
) : ViewModel() {

    private val controlState = MutableStateFlow(ControlState())
    private var autoImportTriggered = false

    val uiState: StateFlow<CallArchiveUiState> = combine(
        controlState,
        repository.observeTotalArchivedCount(),
        repository.observeRecentCalls(CallArchiveRepository.DEFAULT_OBSERVE_LIMIT),
        repository.observeSyncStatus(),
    ) { control, totalCount, records, syncStatus ->
        CallArchiveUiState(
            permissionState = control.permissionState,
            diagnostics = control.diagnostics,
            isImporting = control.isImporting,
            maskNumbers = control.maskNumbers,
            totalArchivedCount = totalCount,
            archivedRecords = records,
            syncStatus = syncStatus,
            lastRunSummary = control.lastRunSummary,
            errorMessage = control.errorMessage,
        )
    }.stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5_000L),
        initialValue = CallArchiveUiState(),
    )

    fun updateEnvironmentAndPermission(
        permissionState: CallLogPermissionState,
        diagnostics: DeviceInstallDiagnostics,
    ) {
        val previous = controlState.value.permissionState
        controlState.update {
            it.copy(
                permissionState = permissionState,
                diagnostics = diagnostics,
                errorMessage = if (permissionState != CallLogPermissionState.GRANTED) null else it.errorMessage,
            )
        }
        if (permissionState == CallLogPermissionState.GRANTED &&
            (previous != CallLogPermissionState.GRANTED || !autoImportTriggered)
        ) {
            autoImportTriggered = true
            if (uiState.value.totalArchivedCount == 0 && uiState.value.syncStatus?.lastSuccessfulSyncEpochMs == null) {
                importCallHistory()
            }
        }
    }

    fun toggleMaskNumbers(masked: Boolean) {
        controlState.update { it.copy(maskNumbers = masked) }
    }

    fun importCallHistory() {
        if (controlState.value.isImporting) return
        if (controlState.value.permissionState != CallLogPermissionState.GRANTED) {
            controlState.update {
                it.copy(errorMessage = "READ_CALL_LOG permission is required to import new records.")
            }
            return
        }

        viewModelScope.launch {
            controlState.update { it.copy(isImporting = true, errorMessage = null) }
            when (val result = repository.importAllAvailable()) {
                is ImportResult.Success -> {
                    val summary = "Processed ${result.totalProcessed} in ${result.batchesProcessed} batch(es): " +
                        "${result.inserted} inserted, ${result.updated} updated, ${result.unchanged} unchanged."
                    controlState.update {
                        it.copy(
                            isImporting = false,
                            lastRunSummary = summary,
                            errorMessage = null,
                        )
                    }
                }

                ImportResult.PermissionMissing -> {
                    controlState.update {
                        it.copy(
                            permissionState = CallLogPermissionState.DENIED_CAN_RETRY,
                            isImporting = false,
                            errorMessage = "READ_CALL_LOG permission is not currently granted.",
                        )
                    }
                }

                is ImportResult.Error -> {
                    controlState.update {
                        it.copy(
                            isImporting = false,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    class Factory(
        private val repository: CallArchiveRepository,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(CallArchiveViewModel::class.java)) {
                "Unsupported ViewModel class: ${modelClass.name}"
            }
            return CallArchiveViewModel(repository) as T
        }
    }
}
