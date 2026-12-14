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
import com.callscope.app.domain.contacts.ContactAnalyticsEngine
import com.callscope.app.domain.contacts.ContactProfileSummary
import com.callscope.app.domain.contacts.ContactSortOption
import com.callscope.app.domain.history.HistoryCallTypeFilter
import com.callscope.app.domain.history.HistoryDateFilter
import com.callscope.app.domain.history.HistoryFilterEngine
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.BackgroundScheduleState
import com.callscope.app.domain.model.BackgroundSyncScheduleInfo
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.ImportStatus
import com.callscope.app.domain.model.SyncMode
import com.callscope.app.domain.model.SyncStatusSnapshot
import com.callscope.app.domain.model.SyncTrigger
import com.callscope.app.domain.repository.CallArchiveRepository
import com.callscope.app.domain.repository.ContactDirectorySnapshot
import com.callscope.app.domain.repository.ContactsRepository
import com.callscope.app.domain.repository.ContactsSyncResult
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
    val contactsPermissionGranted: Boolean = false,
    val diagnostics: DeviceInstallDiagnostics? = null,
    val isSyncing: Boolean = false,
    val isRefreshingContacts: Boolean = false,
    val activeTrigger: SyncTrigger? = null,
    val maskNumbers: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val selectedPeriod: AnalyticsPeriod = AnalyticsPeriod.THIRTY_DAYS,
    val historyQuery: String = "",
    val historyTypeFilter: HistoryCallTypeFilter = HistoryCallTypeFilter.ALL,
    val historyDateFilter: HistoryDateFilter = HistoryDateFilter.ALL_TIME,
    val contactsQuery: String = "",
    val contactsSortOption: ContactSortOption = ContactSortOption.MOST_CALLS,
    val selectedContactKey: String? = null,
    val totalArchivedCount: Int = 0,
    val archivedRecords: List<ArchivedCallRecord> = emptyList(),
    val filteredHistoryRecords: List<ArchivedCallRecord> = emptyList(),
    val contactProfiles: List<ContactProfileSummary> = emptyList(),
    val selectedContactProfile: ContactProfileSummary? = null,
    val contactDirectory: ContactDirectorySnapshot = ContactDirectorySnapshot(),
    val analytics: CallAnalyticsSnapshot? = null,
    val syncStatus: SyncStatusSnapshot? = null,
    val backgroundSchedule: BackgroundSyncScheduleInfo = BackgroundSyncScheduleInfo(
        state = BackgroundScheduleState.NOT_SCHEDULED,
    ),
    val lastRunSummary: String? = null,
    val contactsErrorMessage: String? = null,
    val errorMessage: String? = null,
)

private data class ControlState(
    val permissionState: CallLogPermissionState = CallLogPermissionState.NOT_REQUESTED,
    val contactsPermissionGranted: Boolean = false,
    val diagnostics: DeviceInstallDiagnostics? = null,
    val isSyncing: Boolean = false,
    val isRefreshingContacts: Boolean = false,
    val activeTrigger: SyncTrigger? = null,
    val maskNumbers: Boolean = true,
    val selectedPeriod: AnalyticsPeriod = AnalyticsPeriod.THIRTY_DAYS,
    val historyQuery: String = "",
    val historyTypeFilter: HistoryCallTypeFilter = HistoryCallTypeFilter.ALL,
    val historyDateFilter: HistoryDateFilter = HistoryDateFilter.ALL_TIME,
    val contactsQuery: String = "",
    val contactsSortOption: ContactSortOption = ContactSortOption.MOST_CALLS,
    val selectedContactKey: String? = null,
    val lastRunSummary: String? = null,
    val contactsErrorMessage: String? = null,
    val errorMessage: String? = null,
)

private data class RepoObservedState(
    val allRecords: List<ArchivedCallRecord>,
    val syncStatus: SyncStatusSnapshot?,
    val directory: ContactDirectorySnapshot,
)

class CallArchiveViewModel(
    private val repository: CallArchiveRepository,
    private val contactsRepository: ContactsRepository,
    private val syncScheduler: SyncScheduler,
    private val themePreferences: ThemePreferences,
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
    private val foregroundCooldownMs: Long = DEFAULT_FOREGROUND_COOLDOWN_MS,
    computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val controlState = MutableStateFlow(ControlState())
    private var lastForegroundSyncAttemptMs: Long = Long.MIN_VALUE
    private var hasRefreshedContactsThisSession = false

    private val repoObservedState = combine(
        repository.observeAllCalls(),
        repository.observeSyncStatus(),
        contactsRepository.observeDirectory(),
    ) { allRecords, syncStatus, directory ->
        RepoObservedState(
            allRecords = allRecords,
            syncStatus = syncStatus,
            directory = directory,
        )
    }

    val uiState: StateFlow<CallArchiveUiState> = combine(
        controlState,
        repoObservedState,
        syncScheduler.observeBackgroundScheduleInfo(),
        themePreferences.themeMode,
    ) { control, observed, scheduleInfo, themeMode ->
        val now = clockEpochMs()
        val dbInProgress = observed.syncStatus?.lastImportStatus == ImportStatus.IN_PROGRESS
        val directory = observed.directory

        val resolvedRecords = if (directory.lookupKeyByNumberKey.isEmpty()) {
            observed.allRecords
        } else {
            observed.allRecords.map { record ->
                val identity = ContactAnalyticsEngine.resolveContactIdentity(
                    record = record,
                    directory = directory,
                    maskNumbers = control.maskNumbers,
                )
                if (identity.hasContactName && identity.displayName != record.cachedName) {
                    record.copy(cachedName = identity.displayName)
                } else {
                    record
                }
            }
        }

        val analytics = if (resolvedRecords.isNotEmpty()) {
            CallAnalyticsEngine.compute(
                records = resolvedRecords,
                period = control.selectedPeriod,
                nowEpochMs = now,
                maskNumbersForTopList = control.maskNumbers,
                contactKeySelector = { rec ->
                    ContactAnalyticsEngine.resolveContactIdentity(rec, directory, control.maskNumbers)
                },
            )
        } else {
            null
        }

        val filteredHistory = HistoryFilterEngine.filter(
            records = resolvedRecords,
            query = control.historyQuery,
            typeFilter = control.historyTypeFilter,
            dateFilter = control.historyDateFilter,
            directory = directory,
            nowEpochMs = now,
        )

        val allProfiles = if (resolvedRecords.isNotEmpty()) {
            ContactAnalyticsEngine.buildProfiles(
                records = resolvedRecords,
                directory = directory,
                maskNumbers = control.maskNumbers,
                query = "",
                sortOption = control.contactsSortOption,
            )
        } else {
            emptyList()
        }

        val filteredProfiles = if (control.contactsQuery.isBlank()) {
            allProfiles
        } else {
            ContactAnalyticsEngine.buildProfiles(
                records = resolvedRecords,
                directory = directory,
                maskNumbers = control.maskNumbers,
                query = control.contactsQuery,
                sortOption = control.contactsSortOption,
            )
        }

        val selectedProfile = control.selectedContactKey?.let { key ->
            allProfiles.firstOrNull { it.contactKey == key }
        }

        CallArchiveUiState(
            permissionState = control.permissionState,
            contactsPermissionGranted = control.contactsPermissionGranted,
            diagnostics = control.diagnostics,
            isSyncing = control.isSyncing || dbInProgress,
            isRefreshingContacts = control.isRefreshingContacts,
            activeTrigger = control.activeTrigger ?: observed.syncStatus?.takeIf { dbInProgress }?.lastSyncTrigger,
            maskNumbers = control.maskNumbers,
            themeMode = themeMode,
            selectedPeriod = control.selectedPeriod,
            historyQuery = control.historyQuery,
            historyTypeFilter = control.historyTypeFilter,
            historyDateFilter = control.historyDateFilter,
            contactsQuery = control.contactsQuery,
            contactsSortOption = control.contactsSortOption,
            selectedContactKey = control.selectedContactKey,
            totalArchivedCount = resolvedRecords.size,
            archivedRecords = resolvedRecords,
            filteredHistoryRecords = filteredHistory,
            contactProfiles = filteredProfiles,
            selectedContactProfile = selectedProfile,
            contactDirectory = directory,
            analytics = analytics,
            syncStatus = observed.syncStatus,
            backgroundSchedule = scheduleInfo,
            lastRunSummary = control.lastRunSummary,
            contactsErrorMessage = control.contactsErrorMessage,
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
        contactsPermissionGranted: Boolean = controlState.value.contactsPermissionGranted,
        diagnostics: DeviceInstallDiagnostics,
    ) {
        val previousCallLog = controlState.value.permissionState
        val previousContacts = controlState.value.contactsPermissionGranted
        controlState.update {
            it.copy(
                permissionState = permissionState,
                contactsPermissionGranted = contactsPermissionGranted,
                diagnostics = diagnostics,
                errorMessage = if (permissionState != CallLogPermissionState.GRANTED) null else it.errorMessage,
            )
        }

        if (permissionState == CallLogPermissionState.GRANTED) {
            syncScheduler.ensurePeriodicSyncScheduled()
            val now = clockEpochMs()
            val transitionedToGranted = previousCallLog != CallLogPermissionState.GRANTED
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

        if (contactsPermissionGranted && (!previousContacts || !hasRefreshedContactsThisSession)) {
            hasRefreshedContactsThisSession = true
            refreshContactsDirectory()
        } else if (!contactsPermissionGranted) {
            hasRefreshedContactsThisSession = false
        }
    }

    fun refreshContactsDirectory() {
        if (!controlState.value.contactsPermissionGranted || controlState.value.isRefreshingContacts) return
        viewModelScope.launch {
            controlState.update { it.copy(isRefreshingContacts = true, contactsErrorMessage = null) }
            when (val result = contactsRepository.refreshFromSystemContacts()) {
                is ContactsSyncResult.Success -> {
                    controlState.update { it.copy(isRefreshingContacts = false, contactsErrorMessage = null) }
                }

                ContactsSyncResult.PermissionMissing -> {
                    controlState.update {
                        it.copy(
                            contactsPermissionGranted = false,
                            isRefreshingContacts = false,
                        )
                    }
                }

                is ContactsSyncResult.Error -> {
                    controlState.update {
                        it.copy(
                            isRefreshingContacts = false,
                            contactsErrorMessage = result.message,
                        )
                    }
                }
            }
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

    fun updateHistoryQuery(query: String) {
        controlState.update { it.copy(historyQuery = query) }
    }

    fun selectHistoryTypeFilter(filter: HistoryCallTypeFilter) {
        controlState.update { it.copy(historyTypeFilter = filter) }
    }

    fun selectHistoryDateFilter(filter: HistoryDateFilter) {
        controlState.update { it.copy(historyDateFilter = filter) }
    }

    fun updateContactsQuery(query: String) {
        controlState.update { it.copy(contactsQuery = query) }
    }

    fun selectContactsSortOption(option: ContactSortOption) {
        controlState.update { it.copy(contactsSortOption = option) }
    }

    fun selectContactProfile(contactKey: String?) {
        controlState.update { it.copy(selectedContactKey = contactKey) }
    }

    fun openContactForRecord(record: ArchivedCallRecord) {
        val state = uiState.value
        val identity = ContactAnalyticsEngine.resolveContactIdentity(
            record = record,
            directory = state.contactDirectory,
            maskNumbers = state.maskNumbers,
        )
        controlState.update { it.copy(selectedContactKey = identity.key) }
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
        private val contactsRepository: ContactsRepository,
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
                contactsRepository = contactsRepository,
                syncScheduler = syncScheduler,
                themePreferences = themePreferences,
            ) as T
        }
    }

    companion object {
        const val DEFAULT_FOREGROUND_COOLDOWN_MS = 30_000L
    }
}
