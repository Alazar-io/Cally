package com.callscope.app.domain.repository

import com.callscope.app.domain.backup.BackupDocument
import com.callscope.app.domain.backup.RestoreMode
import com.callscope.app.domain.backup.RestoreResult
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.SyncMode
import com.callscope.app.domain.model.SyncStatusSnapshot
import com.callscope.app.domain.model.SyncTrigger
import kotlinx.coroutines.flow.Flow

interface CallArchiveRepository {

    fun observeRecentCalls(limit: Int = DEFAULT_OBSERVE_LIMIT): Flow<List<ArchivedCallRecord>>

    fun observeAllCalls(): Flow<List<ArchivedCallRecord>>

    fun observeTotalArchivedCount(): Flow<Int>

    fun observeSyncStatus(): Flow<SyncStatusSnapshot?>

    suspend fun sync(
        trigger: SyncTrigger,
        mode: SyncMode = SyncMode.INCREMENTAL,
        batchSize: Int = DEFAULT_BATCH_SIZE,
    ): ImportResult

    suspend fun importAllAvailable(batchSize: Int = DEFAULT_BATCH_SIZE): ImportResult {
        return sync(
            trigger = SyncTrigger.MANUAL_FULL,
            mode = SyncMode.FULL,
            batchSize = batchSize,
        )
    }

    suspend fun exportArchiveSnapshot(exportedAtEpochMs: Long): BackupDocument

    suspend fun restoreArchive(
        document: BackupDocument,
        mode: RestoreMode,
    ): RestoreResult

    companion object {
        const val DEFAULT_BATCH_SIZE = 100
        const val DEFAULT_OBSERVE_LIMIT = 50
    }
}
