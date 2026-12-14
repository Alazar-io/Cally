package com.callscope.app.presentation.m1

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.DeviceInstallDiagnostics
import com.callscope.app.data.sync.SyncScheduler
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.BackgroundSyncScheduleInfo
import com.callscope.app.domain.model.BackgroundScheduleState
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.SyncMode
import com.callscope.app.domain.model.SyncStatusSnapshot
import com.callscope.app.domain.model.SyncTrigger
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
    val isSyncing: Boolean = false,
    val activeTrigger: SyncTrigger? = null,
    val maskNumbers: Boolean = true,
    val totalArchivedCount: Int = 0,
    val archivedRecords: List<ArchivedCallRecord> = emptyList(),
    val syncStatus: SyncStatusSnapshot? = null,
    val backgroundSchedule: BackgroundSyncScheduleInfo = BackgroundSyncScheduleInfo(
        state = BackgroundScheduleState.NOT_SCHEDULED,
    ),
    val lastRunSummary: String? = null,
    val errorMessage: String? = null,
)

private data class ControlState(
    val permissionState: CallLogPermissionState = CallLogPermissionState.NOT_REQUESTED,
    val diagnostics: DeviceInstallDiagnostics? = null,
    val isSyncing: Boolean = false,
    val activeTrigger: SyncTrigger? = null,
    val maskNumbers: Boolean = true,
    val lastRunSummary: String? = null,
    val errorMessage: String? = null,
)

class CallArchiveViewModel(
    private val repository: CallArchiveRepository,
    private val syncScheduler: SyncScheduler,
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
    private val foregroundCooldownMs: Long = DEFAULT_FOREGROUND_COOLDOWN_MS,
) : ViewModel() {

    private val controlState = MutableStateFlow(ControlState())
    private var lastForegroundSyncAttemptMs: Long = Long.MIN_VALUE

    val uiState: StateFlow<CallArchiveUiState> = combine(
        controlState,
        repository.observeTotalArchivedCount(),
        repository.observeRecentCalls(CallArchiveRepository.DEFAULT_OBSERVE_LIMIT),
        repository.observeSyncStatus(),
        syncScheduler.observeBackgroundScheduleInfo(),
    ) { control, totalCount, records, syncStatus, scheduleInfo ->
        val dbInProgress = syncStatus?.lastImportStatus == com.callscope.app.domain.model.ImportStatus.IN_PROGRESS
        CallArchiveUiState(
            permissionState = control.permissionState,
            diagnostics = control.diagnostics,
            isSyncing = control.isSyncing || dbInProgress,
            activeTrigger = control.activeTrigger ?: syncStatus?.takeIf { dbInProgress }?.lastSyncTrigger,
            maskNumbers = control.maskNumbers,
            totalArchivedCount = totalCount,
            archivedRecords = records,
            syncStatus = syncStatus,
            backgroundSchedule = scheduleInfo,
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

        if (permissionState == CallLogPermissionState.GRANTED) {
            syncScheduler.ensurePeriodicSyncScheduled()
            val now = clockEpochMs()
            val transitionedToGranted = previous != CallLogPermissionState.GRANTED
            val cooldownElapsed = lastForegroundSyncAttemptMs == Long.MIN_VALUE ||
                (now - lastForegroundSyncAttemptMs) >= foregroundCooldownMs
            if (transitionedToGranted || cooldownElapsed) {
                lastForegroundSyncAttemptMs = now
                launchSync(
                    trigger = SyncTrigger.FOREGROUND_RESUME,
                    mode = SyncMode.INCREMENTAL,
                )
            }
        } else {
            lastForegroundSyncAttemptMs = Long.MIN_VALUE
            syncScheduler.cancelPeriodicSync()
        }
    }

    fun toggleMaskNumbers(masked: Boolean) {
        controlState.update { it.copy(maskNumbers = masked) }
    }

    fun syncNow() {
        launchSync(trigger = SyncTrigger.MANUAL_INCREMENTAL, mode = SyncMode.INCREMENTAL)
    }

    fun fullRescan() {
        launchSync(trigger = SyncTrigger.MANUAL_FULL, mode = SyncMode.FULL)
    }

    fun onCallLogChangedInForeground() {
        if (controlState.value.permissionState != CallLogPermissionState.GRANTED) return
        launchSync(trigger = SyncTrigger.CONTENT_OBSERVER, mode = SyncMode.INCREMENTAL)
    }

    private fun launchSync(trigger: SyncTrigger, mode: SyncMode) {
        if (controlState.value.permissionState != CallLogPermissionState.GRANTED) {
            if (trigger == SyncTrigger.MANUAL_INCREMENTAL || trigger == SyncTrigger.MANUAL_FULL) {
                controlState.update {
                    it.copy(errorMessage = "READ_CALL_LOG permission is required to synchronize new records.")
                }
            }
            return
        }

        viewModelScope.launch {
            if (!controlState.value.isSyncing) {
                controlState.update {
                    it.copy(
                        isSyncing = true,
                        activeTrigger = trigger,
                        errorMessage = null,
                    )
                }
            }

            when (val result = repository.sync(trigger = trigger, mode = mode)) {
                is ImportResult.Success -> {
                    val modeTag = if (result.modeUsed == SyncMode.FULL) "full" else "incremental"
                    val summary = "${trigger.label} ($modeTag): ${result.totalProcessed} processed in ${result.batchesProcessed} batch(es) " +
                        "(${result.inserted} inserted, ${result.updated} updated, ${result.unchanged} unchanged)."
                    controlState.update {
                        it.copy(
                            isSyncing = false,
                            activeTrigger = null,
                            lastRunSummary = summary,
                            errorMessage = null,
                        )
                    }
                }

                ImportResult.AlreadyInProgress -> {
                    // Coalesced by CallArchiveRepository; clear local flag so UI relies on syncStatus flow.
                    controlState.update {
                        it.copy(
                            isSyncing = false,
                            activeTrigger = null,
                        )
                    }
                }

                ImportResult.PermissionMissing -> {
                    syncScheduler.cancelPeriodicSync()
                    controlState.update {
                        it.copy(
                            permissionState = CallLogPermissionState.DENIED_CAN_RETRY,
                            isSyncing = false,
                            activeTrigger = null,
                            errorMessage = "READ_CALL_LOG permission is not currently granted.",
                        )
                    }
                }

                is ImportResult.Error -> {
                    controlState.update {
                        it.copy(
                            isSyncing = false,
                            activeTrigger = null,
                            errorMessage = result.message,
                        )
                    }
                }
            }
        }
    }

    class Factory(
        private val repository: CallArchiveRepository,
        private val syncScheduler: SyncScheduler,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(CallArchiveViewModel::class.java)) {
                "Unsupported ViewModel class: ${modelClass.name}"
            }
            return CallArchiveViewModel(
                repository = repository,
                syncScheduler = syncScheduler,
            ) as T
        }
    }

    companion object {
        const val DEFAULT_FOREGROUND_COOLDOWN_MS = 30_000L
    }
}
