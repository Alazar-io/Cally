package com.callscope.app.presentation.m1

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.DeviceInstallDiagnostics
import com.callscope.app.data.sync.SyncScheduler
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.CallAnalyticsEngine
import com.callscope.app.domain.analytics.CallAnalyticsSnapshot
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.BackgroundScheduleState
import com.callscope.app.domain.model.BackgroundSyncScheduleInfo
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.ImportStatus
import com.callscope.app.domain.model.SyncMode
import com.callscope.app.domain.model.SyncStatusSnapshot
import com.callscope.app.domain.model.SyncTrigger
import com.callscope.app.domain.repository.CallArchiveRepository
import com.callscope.app.presentation.theme.ThemeMode
import com.callscope.app.presentation.theme.ThemePreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class CallArchiveUiState(
    val permissionState: CallLogPermissionState = CallLogPermissionState.NOT_REQUESTED,
    val diagnostics: DeviceInstallDiagnostics? = null,
    val isSyncing: Boolean = false,
    val activeTrigger: SyncTrigger? = null,
    val maskNumbers: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val selectedPeriod: AnalyticsPeriod = AnalyticsPeriod.THIRTY_DAYS,
    val totalArchivedCount: Int = 0,
    val archivedRecords: List<ArchivedCallRecord> = emptyList(),
    val analytics: CallAnalyticsSnapshot? = null,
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
    val selectedPeriod: AnalyticsPeriod = AnalyticsPeriod.THIRTY_DAYS,
    val lastRunSummary: String? = null,
    val errorMessage: String? = null,
)

private data class RepoObservedState(
    val allRecords: List<ArchivedCallRecord>,
    val syncStatus: SyncStatusSnapshot?,
)

class CallArchiveViewModel(
    private val repository: CallArchiveRepository,
    private val syncScheduler: SyncScheduler,
    private val themePreferences: ThemePreferences,
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
    private val foregroundCooldownMs: Long = DEFAULT_FOREGROUND_COOLDOWN_MS,
    computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val controlState = MutableStateFlow(ControlState())
    private var lastForegroundSyncAttemptMs: Long = Long.MIN_VALUE

    private val repoObservedState = combine(
        repository.observeAllCalls(),
        repository.observeSyncStatus(),
    ) { allRecords, syncStatus ->
        RepoObservedState(allRecords = allRecords, syncStatus = syncStatus)
    }

    val uiState: StateFlow<CallArchiveUiState> = combine(
        controlState,
        repoObservedState,
        syncScheduler.observeBackgroundScheduleInfo(),
        themePreferences.themeMode,
    ) { control, observed, scheduleInfo, themeMode ->
        val dbInProgress = observed.syncStatus?.lastImportStatus == ImportStatus.IN_PROGRESS
        val analytics = if (observed.allRecords.isNotEmpty()) {
            CallAnalyticsEngine.compute(
                records = observed.allRecords,
                period = control.selectedPeriod,
                nowEpochMs = clockEpochMs(),
                maskNumbersForTopList = control.maskNumbers,
            )
        } else {
            null
        }
        CallArchiveUiState(
            permissionState = control.permissionState,
            diagnostics = control.diagnostics,
            isSyncing = control.isSyncing || dbInProgress,
            activeTrigger = control.activeTrigger ?: observed.syncStatus?.takeIf { dbInProgress }?.lastSyncTrigger,
            maskNumbers = control.maskNumbers,
            themeMode = themeMode,
            selectedPeriod = control.selectedPeriod,
            totalArchivedCount = observed.allRecords.size,
            archivedRecords = observed.allRecords,
            analytics = analytics,
            syncStatus = observed.syncStatus,
            backgroundSchedule = scheduleInfo,
            lastRunSummary = control.lastRunSummary,
            errorMessage = control.errorMessage,
        )
    }
        .flowOn(computationDispatcher)
        .stateIn(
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

    fun setThemeMode(mode: ThemeMode) {
        themePreferences.setThemeMode(mode)
    }

    fun selectAnalyticsPeriod(period: AnalyticsPeriod) {
        controlState.update { it.copy(selectedPeriod = period) }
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
        private val themePreferences: ThemePreferences,
    ) : ViewModelProvider.Factory {
        @Suppress("UNCHECKED_CAST")
        override fun <T : ViewModel> create(modelClass: Class<T>): T {
            require(modelClass.isAssignableFrom(CallArchiveViewModel::class.java)) {
                "Unsupported ViewModel class: ${modelClass.name}"
            }
            return CallArchiveViewModel(
                repository = repository,
                syncScheduler = syncScheduler,
                themePreferences = themePreferences,
            ) as T
        }
    }

    companion object {
        const val DEFAULT_FOREGROUND_COOLDOWN_MS = 30_000L
    }
}
