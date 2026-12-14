package com.callscope.app.data.sync

import com.callscope.app.domain.model.BackgroundSyncScheduleInfo
import kotlinx.coroutines.flow.Flow

interface SyncScheduler {
    fun ensurePeriodicSyncScheduled()
    fun cancelPeriodicSync()
    fun observeBackgroundScheduleInfo(): Flow<BackgroundSyncScheduleInfo>
}
