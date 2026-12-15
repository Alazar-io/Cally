package com.callscope.app.presentation.m1

import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.DeviceInstallDiagnostics
import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.data.sync.SyncScheduler
import com.callscope.app.domain.analytics.CalendarPeriodMode
import com.callscope.app.domain.backup.BackupCodec
import com.callscope.app.domain.backup.BackupDocument
import com.callscope.app.domain.backup.RestoreMode
import com.callscope.app.domain.backup.RestoreResult
import com.callscope.app.domain.history.HistoryCallTypeFilter
import com.callscope.app.domain.history.HistoryDateFilter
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CallArchiveViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val diagnostics = DeviceInstallDiagnostics(
        manufacturer = "samsung",
        model = "SM-A155F",
        androidVersion = "15",
        sdkInt = 35,
        installerPackage = null,
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    private class FakeThemePreferences : ThemePreferences {
        private val _themeMode = MutableStateFlow(ThemeMode.SYSTEM)
        override val themeMode: StateFlow<ThemeMode> = _themeMode
        override fun setThemeMode(mode: ThemeMode) {
            _themeMode.value = mode
        }
    }

    private class FakeSyncScheduler : SyncScheduler {
        val scheduleFlow = MutableStateFlow(BackgroundSyncScheduleInfo(BackgroundScheduleState.NOT_SCHEDULED))
        var ensureCalls = 0
        var cancelCalls = 0

        override fun ensurePeriodicSyncScheduled() {
            ensureCalls++
            scheduleFlow.value = BackgroundSyncScheduleInfo(BackgroundScheduleState.ENQUEUED)
        }

        override fun cancelPeriodicSync() {
            cancelCalls++
            scheduleFlow.value = BackgroundSyncScheduleInfo(BackgroundScheduleState.CANCELLED)
        }

        override fun observeBackgroundScheduleInfo(): Flow<BackgroundSyncScheduleInfo> = scheduleFlow
    }

    private class FakeContactsRepository : ContactsRepository {
        val directoryFlow = MutableStateFlow(ContactDirectorySnapshot())
        var refreshCalls = 0
        override fun observeDirectory(): Flow<ContactDirectorySnapshot> = directoryFlow
        override suspend fun refreshFromSystemContacts(): ContactsSyncResult {
            refreshCalls++
            return ContactsSyncResult.Success(0, 0)
        }
    }

    private class FakeCallArchiveRepository : CallArchiveRepository {
        val recordsFlow = MutableStateFlow<List<ArchivedCallRecord>>(emptyList())
        val countFlow = MutableStateFlow(0)
        val syncStatusFlow = MutableStateFlow<SyncStatusSnapshot?>(null)
        val recordedCalls = mutableListOf<Pair<SyncTrigger, SyncMode>>()
        var nextResult: ImportResult = ImportResult.Success(
            totalProcessed = 5,
            inserted = 5,
            updated = 0,
            unchanged = 0,
            batchesProcessed = 1,
            totalArchived = 5,
            modeUsed = SyncMode.FULL,
        )

        override fun observeRecentCalls(limit: Int): Flow<List<ArchivedCallRecord>> = recordsFlow
        override fun observeAllCalls(): Flow<List<ArchivedCallRecord>> = recordsFlow
        override fun observeTotalArchivedCount(): Flow<Int> = countFlow
        override fun observeSyncStatus(): Flow<SyncStatusSnapshot?> = syncStatusFlow

        override suspend fun sync(
            trigger: SyncTrigger,
            mode: SyncMode,
            batchSize: Int,
        ): ImportResult {
            recordedCalls.add(trigger to mode)
            if (nextResult is ImportResult.Success) {
                val success = nextResult as ImportResult.Success
                countFlow.value = success.totalArchived
                recordsFlow.value = (1..success.totalArchived).map { idx ->
                    ArchivedCallRecord(
                        id = idx.toLong(),
                        providerCallId = idx.toLong(),
                        dateEpochMs = 1_000L + idx,
                        rawNumber = "+1415555010$idx",
                        normalizedNumber = "+1415555010$idx",
                        countryIso = "US",
                        callType = CallTypeKind.Outgoing,
                        durationSeconds = 30L,
                        cachedName = "Contact $idx",
                        phoneAccountId = "0",
                        phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
                        featuresMask = 0,
                        featureFlags = emptyList(),
                        originClassification = OriginClassification.CELLULAR_CANDIDATE,
                        isRead = true,
                        firstSeenEpochMs = 1_000L,
                        lastSyncedEpochMs = 2_000L,
                    )
                }
                syncStatusFlow.value = SyncStatusSnapshot(
                    lastImportStartedEpochMs = 1_000L,
                    lastSuccessfulSyncEpochMs = 2_000L,
                    providerWatermarkDateMs = 2_000L,
                    providerWatermarkModifiedMs = 2_000L,
                    lastSyncTrigger = trigger,
                    lastImportStatus = ImportStatus.SUCCESS,
                    consecutiveFailureCount = 0,
                    lastImportBatchCount = success.batchesProcessed,
                    lastInsertedCount = success.inserted,
                    lastUpdatedCount = success.updated,
                    lastUnchangedCount = success.unchanged,
                    lastErrorMessage = null,
                )
            }
            return nextResult
        }

        override suspend fun exportArchiveSnapshot(exportedAtEpochMs: Long): BackupDocument =
            BackupCodec.buildDocument(emptyList(), exportedAtEpochMs)

        override suspend fun restoreArchive(document: BackupDocument, mode: RestoreMode): RestoreResult =
            RestoreResult.Success(mode, document.recordCount, 0, document.recordCount)
    }

    @Test
    fun `foreground resume schedules background sync and triggers incremental sync respecting cooldown`() = runTest {
        val repo = FakeCallArchiveRepository()
        val contactsRepo = FakeContactsRepository()
        val scheduler = FakeSyncScheduler()
        var nowMs = 100_000L
        val viewModel = CallArchiveViewModel(
            repository = repo,
            contactsRepository = contactsRepo,
            syncScheduler = scheduler,
            themePreferences = FakeThemePreferences(),
            clockEpochMs = { nowMs },
            foregroundCooldownMs = 30_000L,
            computationDispatcher = testDispatcher,
        )
        val job = backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, diagnostics = diagnostics)
        advanceUntilIdle()
        assertEquals(1, scheduler.ensureCalls)
        assertEquals(listOf(SyncTrigger.FOREGROUND_RESUME to SyncMode.INCREMENTAL), repo.recordedCalls)
        assertEquals(BackgroundScheduleState.ENQUEUED, viewModel.uiState.value.backgroundSchedule.state)

        nowMs += 10_000L
        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, diagnostics = diagnostics)
        advanceUntilIdle()
        assertEquals(1, repo.recordedCalls.size)

        nowMs += 30_000L
        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, diagnostics = diagnostics)
        advanceUntilIdle()
        assertEquals(2, repo.recordedCalls.size)
        job.cancel()
    }

    @Test
    fun `revoking permission cancels background schedule and restoring permission resumes sync`() = runTest {
        val repo = FakeCallArchiveRepository()
        val contactsRepo = FakeContactsRepository()
        val scheduler = FakeSyncScheduler()
        var nowMs = 100_000L
        val viewModel = CallArchiveViewModel(
            repository = repo,
            contactsRepository = contactsRepo,
            syncScheduler = scheduler,
            themePreferences = FakeThemePreferences(),
            clockEpochMs = { nowMs },
            foregroundCooldownMs = 30_000L,
            computationDispatcher = testDispatcher,
        )
        val job = backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, diagnostics = diagnostics)
        advanceUntilIdle()
        assertEquals(1, scheduler.ensureCalls)
        assertEquals(1, repo.recordedCalls.size)

        nowMs += 5_000L
        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.DENIED_CAN_RETRY, diagnostics = diagnostics)
        advanceUntilIdle()
        assertEquals(1, scheduler.cancelCalls)
        assertEquals(BackgroundScheduleState.CANCELLED, viewModel.uiState.value.backgroundSchedule.state)
        assertEquals(5, viewModel.uiState.value.totalArchivedCount)

        viewModel.onCallLogChangedInForeground()
        advanceUntilIdle()
        assertEquals(1, repo.recordedCalls.size)

        nowMs += 1_000L
        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, diagnostics = diagnostics)
        advanceUntilIdle()
        assertEquals(2, scheduler.ensureCalls)
        assertEquals(2, repo.recordedCalls.size)
        job.cancel()
    }

    @Test
    fun `manual sync, full rescan, content observer, theme mode, and mask toggle work cleanly`() = runTest {
        val repo = FakeCallArchiveRepository()
        val contactsRepo = FakeContactsRepository()
        val scheduler = FakeSyncScheduler()
        val viewModel = CallArchiveViewModel(
            repository = repo,
            contactsRepository = contactsRepo,
            syncScheduler = scheduler,
            themePreferences = FakeThemePreferences(),
            clockEpochMs = { 100_000L },
            foregroundCooldownMs = 30_000L,
            computationDispatcher = testDispatcher,
        )
        val job = backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, diagnostics = diagnostics)
        advanceUntilIdle()

        viewModel.setThemeMode(ThemeMode.DARK)
        advanceUntilIdle()
        assertEquals(ThemeMode.DARK, viewModel.uiState.value.themeMode)

        viewModel.onCallLogChangedInForeground()
        advanceUntilIdle()
        assertEquals(SyncTrigger.CONTENT_OBSERVER to SyncMode.INCREMENTAL, repo.recordedCalls[1])

        viewModel.fullRescan()
        advanceUntilIdle()
        assertEquals(SyncTrigger.MANUAL_FULL to SyncMode.FULL, repo.recordedCalls[2])

        repo.nextResult = ImportResult.Error("Provider unavailable", isRecoverable = true)
        viewModel.syncNow()
        advanceUntilIdle()
        assertEquals("Provider unavailable", viewModel.uiState.value.errorMessage)

        assertTrue(viewModel.uiState.value.maskNumbers)
        viewModel.toggleMaskNumbers(false)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.maskNumbers)

        repo.nextResult = ImportResult.AlreadyInProgress
        viewModel.syncNow()
        advanceUntilIdle()
        assertNull(viewModel.uiState.value.errorMessage)
        assertFalse(viewModel.uiState.value.isSyncing)
        job.cancel()
    }

    @Test
    fun `manual sync when permission missing surfaces safe message without calling repository`() = runTest {
        val repo = FakeCallArchiveRepository()
        val contactsRepo = FakeContactsRepository()
        val scheduler = FakeSyncScheduler()
        val viewModel = CallArchiveViewModel(
            repository = repo,
            contactsRepository = contactsRepo,
            syncScheduler = scheduler,
            themePreferences = FakeThemePreferences(),
            computationDispatcher = testDispatcher,
        )
        val job = backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.NOT_REQUESTED, diagnostics = diagnostics)
        advanceUntilIdle()

        viewModel.syncNow()
        advanceUntilIdle()
        assertTrue(repo.recordedCalls.isEmpty())
        assertEquals(
            "READ_CALL_LOG permission is required to synchronize new records.",
            viewModel.uiState.value.errorMessage,
        )
        assertNull(viewModel.uiState.value.syncStatus)
        job.cancel()
    }

    @Test
    fun `calendar period selector and navigation clamp future offsets and switch modes cleanly`() = runTest {
        val repo = FakeCallArchiveRepository()
        val contactsRepo = FakeContactsRepository()
        val scheduler = FakeSyncScheduler()
        val viewModel = CallArchiveViewModel(
            repository = repo,
            contactsRepository = contactsRepo,
            syncScheduler = scheduler,
            themePreferences = FakeThemePreferences(),
            clockEpochMs = { 1_700_000_000_000L },
            computationDispatcher = testDispatcher,
        )
        val job = backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, diagnostics = diagnostics)
        advanceUntilIdle()

        assertEquals(CalendarPeriodMode.MONTH, viewModel.uiState.value.calendarMode)
        assertEquals(0, viewModel.uiState.value.calendarPeriodOffset)
        assertFalse(viewModel.uiState.value.calendarSnapshot!!.canNavigateNext)

        viewModel.navigateCalendarPrevious()
        advanceUntilIdle()
        assertEquals(-1, viewModel.uiState.value.calendarPeriodOffset)
        assertTrue(viewModel.uiState.value.calendarSnapshot!!.canNavigateNext)

        viewModel.navigateCalendarNext()
        viewModel.navigateCalendarNext() // clamped at 0
        advanceUntilIdle()
        assertEquals(0, viewModel.uiState.value.calendarPeriodOffset)
        assertFalse(viewModel.uiState.value.calendarSnapshot!!.canNavigateNext)

        viewModel.navigateCalendarPrevious()
        viewModel.selectCalendarMode(CalendarPeriodMode.QUARTER)
        advanceUntilIdle()
        assertEquals(CalendarPeriodMode.QUARTER, viewModel.uiState.value.calendarMode)
        assertEquals(0, viewModel.uiState.value.calendarPeriodOffset)
        assertEquals(3, viewModel.uiState.value.calendarSnapshot!!.months.size)

        viewModel.updateContactsQuery("contact 2")
        advanceUntilIdle()
        assertEquals("contact 2", viewModel.uiState.value.contactsQuery)
        assertEquals(1, viewModel.uiState.value.contactProfiles.size)
        assertEquals(4, viewModel.uiState.value.weeklyReports.size)
        job.cancel()
    }

    @Test
    fun `independent permissions and compact history filters operate independently and clear cleanly`() = runTest {
        val repo = FakeCallArchiveRepository()
        val contactsRepo = FakeContactsRepository()
        val scheduler = FakeSyncScheduler()
        val viewModel = CallArchiveViewModel(
            repository = repo,
            contactsRepository = contactsRepo,
            syncScheduler = scheduler,
            themePreferences = FakeThemePreferences(),
            clockEpochMs = { 1_700_000_000_000L },
            computationDispatcher = testDispatcher,
        )
        val job = backgroundScope.launch { viewModel.uiState.collect {} }

        // Contacts granted while Call Log denied: contacts directory resolves without syncing calls
        viewModel.updateEnvironmentAndPermission(
            permissionState = CallLogPermissionState.DENIED_CAN_RETRY,
            contactsPermissionGranted = true,
            contactsPermissionState = CallLogPermissionState.GRANTED,
            diagnostics = diagnostics,
        )
        advanceUntilIdle()
        assertEquals(CallLogPermissionState.DENIED_CAN_RETRY, viewModel.uiState.value.permissionState)
        assertEquals(CallLogPermissionState.GRANTED, viewModel.uiState.value.contactsPermissionState)
        assertEquals(1, contactsRepo.refreshCalls)
        assertTrue(repo.recordedCalls.isEmpty())
        assertEquals(0, viewModel.uiState.value.totalArchivedCount)

        // Call Log granted while Contacts denied/blocked: call sync runs, analytics stay populated
        viewModel.updateEnvironmentAndPermission(
            permissionState = CallLogPermissionState.GRANTED,
            contactsPermissionGranted = false,
            contactsPermissionState = CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED,
            diagnostics = diagnostics,
        )
        advanceUntilIdle()
        assertEquals(CallLogPermissionState.GRANTED, viewModel.uiState.value.permissionState)
        assertEquals(CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED, viewModel.uiState.value.contactsPermissionState)
        assertEquals(1, repo.recordedCalls.size)
        assertTrue(viewModel.uiState.value.totalArchivedCount > 0)

        // Combined History filters + clear-all
        val baselineCount = viewModel.uiState.value.filteredHistoryRecords.size
        assertTrue(baselineCount > 0)
        viewModel.selectHistoryTypeFilter(HistoryCallTypeFilter.MISSED)
        viewModel.selectHistoryDateFilter(HistoryDateFilter.LAST_30_DAYS)
        advanceUntilIdle()
        assertEquals(HistoryCallTypeFilter.MISSED, viewModel.uiState.value.historyTypeFilter)
        assertEquals(HistoryDateFilter.LAST_30_DAYS, viewModel.uiState.value.historyDateFilter)
        assertTrue(viewModel.uiState.value.filteredHistoryRecords.size <= baselineCount)

        viewModel.selectHistoryTypeFilter(HistoryCallTypeFilter.ALL)
        viewModel.selectHistoryDateFilter(HistoryDateFilter.ALL_TIME)
        viewModel.selectHistorySimFilter(null)
        advanceUntilIdle()
        assertEquals(baselineCount, viewModel.uiState.value.filteredHistoryRecords.size)
        job.cancel()
    }
}
