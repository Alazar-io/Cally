package com.callscope.app.data.repository

import androidx.room.withTransaction
import com.callscope.app.data.local.dao.CallRecordDao
import com.callscope.app.data.local.dao.SyncMetadataDao
import com.callscope.app.data.local.database.CallScopeDatabase
import com.callscope.app.data.local.entity.CallRecordEntity
import com.callscope.app.data.local.entity.SyncMetadataEntity
import com.callscope.app.data.platform.calllog.CallClassificationInspector
import com.callscope.app.data.platform.calllog.CallLogPageAnchor
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.data.platform.calllog.ProviderBatchResult
import com.callscope.app.data.platform.calllog.ProviderCallLogSource
import com.callscope.app.data.platform.calllog.ProviderCallRow
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.ImportStatus
import com.callscope.app.domain.model.SyncMode
import com.callscope.app.domain.model.SyncStatusSnapshot
import com.callscope.app.domain.model.SyncTrigger
import com.callscope.app.domain.repository.CallArchiveRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

class RoomCallArchiveRepository(
    private val database: CallScopeDatabase,
    private val providerSource: ProviderCallLogSource,
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
    private val overlapWindowMs: Long = DEFAULT_OVERLAP_WINDOW_MS,
) : CallArchiveRepository {

    private val callRecordDao: CallRecordDao = database.callRecordDao()
    private val syncMetadataDao: SyncMetadataDao = database.syncMetadataDao()

    private val syncMutex = Mutex()
    private val followUpLock = Any()
    private var pendingFollowUpTrigger: SyncTrigger? = null
    private var pendingFollowUpMode: SyncMode? = null

    override fun observeRecentCalls(limit: Int): Flow<List<ArchivedCallRecord>> {
        return callRecordDao.observeRecent(limit).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeAllCalls(): Flow<List<ArchivedCallRecord>> {
        return callRecordDao.observeAll().map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeTotalArchivedCount(): Flow<Int> = callRecordDao.observeTotalCount()

    override fun observeSyncStatus(): Flow<SyncStatusSnapshot?> {
        return syncMetadataDao.observe().map { entity -> entity?.toDomain() }
    }

    override suspend fun sync(
        trigger: SyncTrigger,
        mode: SyncMode,
        batchSize: Int,
    ): ImportResult {
        if (!syncMutex.tryLock()) {
            synchronized(followUpLock) {
                pendingFollowUpTrigger = trigger
                if (pendingFollowUpMode != SyncMode.FULL) {
                    pendingFollowUpMode = mode
                }
            }
            return ImportResult.AlreadyInProgress
        }

        try {
            var activeTrigger = trigger
            var activeMode = mode
            var combinedProcessed = 0
            var combinedInserted = 0
            var combinedUpdated = 0
            var combinedUnchanged = 0
            var combinedBatches = 0
            var lastModeUsed = mode

            while (true) {
                val passResult = executeSinglePass(
                    trigger = activeTrigger,
                    requestedMode = activeMode,
                    batchSize = batchSize,
                )

                val followUp = synchronized(followUpLock) {
                    val nextTrigger = pendingFollowUpTrigger
                    val nextMode = pendingFollowUpMode
                    pendingFollowUpTrigger = null
                    pendingFollowUpMode = null
                    if (nextTrigger != null) nextTrigger to (nextMode ?: SyncMode.INCREMENTAL) else null
                }

                when (passResult) {
                    is ImportResult.Success -> {
                        combinedProcessed += passResult.totalProcessed
                        combinedInserted += passResult.inserted
                        combinedUpdated += passResult.updated
                        combinedUnchanged += passResult.unchanged
                        combinedBatches += passResult.batchesProcessed
                        lastModeUsed = passResult.modeUsed

                        if (followUp == null) {
                            return ImportResult.Success(
                                totalProcessed = combinedProcessed,
                                inserted = combinedInserted,
                                updated = combinedUpdated,
                                unchanged = combinedUnchanged,
                                batchesProcessed = combinedBatches,
                                totalArchived = passResult.totalArchived,
                                modeUsed = lastModeUsed,
                            )
                        }
                        activeTrigger = followUp.first
                        activeMode = followUp.second
                    }

                    is ImportResult.PermissionMissing,
                    is ImportResult.Error,
                    is ImportResult.AlreadyInProgress -> {
                        return passResult
                    }
                }
            }
        } finally {
            synchronized(followUpLock) {
                pendingFollowUpTrigger = null
                pendingFollowUpMode = null
            }
            syncMutex.unlock()
        }
    }

    private suspend fun executeSinglePass(
        trigger: SyncTrigger,
        requestedMode: SyncMode,
        batchSize: Int,
    ): ImportResult {
        val startedAt = clockEpochMs()
        val previousMetadata = syncMetadataDao.get()
        val existingArchiveCount = callRecordDao.countAll()

        val hasWatermark = previousMetadata != null &&
            (previousMetadata.providerWatermarkModifiedMs > 0L || previousMetadata.providerWatermarkDateMs > 0L)
        val effectiveMode = if (requestedMode == SyncMode.INCREMENTAL && hasWatermark && existingArchiveCount > 0) {
            SyncMode.INCREMENTAL
        } else {
            SyncMode.FULL
        }

        val modifiedOrDateSinceMs = if (effectiveMode == SyncMode.INCREMENTAL && previousMetadata != null) {
            val highWater = maxOf(
                previousMetadata.providerWatermarkModifiedMs,
                previousMetadata.providerWatermarkDateMs,
            )
            (highWater - overlapWindowMs).coerceAtLeast(0L)
        } else {
            null
        }

        syncMetadataDao.upsert(
            SyncMetadataEntity(
                lastImportStartedEpochMs = startedAt,
                lastSuccessfulSyncEpochMs = previousMetadata?.lastSuccessfulSyncEpochMs,
                providerWatermarkDateMs = previousMetadata?.providerWatermarkDateMs ?: 0L,
                providerWatermarkModifiedMs = previousMetadata?.providerWatermarkModifiedMs ?: 0L,
                lastSyncTrigger = trigger.name,
                lastImportStatus = ImportStatus.IN_PROGRESS.name,
                consecutiveFailureCount = previousMetadata?.consecutiveFailureCount ?: 0,
                lastImportBatchCount = previousMetadata?.lastImportBatchCount ?: 0,
                lastInsertedCount = previousMetadata?.lastInsertedCount ?: 0,
                lastUpdatedCount = previousMetadata?.lastUpdatedCount ?: 0,
                lastUnchangedCount = previousMetadata?.lastUnchangedCount ?: 0,
                lastErrorMessage = null,
            )
        )

        var anchor: CallLogPageAnchor? = null
        var batchesProcessed = 0
        var totalProcessed = 0
        var inserted = 0
        var updated = 0
        var unchanged = 0
        var maxDateMs = previousMetadata?.providerWatermarkDateMs ?: 0L
        var maxModifiedMs = previousMetadata?.providerWatermarkModifiedMs ?: 0L
        val claimedLocalIdsInRun = mutableSetOf<Long>()
        val seenProviderIdsInRun = mutableSetOf<Long>()

        try {
            while (true) {
                when (
                    val batch = providerSource.readBatch(
                        anchor = anchor,
                        batchSize = batchSize,
                        modifiedOrDateSinceMs = modifiedOrDateSinceMs,
                    )
                ) {
                    is ProviderBatchResult.PermissionMissing -> {
                        syncMetadataDao.upsert(
                            SyncMetadataEntity(
                                lastImportStartedEpochMs = startedAt,
                                lastSuccessfulSyncEpochMs = previousMetadata?.lastSuccessfulSyncEpochMs,
                                providerWatermarkDateMs = maxDateMs,
                                providerWatermarkModifiedMs = maxModifiedMs,
                                lastSyncTrigger = trigger.name,
                                lastImportStatus = ImportStatus.PERMISSION_MISSING.name,
                                consecutiveFailureCount = previousMetadata?.consecutiveFailureCount ?: 0,
                                lastImportBatchCount = batchesProcessed,
                                lastInsertedCount = inserted,
                                lastUpdatedCount = updated,
                                lastUnchangedCount = unchanged,
                                lastErrorMessage = "READ_CALL_LOG permission is not granted.",
                            )
                        )
                        return ImportResult.PermissionMissing
                    }

                    is ProviderBatchResult.Error -> {
                        val failureCount = (previousMetadata?.consecutiveFailureCount ?: 0) + 1
                        val status = if (batch.isRecoverable && trigger == SyncTrigger.BACKGROUND_PERIODIC) {
                            ImportStatus.RETRY_SCHEDULED
                        } else {
                            ImportStatus.ERROR
                        }
                        syncMetadataDao.upsert(
                            SyncMetadataEntity(
                                lastImportStartedEpochMs = startedAt,
                                lastSuccessfulSyncEpochMs = previousMetadata?.lastSuccessfulSyncEpochMs,
                                providerWatermarkDateMs = maxDateMs,
                                providerWatermarkModifiedMs = maxModifiedMs,
                                lastSyncTrigger = trigger.name,
                                lastImportStatus = status.name,
                                consecutiveFailureCount = failureCount,
                                lastImportBatchCount = batchesProcessed,
                                lastInsertedCount = inserted,
                                lastUpdatedCount = updated,
                                lastUnchangedCount = unchanged,
                                lastErrorMessage = batch.message,
                            )
                        )
                        return ImportResult.Error(
                            message = batch.message,
                            isRecoverable = batch.isRecoverable,
                        )
                    }

                    is ProviderBatchResult.Success -> {
                        if (batch.rows.isNotEmpty()) {
                            batchesProcessed++
                            val batchOutcome = persistBatchTransactionally(
                                rows = batch.rows,
                                syncEpochMs = clockEpochMs(),
                                claimedLocalIdsInRun = claimedLocalIdsInRun,
                                seenProviderIdsInRun = seenProviderIdsInRun,
                            )
                            totalProcessed += batch.rows.size
                            inserted += batchOutcome.inserted
                            updated += batchOutcome.updated
                            unchanged += batchOutcome.unchanged
                            maxDateMs = maxOf(maxDateMs, batchOutcome.maxDateMs)
                            maxModifiedMs = maxOf(maxModifiedMs, batchOutcome.maxModifiedMs)
                        }

                        if (!batch.hasMore || batch.nextAnchor == null) {
                            break
                        }
                        anchor = batch.nextAnchor
                    }
                }
            }
        } catch (cancelled: CancellationException) {
            withContext(NonCancellable) {
                syncMetadataDao.upsert(
                    SyncMetadataEntity(
                        lastImportStartedEpochMs = startedAt,
                        lastSuccessfulSyncEpochMs = previousMetadata?.lastSuccessfulSyncEpochMs,
                        providerWatermarkDateMs = maxDateMs,
                        providerWatermarkModifiedMs = maxModifiedMs,
                        lastSyncTrigger = trigger.name,
                        lastImportStatus = ImportStatus.ERROR.name,
                        consecutiveFailureCount = (previousMetadata?.consecutiveFailureCount ?: 0) + 1,
                        lastImportBatchCount = batchesProcessed,
                        lastInsertedCount = inserted,
                        lastUpdatedCount = updated,
                        lastUnchangedCount = unchanged,
                        lastErrorMessage = "Synchronization interrupted before completion.",
                    )
                )
            }
            throw cancelled
        }

        val finishedAt = clockEpochMs()
        val totalArchived = callRecordDao.countAll()
        syncMetadataDao.upsert(
            SyncMetadataEntity(
                lastImportStartedEpochMs = startedAt,
                lastSuccessfulSyncEpochMs = finishedAt,
                providerWatermarkDateMs = maxDateMs,
                providerWatermarkModifiedMs = maxModifiedMs,
                lastSyncTrigger = trigger.name,
                lastImportStatus = ImportStatus.SUCCESS.name,
                consecutiveFailureCount = 0,
                lastImportBatchCount = batchesProcessed,
                lastInsertedCount = inserted,
                lastUpdatedCount = updated,
                lastUnchangedCount = unchanged,
                lastErrorMessage = null,
            )
        )
        return ImportResult.Success(
            totalProcessed = totalProcessed,
            inserted = inserted,
            updated = updated,
            unchanged = unchanged,
            batchesProcessed = batchesProcessed,
            totalArchived = totalArchived,
            modeUsed = effectiveMode,
        )
    }

    private suspend fun persistBatchTransactionally(
        rows: List<ProviderCallRow>,
        syncEpochMs: Long,
        claimedLocalIdsInRun: MutableSet<Long>,
        seenProviderIdsInRun: MutableSet<Long>,
    ): BatchOutcome {
        var inserted = 0
        var updated = 0
        var unchanged = 0
        var maxDateMs = 0L
        var maxModifiedMs = 0L

        database.withTransaction {
            for (row in rows) {
                maxDateMs = maxOf(maxDateMs, row.dateEpochMs)
                maxModifiedMs = maxOf(maxModifiedMs, row.providerLastModifiedMs)

                if (!seenProviderIdsInRun.add(row.providerCallId)) {
                    unchanged++
                    continue
                }

                val baseFingerprint = CallIdentityResolver.computeBaseFingerprint(row)
                val providerMatch = callRecordDao.findByProviderIdentity(
                    providerCallId = row.providerCallId,
                    dateEpochMs = row.dateEpochMs,
                    rawNumber = row.rawNumber,
                )
                val fingerprintCandidates = if (providerMatch == null) {
                    callRecordDao.findByBaseFingerprint(baseFingerprint)
                } else {
                    emptyList()
                }

                when (
                    val decision = CallIdentityResolver.resolveMatchOrNextOrdinal(
                        row = row,
                        providerIdentityMatch = providerMatch,
                        sameFingerprintCandidates = fingerprintCandidates,
                        claimedLocalIdsInRun = claimedLocalIdsInRun,
                    )
                ) {
                    is CallIdentityResolver.ResolutionDecision.AlreadyProcessedInRun -> {
                        unchanged++
                    }

                    is CallIdentityResolver.ResolutionDecision.Match -> {
                        val existing = decision.existing
                        claimedLocalIdsInRun.add(existing.id)
                        if (CallIdentityResolver.hasMutableChanges(existing, row, baseFingerprint)) {
                            val (newOrdinal, updatedKey) = if (existing.baseFingerprint == baseFingerprint) {
                                existing.collisionOrdinal to existing.dedupKey
                            } else {
                                val candidatesForNewFp = callRecordDao.findByBaseFingerprint(baseFingerprint)
                                val freeOrdinal = CallIdentityResolver.allocateNextAvailableOrdinal(
                                    sameFingerprintCandidates = candidatesForNewFp,
                                    excludeEntityId = existing.id,
                                )
                                freeOrdinal to CallIdentityResolver.formatDedupKey(baseFingerprint, freeOrdinal)
                            }
                            callRecordDao.update(
                                existing.copy(
                                    providerCallId = row.providerCallId,
                                    baseFingerprint = baseFingerprint,
                                    dedupKey = updatedKey,
                                    collisionOrdinal = newOrdinal,
                                    normalizedNumber = row.normalizedNumber,
                                    countryIso = row.countryIso,
                                    callType = row.callType,
                                    durationSeconds = row.durationSeconds,
                                    cachedName = row.cachedName,
                                    phoneAccountId = row.phoneAccountId,
                                    phoneAccountComponentName = row.phoneAccountComponentName,
                                    featuresMask = row.featuresMask,
                                    originClassification = CallClassificationInspector.classifyOrigin(
                                        row.phoneAccountComponentName,
                                    ).name,
                                    isRead = row.isRead,
                                    providerLastModifiedMs = row.providerLastModifiedMs,
                                    lastSyncedEpochMs = syncEpochMs,
                                )
                            )
                            updated++
                        } else {
                            unchanged++
                        }
                    }

                    is CallIdentityResolver.ResolutionDecision.InsertNew -> {
                        val dedupKey = CallIdentityResolver.formatDedupKey(
                            baseFingerprint = baseFingerprint,
                            collisionOrdinal = decision.collisionOrdinal,
                        )
                        val insertedId = callRecordDao.insert(
                            CallRecordEntity(
                                providerCallId = row.providerCallId,
                                baseFingerprint = baseFingerprint,
                                dedupKey = dedupKey,
                                collisionOrdinal = decision.collisionOrdinal,
                                dateEpochMs = row.dateEpochMs,
                                rawNumber = row.rawNumber,
                                normalizedNumber = row.normalizedNumber,
                                countryIso = row.countryIso,
                                callType = row.callType,
                                durationSeconds = row.durationSeconds,
                                cachedName = row.cachedName,
                                phoneAccountId = row.phoneAccountId,
                                phoneAccountComponentName = row.phoneAccountComponentName,
                                featuresMask = row.featuresMask,
                                originClassification = CallClassificationInspector.classifyOrigin(
                                    row.phoneAccountComponentName,
                                ).name,
                                isRead = row.isRead,
                                providerLastModifiedMs = row.providerLastModifiedMs,
                                firstSeenEpochMs = syncEpochMs,
                                lastSyncedEpochMs = syncEpochMs,
                            )
                        )
                        claimedLocalIdsInRun.add(insertedId)
                        inserted++
                    }
                }
            }
        }
        return BatchOutcome(
            inserted = inserted,
            updated = updated,
            unchanged = unchanged,
            maxDateMs = maxDateMs,
            maxModifiedMs = maxModifiedMs,
        )
    }

    private data class BatchOutcome(
        val inserted: Int,
        val updated: Int,
        val unchanged: Int,
        val maxDateMs: Long,
        val maxModifiedMs: Long,
    )

    companion object {
        const val DEFAULT_OVERLAP_WINDOW_MS = 5 * 60 * 1_000L
    }
}

private fun CallRecordEntity.toDomain(): ArchivedCallRecord {
    val parsedOrigin = try {
        OriginClassification.valueOf(originClassification)
    } catch (_: IllegalArgumentException) {
        OriginClassification.UNCLASSIFIED
    }
    return ArchivedCallRecord(
        id = id,
        providerCallId = providerCallId,
        dateEpochMs = dateEpochMs,
        rawNumber = rawNumber,
        normalizedNumber = normalizedNumber,
        countryIso = countryIso,
        callType = CallClassificationInspector.mapCallType(callType),
        durationSeconds = durationSeconds,
        cachedName = cachedName,
        phoneAccountId = phoneAccountId,
        phoneAccountComponentName = phoneAccountComponentName,
        featuresMask = featuresMask,
        featureFlags = CallClassificationInspector.decodeFeatureFlags(featuresMask),
        originClassification = parsedOrigin,
        isRead = isRead,
        firstSeenEpochMs = firstSeenEpochMs,
        lastSyncedEpochMs = lastSyncedEpochMs,
    )
}

private fun SyncMetadataEntity.toDomain(): SyncStatusSnapshot {
    val parsedStatus = try {
        ImportStatus.valueOf(lastImportStatus)
    } catch (_: IllegalArgumentException) {
        ImportStatus.ERROR
    }
    val parsedTrigger = lastSyncTrigger?.let { raw ->
        try {
            SyncTrigger.valueOf(raw)
        } catch (_: IllegalArgumentException) {
            null
        }
    }
    return SyncStatusSnapshot(
        lastImportStartedEpochMs = lastImportStartedEpochMs,
        lastSuccessfulSyncEpochMs = lastSuccessfulSyncEpochMs,
        providerWatermarkDateMs = providerWatermarkDateMs,
        providerWatermarkModifiedMs = providerWatermarkModifiedMs,
        lastSyncTrigger = parsedTrigger,
        lastImportStatus = parsedStatus,
        consecutiveFailureCount = consecutiveFailureCount,
        lastImportBatchCount = lastImportBatchCount,
        lastInsertedCount = lastInsertedCount,
        lastUpdatedCount = lastUpdatedCount,
        lastUnchangedCount = lastUnchangedCount,
        lastErrorMessage = lastErrorMessage,
    )
}
