package com.callscope.app.data.sync

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import com.callscope.app.domain.model.BackgroundScheduleState
import com.callscope.app.domain.model.BackgroundSyncScheduleInfo
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.util.concurrent.TimeUnit

class WorkManagerSyncScheduler(
    context: Context,
) : SyncScheduler {

    private val workManager: WorkManager = WorkManager.getInstance(context.applicationContext)

    override fun ensurePeriodicSyncScheduled() {
        val constraints = Constraints.Builder()
            .setRequiresBatteryNotLow(true)
            .build()

        val periodicRequest = PeriodicWorkRequestBuilder<CallLogSyncWorker>(
            repeatInterval = REPEAT_INTERVAL_HOURS,
            repeatIntervalTimeUnit = TimeUnit.HOURS,
            flexTimeInterval = FLEX_INTERVAL_HOURS,
            flexTimeIntervalUnit = TimeUnit.HOURS,
        )
            .setConstraints(constraints)
            .setBackoffCriteria(
                BackoffPolicy.EXPONENTIAL,
                BACKOFF_INITIAL_SECONDS,
                TimeUnit.SECONDS,
            )
            .addTag(WORK_TAG)
            .build()

        workManager.enqueueUniquePeriodicWork(
            PERIODIC_WORK_NAME,
            ExistingPeriodicWorkPolicy.KEEP,
            periodicRequest,
        )
    }

    override fun cancelPeriodicSync() {
        workManager.cancelUniqueWork(PERIODIC_WORK_NAME)
    }

    override fun observeBackgroundScheduleInfo(): Flow<BackgroundSyncScheduleInfo> {
        return workManager.getWorkInfosForUniqueWorkFlow(PERIODIC_WORK_NAME)
            .map { workInfos ->
                val activeInfo = workInfos.firstOrNull { it.state != WorkInfo.State.CANCELLED }
                    ?: workInfos.firstOrNull()
                if (activeInfo == null) {
                    BackgroundSyncScheduleInfo(state = BackgroundScheduleState.NOT_SCHEDULED)
                } else {
                    val mappedState = when (activeInfo.state) {
                        WorkInfo.State.ENQUEUED -> BackgroundScheduleState.ENQUEUED
                        WorkInfo.State.RUNNING -> BackgroundScheduleState.RUNNING
                        WorkInfo.State.BLOCKED -> BackgroundScheduleState.BLOCKED
                        WorkInfo.State.FAILED -> BackgroundScheduleState.FAILED
                        WorkInfo.State.CANCELLED -> BackgroundScheduleState.CANCELLED
                        WorkInfo.State.SUCCEEDED -> BackgroundScheduleState.ENQUEUED
                    }
                    val nextTime = activeInfo.nextScheduleTimeMillis.takeIf { it > 0L && it != Long.MAX_VALUE }
                    BackgroundSyncScheduleInfo(
                        state = mappedState,
                        runAttemptCount = activeInfo.runAttemptCount,
                        nextScheduleTimeMs = nextTime,
                    )
                }
            }
    }

    companion object {
        const val PERIODIC_WORK_NAME = "callscope_periodic_call_log_sync"
        const val WORK_TAG = "callscope_sync"
        const val REPEAT_INTERVAL_HOURS = 6L
        const val FLEX_INTERVAL_HOURS = 1L
        const val BACKOFF_INITIAL_SECONDS = 30L
    }
}
