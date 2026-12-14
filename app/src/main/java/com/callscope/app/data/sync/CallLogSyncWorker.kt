package com.callscope.app.data.sync

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.Data
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.workDataOf
import com.callscope.app.core.permissions.PermissionDiagnostics
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.SyncMode
import com.callscope.app.domain.model.SyncTrigger
import com.callscope.app.domain.repository.CallArchiveRepository

interface CallArchiveRepositoryProvider {
    fun provideCallArchiveRepository(): CallArchiveRepository
}

/**
 * Deferred background synchronization worker backed by WorkManager.
 * Never logs raw phone numbers, contact details, or posts sensitive notifications.
 */
class CallLogSyncWorker(
    appContext: Context,
    params: WorkerParameters,
    private val repositoryOverride: CallArchiveRepository? = null,
    private val permissionChecker: () -> Boolean = {
        PermissionDiagnostics.hasReadCallLogPermission(appContext)
    },
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        if (!permissionChecker()) {
            return Result.success(statusOutput("PERMISSION_MISSING"))
        }

        val repository = repositoryOverride
            ?: (applicationContext as? CallArchiveRepositoryProvider)?.provideCallArchiveRepository()
            ?: return Result.failure(statusOutput("REPOSITORY_UNAVAILABLE"))

        return when (
            val outcome = repository.sync(
                trigger = SyncTrigger.BACKGROUND_PERIODIC,
                mode = SyncMode.INCREMENTAL,
            )
        ) {
            is ImportResult.Success -> {
                Result.success(
                    workDataOf(
                        KEY_STATUS to "SUCCESS",
                        KEY_INSERTED to outcome.inserted,
                        KEY_UPDATED to outcome.updated,
                        KEY_UNCHANGED to outcome.unchanged,
                        KEY_BATCHES to outcome.batchesProcessed,
                    )
                )
            }

            ImportResult.AlreadyInProgress -> {
                Result.success(statusOutput("ALREADY_IN_PROGRESS"))
            }

            ImportResult.PermissionMissing -> {
                Result.success(statusOutput("PERMISSION_MISSING"))
            }

            is ImportResult.Error -> {
                if (outcome.isRecoverable && runAttemptCount < MAX_RETRY_ATTEMPTS) {
                    Result.retry()
                } else {
                    Result.failure(statusOutput("ERROR"))
                }
            }
        }
    }

    private fun statusOutput(status: String): Data {
        return workDataOf(KEY_STATUS to status)
    }

    class Factory(
        private val repository: CallArchiveRepository,
        private val permissionChecker: (() -> Boolean)? = null,
    ) : WorkerFactory() {
        override fun createWorker(
            appContext: Context,
            workerClassName: String,
            workerParameters: WorkerParameters,
        ): ListenableWorker? {
            return if (workerClassName == CallLogSyncWorker::class.java.name) {
                CallLogSyncWorker(
                    appContext = appContext,
                    params = workerParameters,
                    repositoryOverride = repository,
                    permissionChecker = permissionChecker
                        ?: { PermissionDiagnostics.hasReadCallLogPermission(appContext) },
                )
            } else {
                null
            }
        }
    }

    companion object {
        const val MAX_RETRY_ATTEMPTS = 3
        const val KEY_STATUS = "sync_status"
        const val KEY_INSERTED = "inserted_count"
        const val KEY_UPDATED = "updated_count"
        const val KEY_UNCHANGED = "unchanged_count"
        const val KEY_BATCHES = "batches_processed"
    }
}
