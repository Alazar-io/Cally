package com.callscope.app.presentation.m1

import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.DeviceInstallDiagnostics
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.ImportStatus
import com.callscope.app.domain.model.SyncStatusSnapshot
import com.callscope.app.domain.repository.CallArchiveRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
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

    private class FakeCallArchiveRepository : CallArchiveRepository {
        val recordsFlow = MutableStateFlow<List<ArchivedCallRecord>>(emptyList())
        val countFlow = MutableStateFlow(0)
        val syncStatusFlow = MutableStateFlow<SyncStatusSnapshot?>(null)
        var importCalls = 0
        var nextResult: ImportResult = ImportResult.Success(
            totalProcessed = 5,
            inserted = 5,
            updated = 0,
            unchanged = 0,
            batchesProcessed = 1,
            totalArchived = 5,
        )

        override fun observeRecentCalls(limit: Int): Flow<List<ArchivedCallRecord>> = recordsFlow
        override fun observeTotalArchivedCount(): Flow<Int> = countFlow
        override fun observeSyncStatus(): Flow<SyncStatusSnapshot?> = syncStatusFlow

        override suspend fun importAllAvailable(batchSize: Int): ImportResult {
            importCalls++
            if (nextResult is ImportResult.Success) {
                val success = nextResult as ImportResult.Success
                countFlow.value = success.totalArchived
                syncStatusFlow.value = SyncStatusSnapshot(
                    lastImportStartedEpochMs = 1_000L,
                    lastSuccessfulSyncEpochMs = 2_000L,
                    providerWatermarkDateMs = 2_000L,
                    providerWatermarkModifiedMs = 2_000L,
                    lastImportStatus = ImportStatus.SUCCESS,
                    lastImportBatchCount = success.batchesProcessed,
                    lastInsertedCount = success.inserted,
                    lastUpdatedCount = success.updated,
                    lastUnchangedCount = success.unchanged,
                    lastErrorMessage = null,
                )
            }
            return nextResult
        }
    }

    @Test
    fun `auto imports once when permission becomes granted and archive is empty`() = runTest {
        val repo = FakeCallArchiveRepository()
        val viewModel = CallArchiveViewModel(repo)
        val job = backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, diagnostics)
        advanceUntilIdle()

        assertEquals(1, repo.importCalls)
        assertEquals(5, viewModel.uiState.value.totalArchivedCount)
        assertTrue(viewModel.uiState.value.lastRunSummary?.contains("5 inserted") == true)
        assertNull(viewModel.uiState.value.errorMessage)
        job.cancel()
    }

    @Test
    fun `does not import when permission is denied`() = runTest {
        val repo = FakeCallArchiveRepository()
        val viewModel = CallArchiveViewModel(repo)
        val job = backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.DENIED_CAN_RETRY, diagnostics)
        advanceUntilIdle()

        assertEquals(0, repo.importCalls)
        job.cancel()
    }

    @Test
    fun `surfaces error safely when import fails and allows toggling mask`() = runTest {
        val repo = FakeCallArchiveRepository()
        val viewModel = CallArchiveViewModel(repo)
        val job = backgroundScope.launch { viewModel.uiState.collect {} }

        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, diagnostics)
        advanceUntilIdle()

        repo.nextResult = ImportResult.Error("Provider failed")
        viewModel.importCallHistory()
        advanceUntilIdle()

        assertEquals("Provider failed", viewModel.uiState.value.errorMessage)
        assertTrue(viewModel.uiState.value.maskNumbers)
        viewModel.toggleMaskNumbers(false)
        advanceUntilIdle()
        assertFalse(viewModel.uiState.value.maskNumbers)
        job.cancel()
    }
}
