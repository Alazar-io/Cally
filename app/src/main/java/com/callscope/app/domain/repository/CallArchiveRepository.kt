package com.callscope.app.domain.repository

import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.SyncStatusSnapshot
import kotlinx.coroutines.flow.Flow

interface CallArchiveRepository {

    fun observeRecentCalls(limit: Int = DEFAULT_OBSERVE_LIMIT): Flow<List<ArchivedCallRecord>>

    fun observeTotalArchivedCount(): Flow<Int>

    fun observeSyncStatus(): Flow<SyncStatusSnapshot?>

    suspend fun importAllAvailable(batchSize: Int = DEFAULT_BATCH_SIZE): ImportResult

    companion object {
        const val DEFAULT_BATCH_SIZE = 100
        const val DEFAULT_OBSERVE_LIMIT = 50
    }
}
