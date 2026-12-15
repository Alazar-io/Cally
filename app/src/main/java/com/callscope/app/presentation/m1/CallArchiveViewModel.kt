package com.callscope.app.presentation.m1

import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.DeviceInstallDiagnostics
import com.callscope.app.data.platform.backup.BackupFileStore
import com.callscope.app.data.platform.sim.SimAccountDataSource
import com.callscope.app.data.sync.SyncScheduler
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.CallAnalyticsEngine
import com.callscope.app.domain.analytics.CallAnalyticsSnapshot
import com.callscope.app.domain.analytics.CalendarPeriodMode
import com.callscope.app.domain.analytics.CallingCalendarEngine
import com.callscope.app.domain.analytics.CallingCalendarSnapshot
import com.callscope.app.domain.analytics.WeeklyReportSnapshot
import com.callscope.app.domain.backup.BackupCodec
import com.callscope.app.domain.backup.BackupDocument
import com.callscope.app.domain.backup.BackupParseResult
import com.callscope.app.domain.backup.RestoreMode
import com.callscope.app.domain.backup.RestoreResult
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
import com.callscope.app.domain.sim.OsSimAccountInfo
import com.callscope.app.domain.sim.SimInventory
import com.callscope.app.domain.sim.SimMetadataResolver
import com.callscope.app.presentation.theme.ThemeMode
import com.callscope.app.presentation.theme.ThemePreferences
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.util.Locale

data class CallArchiveUiState(
    val permissionState: CallLogPermissionState = CallLogPermissionState.NOT_REQUESTED,
    val contactsPermissionGranted: Boolean = false,
    val contactsPermissionState: CallLogPermissionState = CallLogPermissionState.NOT_REQUESTED,
    val phoneStatePermissionGranted: Boolean = false,
    val diagnostics: DeviceInstallDiagnostics? = null,
    val isSyncing: Boolean = false,
    val isRefreshingContacts: Boolean = false,
    val isBackupBusy: Boolean = false,
    val activeTrigger: SyncTrigger? = null,
    val maskNumbers: Boolean = true,
    val themeMode: ThemeMode = ThemeMode.SYSTEM,
    val selectedPeriod: AnalyticsPeriod = AnalyticsPeriod.THIRTY_DAYS,
    val calendarMode: CalendarPeriodMode = CalendarPeriodMode.MONTH,
    val calendarPeriodOffset: Int = 0,
    val calendarSnapshot: CallingCalendarSnapshot? = null,
    val historyQuery: String = "",
    val historyTypeFilter: HistoryCallTypeFilter = HistoryCallTypeFilter.ALL,
    val historyDateFilter: HistoryDateFilter = HistoryDateFilter.ALL_TIME,
    val historySimFilterAccountId: String? = null,
    val contactsQuery: String = "",
    val contactsSortOption: ContactSortOption = ContactSortOption.MOST_CALLS,
    val selectedContactKey: String? = null,
    val totalArchivedCount: Int = 0,
    val archivedRecords: List<ArchivedCallRecord> = emptyList(),
    val filteredHistoryRecords: List<ArchivedCallRecord> = emptyList(),
    val contactProfiles: List<ContactProfileSummary> = emptyList(),
    val selectedContactProfile: ContactProfileSummary? = null,
    val contactDirectory: ContactDirectorySnapshot = ContactDirectorySnapshot(),
    val simInventory: SimInventory = SimInventory(),
    val analytics: CallAnalyticsSnapshot? = null,
    val weeklyReports: List<WeeklyReportSnapshot> = emptyList(),
    val syncStatus: SyncStatusSnapshot? = null,
    val backgroundSchedule: BackgroundSyncScheduleInfo = BackgroundSyncScheduleInfo(
        state = BackgroundScheduleState.NOT_SCHEDULED,
    ),
    val pendingBackupDocument: BackupDocument? = null,
    val lastRunSummary: String? = null,
    val contactsErrorMessage: String? = null,
    val backupStatusMessage: String? = null,
    val backupErrorMessage: String? = null,
    val errorMessage: String? = null,
)

private data class SearchFilterState(
    val historyQuery: String = "",
    val historyTypeFilter: HistoryCallTypeFilter = HistoryCallTypeFilter.ALL,
    val historyDateFilter: HistoryDateFilter = HistoryDateFilter.ALL_TIME,
    val historySimFilterAccountId: String? = null,
    val contactsQuery: String = "",
    val contactsSortOption: ContactSortOption = ContactSortOption.MOST_CALLS,
)

private data class AnalyticsComputeParams(
    val maskNumbers: Boolean,
    val selectedPeriod: AnalyticsPeriod,
    val calendarMode: CalendarPeriodMode,
    val calendarPeriodOffset: Int,
    val osSimAccounts: Map<String, OsSimAccountInfo>,
)

private data class BaseComputedState(
    val observed: RepoObservedState,
    val resolvedRecords: List<ArchivedCallRecord>,
    val simInventory: SimInventory,
    val analytics: CallAnalyticsSnapshot?,
    val weeklyReports: List<WeeklyReportSnapshot>,
    val calendarSnapshot: CallingCalendarSnapshot?,
    val allProfiles: List<ContactProfileSummary>,
)

private data class ControlState(
    val permissionState: CallLogPermissionState = CallLogPermissionState.NOT_REQUESTED,
    val contactsPermissionGranted: Boolean = false,
    val contactsPermissionState: CallLogPermissionState = CallLogPermissionState.NOT_REQUESTED,
    val phoneStatePermissionGranted: Boolean = false,
    val diagnostics: DeviceInstallDiagnostics? = null,
    val isSyncing: Boolean = false,
    val isRefreshingContacts: Boolean = false,
    val isBackupBusy: Boolean = false,
    val activeTrigger: SyncTrigger? = null,
    val maskNumbers: Boolean = true,
    val selectedPeriod: AnalyticsPeriod = AnalyticsPeriod.THIRTY_DAYS,
    val calendarMode: CalendarPeriodMode = CalendarPeriodMode.MONTH,
    val calendarPeriodOffset: Int = 0,
    val selectedContactKey: String? = null,
    val osSimAccounts: Map<String, OsSimAccountInfo> = emptyMap(),
    val pendingBackupDocument: BackupDocument? = null,
    val lastRunSummary: String? = null,
    val contactsErrorMessage: String? = null,
    val backupStatusMessage: String? = null,
    val backupErrorMessage: String? = null,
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
    private val simAccountDataSource: SimAccountDataSource = NoOpSimAccountDataSource,
    private val backupFileStore: BackupFileStore = NoOpBackupFileStore,
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
    private val foregroundCooldownMs: Long = DEFAULT_FOREGROUND_COOLDOWN_MS,
    computationDispatcher: CoroutineDispatcher = Dispatchers.Default,
) : ViewModel() {

    private val controlState = MutableStateFlow(ControlState())
    private val searchFilterState = MutableStateFlow(SearchFilterState())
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

    private val analyticsParams = controlState
        .map { control ->
            AnalyticsComputeParams(
                maskNumbers = control.maskNumbers,
                selectedPeriod = control.selectedPeriod,
                calendarMode = control.calendarMode,
                calendarPeriodOffset = control.calendarPeriodOffset,
                osSimAccounts = control.osSimAccounts,
            )
        }
        .distinctUntilChanged()

    private val baseComputedState = combine(
        repoObservedState,
        analyticsParams,
    ) { observed, params ->
        val now = clockEpochMs()
        val directory = observed.directory

        val resolvedRecords = if (directory.lookupKeyByNumberKey.isEmpty()) {
            observed.allRecords
        } else {
            observed.allRecords.map { record ->
                val identity = ContactAnalyticsEngine.resolveContactIdentity(
                    record = record,
                    directory = directory,
                    maskNumbers = params.maskNumbers,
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
                period = params.selectedPeriod,
                nowEpochMs = now,
                maskNumbersForTopList = params.maskNumbers,
                contactKeySelector = { rec ->
                    ContactAnalyticsEngine.resolveContactIdentity(rec, directory, params.maskNumbers)
                },
            )
        } else {
            null
        }

        val weeklyReports = if (resolvedRecords.isNotEmpty()) {
            CallAnalyticsEngine.computeWeeklyReports(
                records = resolvedRecords,
                nowEpochMs = now,
                maskNumbersForTopList = params.maskNumbers,
                contactKeySelector = { rec ->
                    ContactAnalyticsEngine.resolveContactIdentity(rec, directory, params.maskNumbers)
                },
            )
        } else {
            emptyList()
        }

        val simInventory = SimMetadataResolver.resolve(
            records = resolvedRecords,
            osAccounts = params.osSimAccounts,
        )

        val allProfiles = if (resolvedRecords.isNotEmpty()) {
            ContactAnalyticsEngine.buildProfiles(
                records = resolvedRecords,
                directory = directory,
                maskNumbers = params.maskNumbers,
                query = "",
                sortOption = ContactSortOption.MOST_CALLS,
            )
        } else {
            emptyList()
        }

        val calendarSnapshot = if (resolvedRecords.isNotEmpty()) {
            CallingCalendarEngine.build(
                records = resolvedRecords,
                mode = params.calendarMode,
                periodOffset = params.calendarPeriodOffset,
                nowEpochMs = now,
            )
        } else {
            null
        }

        BaseComputedState(
            observed = observed,
            resolvedRecords = resolvedRecords,
            simInventory = simInventory,
            analytics = analytics,
            weeklyReports = weeklyReports,
            calendarSnapshot = calendarSnapshot,
            allProfiles = allProfiles,
        )
    }.flowOn(computationDispatcher)

    val uiState: StateFlow<CallArchiveUiState> = combine(
        combine(controlState, searchFilterState) { c, f -> c to f },
        baseComputedState,
        syncScheduler.observeBackgroundScheduleInfo(),
        themePreferences.themeMode,
    ) { (control, filters), base, scheduleInfo, themeMode ->
        val now = clockEpochMs()
        val observed = base.observed
        val dbInProgress = observed.syncStatus?.lastImportStatus == ImportStatus.IN_PROGRESS

        val effectiveSimFilter = filters.historySimFilterAccountId?.takeIf { accountId ->
            base.simInventory.labelsByAccountId.containsKey(accountId)
        }

        val filteredHistory = HistoryFilterEngine.filter(
            records = base.resolvedRecords,
            query = filters.historyQuery,
            typeFilter = filters.historyTypeFilter,
            dateFilter = filters.historyDateFilter,
            simFilterAccountId = effectiveSimFilter,
            directory = observed.directory,
            nowEpochMs = now,
        )

        val trimmedContactQuery = filters.contactsQuery.trim().lowercase(Locale.US)
        val filteredProfilesBase = if (trimmedContactQuery.isEmpty()) {
            base.allProfiles
        } else {
            base.allProfiles.filter { profile ->
                profile.displayName.lowercase(Locale.US).contains(trimmedContactQuery) ||
                    profile.calls.any { call ->
                        call.rawNumber.lowercase(Locale.US).contains(trimmedContactQuery) ||
                            (call.normalizedNumber?.lowercase(Locale.US)?.contains(trimmedContactQuery) == true)
                    }
            }
        }
        val sortedProfiles = when (filters.contactsSortOption) {
            ContactSortOption.MOST_CALLS -> filteredProfilesBase
            ContactSortOption.MOST_DURATION -> filteredProfilesBase.sortedByDescending { it.totalDurationSeconds }
            ContactSortOption.RECENT -> filteredProfilesBase.sortedByDescending { it.lastCallEpochMs }
        }

        val selectedProfile = control.selectedContactKey?.let { key ->
            base.allProfiles.firstOrNull { it.contactKey == key }
        }

        CallArchiveUiState(
            permissionState = control.permissionState,
            contactsPermissionGranted = control.contactsPermissionGranted,
            contactsPermissionState = if (control.contactsPermissionGranted) {
                CallLogPermissionState.GRANTED
            } else {
                control.contactsPermissionState
            },
            phoneStatePermissionGranted = control.phoneStatePermissionGranted,
            diagnostics = control.diagnostics,
            isSyncing = control.isSyncing || dbInProgress,
            isRefreshingContacts = control.isRefreshingContacts,
            isBackupBusy = control.isBackupBusy,
            activeTrigger = control.activeTrigger ?: observed.syncStatus?.takeIf { dbInProgress }?.lastSyncTrigger,
            maskNumbers = control.maskNumbers,
            themeMode = themeMode,
            selectedPeriod = control.selectedPeriod,
            calendarMode = control.calendarMode,
            calendarPeriodOffset = control.calendarPeriodOffset,
            calendarSnapshot = base.calendarSnapshot,
            historyQuery = filters.historyQuery,
            historyTypeFilter = filters.historyTypeFilter,
            historyDateFilter = filters.historyDateFilter,
            historySimFilterAccountId = effectiveSimFilter,
            contactsQuery = filters.contactsQuery,
            contactsSortOption = filters.contactsSortOption,
            selectedContactKey = control.selectedContactKey,
            totalArchivedCount = base.resolvedRecords.size,
            archivedRecords = base.resolvedRecords,
            filteredHistoryRecords = filteredHistory,
            contactProfiles = sortedProfiles,
            selectedContactProfile = selectedProfile,
            contactDirectory = observed.directory,
            simInventory = base.simInventory,
            analytics = base.analytics,
            weeklyReports = base.weeklyReports,
            syncStatus = observed.syncStatus,
            backgroundSchedule = scheduleInfo,
            pendingBackupDocument = control.pendingBackupDocument,
            lastRunSummary = control.lastRunSummary,
            contactsErrorMessage = control.contactsErrorMessage,
            backupStatusMessage = control.backupStatusMessage,
            backupErrorMessage = control.backupErrorMessage,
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
        contactsPermissionState: CallLogPermissionState = if (contactsPermissionGranted) {
            CallLogPermissionState.GRANTED
        } else {
            controlState.value.contactsPermissionState
        },
        phoneStatePermissionGranted: Boolean = controlState.value.phoneStatePermissionGranted,
        diagnostics: DeviceInstallDiagnostics,
    ) {
        val previousCallLog = controlState.value.permissionState
        val previousContacts = controlState.value.contactsPermissionGranted
        val previousPhoneState = controlState.value.phoneStatePermissionGranted
        controlState.update {
            it.copy(
                permissionState = permissionState,
                contactsPermissionGranted = contactsPermissionGranted,
                contactsPermissionState = contactsPermissionState,
                phoneStatePermissionGranted = phoneStatePermissionGranted,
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

        if (phoneStatePermissionGranted && (!previousPhoneState || controlState.value.osSimAccounts.isEmpty())) {
            refreshOsSimAccounts()
        } else if (!phoneStatePermissionGranted && controlState.value.osSimAccounts.isNotEmpty()) {
            controlState.update { it.copy(osSimAccounts = emptyMap()) }
        }
    }

    private fun refreshOsSimAccounts() {
        viewModelScope.launch {
            val osMap = try {
                simAccountDataSource.readAvailableOsSimAccounts()
            } catch (_: Throwable) {
                emptyMap()
            }
            controlState.update { it.copy(osSimAccounts = osMap) }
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

    fun selectCalendarMode(mode: CalendarPeriodMode) {
        controlState.update {
            if (it.calendarMode == mode) it else it.copy(calendarMode = mode, calendarPeriodOffset = 0)
        }
    }

    fun navigateCalendarPrevious() {
        controlState.update { it.copy(calendarPeriodOffset = it.calendarPeriodOffset - 1) }
    }

    fun navigateCalendarNext() {
        controlState.update {
            val next = (it.calendarPeriodOffset + 1).coerceAtMost(0)
            it.copy(calendarPeriodOffset = next)
        }
    }

    fun updateHistoryQuery(query: String) {
        searchFilterState.update { it.copy(historyQuery = query) }
    }

    fun selectHistoryTypeFilter(filter: HistoryCallTypeFilter) {
        searchFilterState.update { it.copy(historyTypeFilter = filter) }
    }

    fun selectHistoryDateFilter(filter: HistoryDateFilter) {
        searchFilterState.update { it.copy(historyDateFilter = filter) }
    }

    fun selectHistorySimFilter(accountId: String?) {
        searchFilterState.update { it.copy(historySimFilterAccountId = accountId) }
    }

    fun exportBackupToUri(uri: Uri) {
        if (controlState.value.isBackupBusy) return
        viewModelScope.launch {
            controlState.update {
                it.copy(
                    isBackupBusy = true,
                    backupStatusMessage = null,
                    backupErrorMessage = null,
                )
            }
            val result = runCatching {
                val doc = repository.exportArchiveSnapshot(clockEpochMs())
                val json = BackupCodec.encode(doc)
                backupFileStore.writeText(uri, json).getOrThrow()
                doc.recordCount
            }
            result.fold(
                onSuccess = { count ->
                    controlState.update {
                        it.copy(
                            isBackupBusy = false,
                            backupStatusMessage = "Exported $count call record(s) to local backup file.",
                            backupErrorMessage = null,
                        )
                    }
                },
                onFailure = { err ->
                    controlState.update {
                        it.copy(
                            isBackupBusy = false,
                            backupErrorMessage = err.message ?: "Failed to export backup file.",
                        )
                    }
                },
            )
        }
    }

    fun inspectBackupFromUri(uri: Uri) {
        if (controlState.value.isBackupBusy) return
        viewModelScope.launch {
            controlState.update {
                it.copy(
                    isBackupBusy = true,
                    backupStatusMessage = null,
                    backupErrorMessage = null,
                )
            }
            val readResult = backupFileStore.readText(uri)
            readResult.fold(
                onSuccess = { rawJson ->
                    when (val parsed = BackupCodec.decodeAndValidate(rawJson)) {
                        is BackupParseResult.Valid -> {
                            controlState.update {
                                it.copy(
                                    isBackupBusy = false,
                                    pendingBackupDocument = parsed.document,
                                    backupErrorMessage = null,
                                )
                            }
                        }

                        is BackupParseResult.UnsupportedVersion -> {
                            controlState.update {
                                it.copy(
                                    isBackupBusy = false,
                                    pendingBackupDocument = null,
                                    backupErrorMessage = "Unsupported backup format version v${parsed.version}. Update CALLY to restore this file.",
                                )
                            }
                        }

                        is BackupParseResult.Invalid -> {
                            controlState.update {
                                it.copy(
                                    isBackupBusy = false,
                                    pendingBackupDocument = null,
                                    backupErrorMessage = parsed.reason,
                                )
                            }
                        }
                    }
                },
                onFailure = { err ->
                    controlState.update {
                        it.copy(
                            isBackupBusy = false,
                            backupErrorMessage = err.message ?: "Unable to read selected backup file.",
                        )
                    }
                },
            )
        }
    }

    fun dismissPendingBackup() {
        controlState.update { it.copy(pendingBackupDocument = null) }
    }

    fun confirmRestore(mode: RestoreMode) {
        val doc = controlState.value.pendingBackupDocument ?: return
        if (controlState.value.isBackupBusy) return
        viewModelScope.launch {
            controlState.update {
                it.copy(
                    isBackupBusy = true,
                    pendingBackupDocument = null,
                    backupStatusMessage = null,
                    backupErrorMessage = null,
                )
            }
            when (val res = repository.restoreArchive(doc, mode)) {
                is RestoreResult.Success -> {
                    val modeText = if (res.mode == RestoreMode.REPLACE) "Replaced archive" else "Merged backup"
                    controlState.update {
                        it.copy(
                            isBackupBusy = false,
                            backupStatusMessage = "$modeText: ${res.inserted} inserted, ${res.skippedDuplicates} duplicate(s) skipped (${res.totalArchivedAfter} total archived).",
                            backupErrorMessage = null,
                        )
                    }
                }

                is RestoreResult.Error -> {
                    controlState.update {
                        it.copy(
                            isBackupBusy = false,
                            backupErrorMessage = res.message,
                        )
                    }
                }
            }
        }
    }

    fun clearBackupMessages() {
        controlState.update { it.copy(backupStatusMessage = null, backupErrorMessage = null) }
    }

    fun updateContactsQuery(query: String) {
        searchFilterState.update { it.copy(contactsQuery = query) }
    }

    fun selectContactsSortOption(option: ContactSortOption) {
        searchFilterState.update { it.copy(contactsSortOption = option) }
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
        private val simAccountDataSource: SimAccountDataSource = NoOpSimAccountDataSource,
        private val backupFileStore: BackupFileStore = NoOpBackupFileStore,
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
                simAccountDataSource = simAccountDataSource,
                backupFileStore = backupFileStore,
            ) as T
        }
    }

    companion object {
        const val DEFAULT_FOREGROUND_COOLDOWN_MS = 30_000L
    }
}

private object NoOpSimAccountDataSource : SimAccountDataSource {
    override suspend fun readAvailableOsSimAccounts() = emptyMap<String, OsSimAccountInfo>()
}

private object NoOpBackupFileStore : BackupFileStore {
    override suspend fun writeText(uri: Uri, content: String): Result<Unit> =
        Result.failure(UnsupportedOperationException("Backup file store not configured"))

    override suspend fun readText(uri: Uri): Result<String> =
        Result.failure(UnsupportedOperationException("Backup file store not configured"))
}
