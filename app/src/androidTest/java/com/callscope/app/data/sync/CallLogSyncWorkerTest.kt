package com.callscope.app.data.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.callscope.app.domain.backup.BackupCodec
import com.callscope.app.domain.backup.BackupDocument
import com.callscope.app.domain.backup.RestoreMode
import com.callscope.app.domain.backup.RestoreResult
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.SyncMode
import com.callscope.app.domain.model.SyncStatusSnapshot
import com.callscope.app.domain.model.SyncTrigger
import com.callscope.app.domain.repository.CallArchiveRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class CallLogSyncWorkerTest {

    private class StubArchiveRepository(
        var result: ImportResult,
    ) : CallArchiveRepository {
        var syncCalls = 0
        var lastTrigger: SyncTrigger? = null
        var lastMode: SyncMode? = null

        override fun observeRecentCalls(limit: Int): Flow<List<ArchivedCallRecord>> = emptyFlow()
        override fun observeAllCalls(): Flow<List<ArchivedCallRecord>> = emptyFlow()
        override fun observeTotalArchivedCount(): Flow<Int> = emptyFlow()
        override fun observeSyncStatus(): Flow<SyncStatusSnapshot?> = emptyFlow()

        override suspend fun sync(
            trigger: SyncTrigger,
            mode: SyncMode,
            batchSize: Int,
        ): ImportResult {
            syncCalls++
            lastTrigger = trigger
            lastMode = mode
            return result
        }

        override suspend fun exportArchiveSnapshot(exportedAtEpochMs: Long): BackupDocument =
            BackupCodec.buildDocument(emptyList(), exportedAtEpochMs)

        override suspend fun restoreArchive(document: BackupDocument, mode: RestoreMode): RestoreResult =
            RestoreResult.Success(mode, document.recordCount, 0, document.recordCount)
    }

    private fun buildWorker(
        context: Context,
        repo: CallArchiveRepository,
        hasPermission: Boolean = true,
        runAttemptCount: Int = 0,
    ): CallLogSyncWorker {
        return TestListenableWorkerBuilder<CallLogSyncWorker>(context)
            .setWorkerFactory(CallLogSyncWorker.Factory(repo) { hasPermission })
            .setRunAttemptCount(runAttemptCount)
            .build()
    }

    @Test
    fun doWork_returnsSuccessWithNonPiiCounts_whenPermissionGrantedAndSyncSucceeds() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = StubArchiveRepository(
            ImportResult.Success(
                totalProcessed = 3,
                inserted = 2,
                updated = 1,
                unchanged = 0,
                batchesProcessed = 1,
                totalArchived = 10,
                modeUsed = SyncMode.INCREMENTAL,
            )
        )
        val result = buildWorker(context, repo, hasPermission = true).doWork()

        assertTrue(result is ListenableWorker.Result.Success)
        val output = (result as ListenableWorker.Result.Success).outputData
        assertEquals("SUCCESS", output.getString(CallLogSyncWorker.KEY_STATUS))
        assertEquals(2, output.getInt(CallLogSyncWorker.KEY_INSERTED, -1))
        assertEquals(1, output.getInt(CallLogSyncWorker.KEY_UPDATED, -1))
        assertEquals(SyncTrigger.BACKGROUND_PERIODIC, repo.lastTrigger)
        assertEquals(SyncMode.INCREMENTAL, repo.lastMode)
        assertFalse(output.keyValueMap.keys.any { it.contains("number", ignoreCase = true) || it.contains("name", ignoreCase = true) })
    }

    @Test
    fun doWork_returnsPermissionMissingWithoutCallingRepo_whenPermissionRevoked() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = StubArchiveRepository(ImportResult.PermissionMissing)
        val result = buildWorker(context, repo, hasPermission = false).doWork()

        assertEquals(0, repo.syncCalls)
        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(
            "PERMISSION_MISSING",
            (result as ListenableWorker.Result.Success).outputData.getString(CallLogSyncWorker.KEY_STATUS),
        )
    }

    @Test
    fun doWork_retriesOnRecoverableErrorUntilMaxAttempts_thenFails() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = StubArchiveRepository(ImportResult.Error("Transient", isRecoverable = true))

        val firstAttempt = buildWorker(context, repo, hasPermission = true, runAttemptCount = 0).doWork()
        assertTrue(firstAttempt is ListenableWorker.Result.Retry)

        val exhaustedAttempt = buildWorker(
            context,
            repo,
            hasPermission = true,
            runAttemptCount = CallLogSyncWorker.MAX_RETRY_ATTEMPTS,
        ).doWork()
        assertTrue(exhaustedAttempt is ListenableWorker.Result.Failure)

        repo.result = ImportResult.Error("Permanent", isRecoverable = false)
        val nonRecoverable = buildWorker(context, repo, hasPermission = true, runAttemptCount = 0).doWork()
        assertTrue(nonRecoverable is ListenableWorker.Result.Failure)
    }

    @Test
    fun doWork_returnsSuccessWithoutRetrying_whenAlreadyInProgress() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = StubArchiveRepository(ImportResult.AlreadyInProgress)
        val result = buildWorker(context, repo, hasPermission = true).doWork()

        assertTrue(result is ListenableWorker.Result.Success)
        assertEquals(
            "ALREADY_IN_PROGRESS",
            (result as ListenableWorker.Result.Success).outputData.getString(CallLogSyncWorker.KEY_STATUS),
        )
    }
}
