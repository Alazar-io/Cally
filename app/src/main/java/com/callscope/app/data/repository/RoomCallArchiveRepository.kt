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
import com.callscope.app.domain.model.SyncStatusSnapshot
import com.callscope.app.domain.repository.CallArchiveRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class RoomCallArchiveRepository(
    private val database: CallScopeDatabase,
    private val providerSource: ProviderCallLogSource,
    private val clockEpochMs: () -> Long = { System.currentTimeMillis() },
) : CallArchiveRepository {

    private val callRecordDao: CallRecordDao = database.callRecordDao()
    private val syncMetadataDao: SyncMetadataDao = database.syncMetadataDao()

    override fun observeRecentCalls(limit: Int): Flow<List<ArchivedCallRecord>> {
        return callRecordDao.observeRecent(limit).map { entities ->
            entities.map { it.toDomain() }
        }
    }

    override fun observeTotalArchivedCount(): Flow<Int> = callRecordDao.observeTotalCount()

    override fun observeSyncStatus(): Flow<SyncStatusSnapshot?> {
        return syncMetadataDao.observe().map { entity -> entity?.toDomain() }
    }

    override suspend fun importAllAvailable(batchSize: Int): ImportResult {
        val startedAt = clockEpochMs()
        val previousMetadata = syncMetadataDao.get()
        syncMetadataDao.upsert(
            SyncMetadataEntity(
                lastImportStartedEpochMs = startedAt,
                lastSuccessfulSyncEpochMs = previousMetadata?.lastSuccessfulSyncEpochMs,
                providerWatermarkDateMs = previousMetadata?.providerWatermarkDateMs ?: 0L,
                providerWatermarkModifiedMs = previousMetadata?.providerWatermarkModifiedMs ?: 0L,
                lastImportStatus = ImportStatus.IN_PROGRESS.name,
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

        while (true) {
            when (val batch = providerSource.readBatch(anchor = anchor, batchSize = batchSize)) {
                is ProviderBatchResult.PermissionMissing -> {
                    syncMetadataDao.upsert(
                        SyncMetadataEntity(
                            lastImportStartedEpochMs = startedAt,
                            lastSuccessfulSyncEpochMs = previousMetadata?.lastSuccessfulSyncEpochMs,
                            providerWatermarkDateMs = maxDateMs,
                            providerWatermarkModifiedMs = maxModifiedMs,
                            lastImportStatus = ImportStatus.PERMISSION_MISSING.name,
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
                    syncMetadataDao.upsert(
                        SyncMetadataEntity(
                            lastImportStartedEpochMs = startedAt,
                            lastSuccessfulSyncEpochMs = previousMetadata?.lastSuccessfulSyncEpochMs,
                            providerWatermarkDateMs = maxDateMs,
                            providerWatermarkModifiedMs = maxModifiedMs,
                            lastImportStatus = ImportStatus.ERROR.name,
                            lastImportBatchCount = batchesProcessed,
                            lastInsertedCount = inserted,
                            lastUpdatedCount = updated,
                            lastUnchangedCount = unchanged,
                            lastErrorMessage = batch.message,
                        )
                    )
                    return ImportResult.Error(batch.message)
                }

                is ProviderBatchResult.Success -> {
                    if (batch.rows.isNotEmpty()) {
                        batchesProcessed++
                        val batchOutcome = persistBatchTransactionally(
                            rows = batch.rows,
                            syncEpochMs = clockEpochMs(),
                            claimedLocalIdsInRun = claimedLocalIdsInRun,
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

        val finishedAt = clockEpochMs()
        val totalArchived = callRecordDao.countAll()
        syncMetadataDao.upsert(
            SyncMetadataEntity(
                lastImportStartedEpochMs = startedAt,
                lastSuccessfulSyncEpochMs = finishedAt,
                providerWatermarkDateMs = maxDateMs,
                providerWatermarkModifiedMs = maxModifiedMs,
                lastImportStatus = ImportStatus.SUCCESS.name,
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
        )
    }

    private suspend fun persistBatchTransactionally(
        rows: List<ProviderCallRow>,
        syncEpochMs: Long,
        claimedLocalIdsInRun: MutableSet<Long>,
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
                    is CallIdentityResolver.ResolutionDecision.Match -> {
                        val existing = decision.existing
                        claimedLocalIdsInRun.add(existing.id)
                        if (CallIdentityResolver.hasMutableChanges(existing, row, baseFingerprint)) {
                            val updatedKey = if (existing.baseFingerprint == baseFingerprint) {
                                existing.dedupKey
                            } else {
                                CallIdentityResolver.formatDedupKey(baseFingerprint, existing.collisionOrdinal)
                            }
                            callRecordDao.update(
                                existing.copy(
                                    providerCallId = row.providerCallId,
                                    baseFingerprint = baseFingerprint,
                                    dedupKey = updatedKey,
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
    return SyncStatusSnapshot(
        lastImportStartedEpochMs = lastImportStartedEpochMs,
        lastSuccessfulSyncEpochMs = lastSuccessfulSyncEpochMs,
        providerWatermarkDateMs = providerWatermarkDateMs,
        providerWatermarkModifiedMs = providerWatermarkModifiedMs,
        lastImportStatus = parsedStatus,
        lastImportBatchCount = lastImportBatchCount,
        lastInsertedCount = lastInsertedCount,
        lastUpdatedCount = lastUpdatedCount,
        lastUnchangedCount = lastUnchangedCount,
        lastErrorMessage = lastErrorMessage,
    )
}
