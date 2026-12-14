package com.callscope.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.callscope.app.data.local.database.CallScopeDatabase
import com.callscope.app.data.platform.calllog.CallLogPageAnchor
import com.callscope.app.data.platform.calllog.ProviderBatchResult
import com.callscope.app.data.platform.calllog.ProviderCallLogSource
import com.callscope.app.data.platform.calllog.ProviderCallRow
import com.callscope.app.data.platform.contacts.ContactsDataSource
import com.callscope.app.data.platform.contacts.ContactsReadResult
import com.callscope.app.data.platform.contacts.ResolvedContactNumber
import com.callscope.app.domain.backup.BackupCodec
import com.callscope.app.domain.backup.BackupParseResult
import com.callscope.app.domain.backup.RestoreMode
import com.callscope.app.domain.backup.RestoreResult
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.ImportStatus
import com.callscope.app.domain.model.SyncMode
import com.callscope.app.domain.model.SyncTrigger
import com.callscope.app.domain.repository.ContactsSyncResult
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class RoomCallArchiveRepositoryTest {

    private lateinit var database: CallScopeDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, CallScopeDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun tearDown() {
        database.close()
    }

    private class FakeProviderSource(
        var rows: List<ProviderCallRow>,
        var errorResult: ProviderBatchResult.Error? = null,
        var permissionMissing: Boolean = false,
        var batchGate: CompletableDeferred<Unit>? = null,
        var onBatchReadStarted: (() -> Unit)? = null,
    ) : ProviderCallLogSource {

        val observedSinceFilters = mutableListOf<Long?>()
        var batchCalls = 0

        override suspend fun readBatch(
            anchor: CallLogPageAnchor?,
            batchSize: Int,
            modifiedOrDateSinceMs: Long?,
        ): ProviderBatchResult {
            batchCalls++
            observedSinceFilters.add(modifiedOrDateSinceMs)
            onBatchReadStarted?.invoke()
            batchGate?.await()

            if (permissionMissing) return ProviderBatchResult.PermissionMissing
            errorResult?.let { return it }

            val sorted = rows
                .filter { row ->
                    modifiedOrDateSinceMs == null ||
                        row.providerLastModifiedMs >= modifiedOrDateSinceMs ||
                        row.dateEpochMs >= modifiedOrDateSinceMs
                }
                .sortedWith(
                    compareByDescending<ProviderCallRow> { it.dateEpochMs }
                        .thenByDescending { it.providerCallId },
                )
            val filtered = if (anchor == null) {
                sorted
            } else {
                sorted.filter {
                    it.dateEpochMs < anchor.dateEpochMs ||
                        (it.dateEpochMs == anchor.dateEpochMs && it.providerCallId < anchor.providerCallId)
                }
            }
            val page = filtered.take(batchSize)
            val hasMore = filtered.size > page.size
            val nextAnchor = if (hasMore && page.isNotEmpty()) {
                CallLogPageAnchor(page.last().dateEpochMs, page.last().providerCallId)
            } else {
                null
            }
            return ProviderBatchResult.Success(rows = page, nextAnchor = nextAnchor, hasMore = hasMore)
        }
    }

    private fun row(
        id: Long,
        dateMs: Long,
        number: String = "+1415555010$id",
        duration: Long = 30L,
        cachedName: String? = "Contact $id",
        isRead: Boolean = true,
        lastModifiedMs: Long = dateMs,
    ) = ProviderCallRow(
        providerCallId = id,
        rawNumber = number,
        normalizedNumber = number,
        countryIso = "US",
        callType = 2,
        dateEpochMs = dateMs,
        durationSeconds = duration,
        cachedName = cachedName,
        phoneAccountId = "0",
        phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
        featuresMask = 64,
        isRead = isRead,
        providerLastModifiedMs = lastModifiedMs,
    )

    @Test
    fun migrate1To2_preservesExistingCallRecordsAndSyncMetadata() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration-test-1-2.db"
        context.deleteDatabase(dbName)

        val v1Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(1) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                "CREATE TABLE IF NOT EXISTS `call_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `provider_call_id` INTEGER, `base_fingerprint` TEXT NOT NULL, `dedup_key` TEXT NOT NULL, `collision_ordinal` INTEGER NOT NULL, `date_epoch_ms` INTEGER NOT NULL, `raw_number` TEXT NOT NULL, `normalized_number` TEXT, `country_iso` TEXT, `call_type` INTEGER NOT NULL, `duration_seconds` INTEGER NOT NULL, `cached_name` TEXT, `phone_account_id` TEXT, `phone_account_component_name` TEXT, `features_mask` INTEGER NOT NULL, `origin_classification` TEXT NOT NULL, `is_read` INTEGER NOT NULL, `provider_last_modified_ms` INTEGER NOT NULL, `first_seen_epoch_ms` INTEGER NOT NULL, `last_synced_epoch_ms` INTEGER NOT NULL)"
                            )
                            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_call_records_dedup_key` ON `call_records` (`dedup_key`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_call_records_base_fingerprint` ON `call_records` (`base_fingerprint`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_call_records_date_epoch_ms` ON `call_records` (`date_epoch_ms`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_call_records_provider_call_id` ON `call_records` (`provider_call_id`)")
                            db.execSQL(
                                "CREATE TABLE IF NOT EXISTS `sync_metadata` (`id` INTEGER NOT NULL, `last_import_started_epoch_ms` INTEGER, `last_successful_sync_epoch_ms` INTEGER, `provider_watermark_date_ms` INTEGER NOT NULL, `provider_watermark_modified_ms` INTEGER NOT NULL, `last_import_status` TEXT NOT NULL, `last_import_batch_count` INTEGER NOT NULL, `last_inserted_count` INTEGER NOT NULL, `last_updated_count` INTEGER NOT NULL, `last_unchanged_count` INTEGER NOT NULL, `last_error_message` TEXT, PRIMARY KEY(`id`))"
                            )
                            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '92f378ad11a3fda6c594882555876bc1')")
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    }
                )
                .build()
        )
        v1Helper.writableDatabase.apply {
            execSQL(
                """
                INSERT INTO call_records (
                    id, provider_call_id, base_fingerprint, dedup_key, collision_ordinal,
                    date_epoch_ms, raw_number, normalized_number, country_iso, call_type,
                    duration_seconds, cached_name, phone_account_id, phone_account_component_name,
                    features_mask, origin_classification, is_read, provider_last_modified_ms,
                    first_seen_epoch_ms, last_synced_epoch_ms
                ) VALUES (
                    1, 10, 'fp1', 'fp1', 1, 1700000000000, '+14155550110', '+14155550110', 'US', 2,
                    45, 'Alice', '0', 'com.android.phone/TelephonyConnectionService',
                    64, 'CELLULAR_CANDIDATE', 1, 1700000000000, 1700000001000, 1700000001000
                )
                """.trimIndent()
            )
            execSQL(
                """
                INSERT INTO sync_metadata (
                    id, last_import_started_epoch_ms, last_successful_sync_epoch_ms,
                    provider_watermark_date_ms, provider_watermark_modified_ms,
                    last_import_status, last_import_batch_count, last_inserted_count,
                    last_updated_count, last_unchanged_count, last_error_message
                ) VALUES (1, 1700000001000, 1700000002000, 1700000000000, 1700000000000, 'SUCCESS', 1, 1, 0, 0, NULL)
                """.trimIndent()
            )
        }
        v1Helper.close()

        val migratedDb = Room.databaseBuilder(context, CallScopeDatabase::class.java, dbName)
            .addMigrations(CallScopeDatabase.MIGRATION_1_2, CallScopeDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val records = migratedDb.callRecordDao().getAllOrdered()
            assertEquals(1, records.size)
            assertEquals("Alice", records.first().cachedName)

            val meta = migratedDb.syncMetadataDao().get()!!
            assertEquals(1700000002000L, meta.lastSuccessfulSyncEpochMs)
            assertNull(meta.lastSyncTrigger)
            assertEquals(0, meta.consecutiveFailureCount)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun batchedImport_isIdempotent_updatesChanges_andPreservesEvictedRows() = runTest {
        val initialRows = (1..5).map { idx ->
            row(id = idx.toLong(), dateMs = 1_700_000_000_000L + idx * 10_000L)
        }
        val source = FakeProviderSource(initialRows)
        var now = 1_700_001_000_000L
        val repo = RoomCallArchiveRepository(database, source, clockEpochMs = { now })

        val first = repo.importAllAvailable(batchSize = 2) as ImportResult.Success
        assertEquals(5, first.inserted)
        assertEquals(0, first.updated)
        assertEquals(0, first.unchanged)
        assertEquals(3, first.batchesProcessed)
        assertEquals(5, database.callRecordDao().countAll())

        now += 5_000L
        val second = repo.importAllAvailable(batchSize = 2) as ImportResult.Success
        assertEquals(0, second.inserted)
        assertEquals(0, second.updated)
        assertEquals(5, second.unchanged)
        assertEquals(5, database.callRecordDao().countAll())

        source.rows = initialRows.map {
            if (it.providerCallId == 3L) it.copy(cachedName = "Renamed Contact 3", durationSeconds = 99L) else it
        }
        now += 5_000L
        val third = repo.importAllAvailable(batchSize = 2) as ImportResult.Success
        assertEquals(0, third.inserted)
        assertEquals(1, third.updated)
        assertEquals(4, third.unchanged)
        assertEquals(5, database.callRecordDao().countAll())

        source.rows = listOf(
            initialRows[3],
            initialRows[4],
            row(id = 6L, dateMs = 1_700_000_060_000L),
        )
        now += 5_000L
        val fourth = repo.importAllAvailable(batchSize = 2) as ImportResult.Success
        assertEquals(1, fourth.inserted)
        assertEquals(0, fourth.updated)
        assertEquals(2, fourth.unchanged)
        assertEquals(6, database.callRecordDao().countAll())
    }

    @Test
    fun incrementalSync_usesOverlapWindow_andCapturesNewAndUpdatedRecordsWithoutDuplicates() = runTest {
        val t1 = 1_700_000_000_000L
        val t2 = 1_700_000_600_000L // +10 min
        val source = FakeProviderSource(
            listOf(
                row(id = 1L, dateMs = t1),
                row(id = 2L, dateMs = t2),
            )
        )
        val overlapMs = 300_000L // 5 min
        val repo = RoomCallArchiveRepository(database, source, { t2 + 1_000L }, overlapWindowMs = overlapMs)

        // First incremental sync promotes to FULL because watermark is empty
        val first = repo.sync(SyncTrigger.FOREGROUND_RESUME, SyncMode.INCREMENTAL) as ImportResult.Success
        assertEquals(SyncMode.FULL, first.modeUsed)
        assertEquals(listOf<Long?>(null), source.observedSinceFilters)
        assertEquals(2, database.callRecordDao().countAll())

        // Update row 2 within overlap window + add row 3
        val t3 = t2 + 120_000L
        source.rows = listOf(
            row(id = 1L, dateMs = t1),
            row(id = 2L, dateMs = t2, isRead = false, lastModifiedMs = t2 + 60_000L),
            row(id = 3L, dateMs = t3),
        )
        source.observedSinceFilters.clear()

        val second = repo.sync(SyncTrigger.BACKGROUND_PERIODIC, SyncMode.INCREMENTAL) as ImportResult.Success
        assertEquals(SyncMode.INCREMENTAL, second.modeUsed)
        assertEquals(listOf<Long?>(t2 - overlapMs), source.observedSinceFilters)
        assertEquals(1, second.inserted)
        assertEquals(1, second.updated)
        assertEquals(0, second.unchanged)
        assertEquals(3, database.callRecordDao().countAll())
    }

    @Test
    fun concurrentSyncIsPrevented_andNewCallArrivingMidSyncIsCapturedInCoalescedFollowUp() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val source = FakeProviderSource(
            rows = listOf(row(id = 1L, dateMs = 1_700_000_100_000L)),
            batchGate = gate,
            onBatchReadStarted = { started.complete(Unit) },
        )
        val repo = RoomCallArchiveRepository(database, source, clockEpochMs = { 1_700_001_000_000L })

        val firstJob = async {
            repo.sync(SyncTrigger.BACKGROUND_PERIODIC, SyncMode.INCREMENTAL)
        }
        started.await()

        // Second sync triggered while first is active -> returns AlreadyInProgress without overlapping
        val concurrentResult = repo.sync(SyncTrigger.CONTENT_OBSERVER, SyncMode.INCREMENTAL)
        assertEquals(ImportResult.AlreadyInProgress, concurrentResult)

        // Simulate a new call arriving while Sync 1 is still mid-flight, then release gate
        source.batchGate = null
        source.rows = listOf(
            row(id = 1L, dateMs = 1_700_000_100_000L),
            row(id = 2L, dateMs = 1_700_000_200_000L),
        )
        gate.complete(Unit)

        val finalResult = firstJob.await() as ImportResult.Success
        assertEquals(2, finalResult.inserted)
        assertEquals(2, database.callRecordDao().countAll())
        assertEquals(SyncTrigger.CONTENT_OBSERVER.name, database.syncMetadataDao().get()?.lastSyncTrigger)
    }

    @Test
    fun interruptedSync_clearsInProgressState_andPermitsCleanRetryWithoutDuplicates() = runTest {
        val gate = CompletableDeferred<Unit>()
        val started = CompletableDeferred<Unit>()
        val rows = (1..4).map { idx -> row(id = idx.toLong(), dateMs = 1_700_000_000_000L + idx * 1_000L) }
        val source = FakeProviderSource(rows = rows)

        // First batch succeeds, second batch suspends on gate
        val pausingSource = object : ProviderCallLogSource {
            var calls = 0
            override suspend fun readBatch(
                anchor: CallLogPageAnchor?,
                batchSize: Int,
                modifiedOrDateSinceMs: Long?,
            ): ProviderBatchResult {
                calls++
                if (calls == 2) {
                    started.complete(Unit)
                    gate.await()
                }
                return source.readBatch(anchor, batchSize, modifiedOrDateSinceMs)
            }
        }
        val repo = RoomCallArchiveRepository(database, pausingSource, clockEpochMs = { 1_700_001_000_000L })

        val job = launch {
            repo.sync(SyncTrigger.FOREGROUND_RESUME, SyncMode.FULL, batchSize = 2)
        }
        started.await()
        job.cancelAndJoin()

        // Batch 1 (2 rows) survived; status is not stuck at IN_PROGRESS
        assertEquals(2, database.callRecordDao().countAll())
        val interruptedMeta = database.syncMetadataDao().get()!!
        assertEquals(ImportStatus.ERROR.name, interruptedMeta.lastImportStatus)
        assertEquals("Synchronization interrupted before completion.", interruptedMeta.lastErrorMessage)

        // Subsequent recovery run inserts only the remaining 2 rows (0 duplicates)
        val cleanRepo = RoomCallArchiveRepository(database, source, clockEpochMs = { 1_700_002_000_000L })
        val recovered = cleanRepo.sync(SyncTrigger.MANUAL_FULL, SyncMode.FULL, batchSize = 2) as ImportResult.Success
        assertEquals(2, recovered.inserted)
        assertEquals(2, recovered.unchanged)
        assertEquals(4, database.callRecordDao().countAll())
        assertEquals(ImportStatus.SUCCESS.name, database.syncMetadataDao().get()?.lastImportStatus)
    }

    @Test
    fun recoverableError_tracksRetryScheduledAndFailureCount_thenResetsOnSuccess() = runTest {
        val source = FakeProviderSource(
            rows = listOf(row(id = 1L, dateMs = 1_700_000_000_000L)),
            errorResult = ProviderBatchResult.Error("Transient provider failure", isRecoverable = true),
        )
        val repo = RoomCallArchiveRepository(database, source, clockEpochMs = { 1_700_001_000_000L })

        val failed = repo.sync(SyncTrigger.BACKGROUND_PERIODIC, SyncMode.INCREMENTAL)
        assertTrue(failed is ImportResult.Error && failed.isRecoverable)
        val metaAfterFail = database.syncMetadataDao().get()!!
        assertEquals(ImportStatus.RETRY_SCHEDULED.name, metaAfterFail.lastImportStatus)
        assertEquals(1, metaAfterFail.consecutiveFailureCount)

        source.errorResult = null
        val recovered = repo.sync(SyncTrigger.BACKGROUND_PERIODIC, SyncMode.INCREMENTAL) as ImportResult.Success
        assertEquals(1, recovered.inserted)
        val metaAfterSuccess = database.syncMetadataDao().get()!!
        assertEquals(ImportStatus.SUCCESS.name, metaAfterSuccess.lastImportStatus)
        assertEquals(0, metaAfterSuccess.consecutiveFailureCount)
        assertNull(metaAfterSuccess.lastErrorMessage)
    }

    @Test
    fun permissionMissing_preservesArchive_andPermissionRestorationResumesSync() = runTest {
        val source = FakeProviderSource(rows = listOf(row(id = 1L, dateMs = 1_700_000_000_000L)))
        val repo = RoomCallArchiveRepository(database, source, clockEpochMs = { 1_700_001_000_000L })
        repo.sync(SyncTrigger.FOREGROUND_RESUME, SyncMode.FULL)
        assertEquals(1, database.callRecordDao().countAll())

        source.permissionMissing = true
        val missing = repo.sync(SyncTrigger.BACKGROUND_PERIODIC, SyncMode.INCREMENTAL)
        assertEquals(ImportResult.PermissionMissing, missing)
        assertEquals(1, database.callRecordDao().countAll())
        assertEquals(ImportStatus.PERMISSION_MISSING.name, database.syncMetadataDao().get()?.lastImportStatus)

        source.permissionMissing = false
        source.rows = listOf(
            row(id = 1L, dateMs = 1_700_000_000_000L),
            row(id = 2L, dateMs = 1_700_000_050_000L),
        )
        val restored = repo.sync(SyncTrigger.FOREGROUND_RESUME, SyncMode.INCREMENTAL) as ImportResult.Success
        assertEquals(1, restored.inserted)
        assertEquals(2, database.callRecordDao().countAll())
    }

    @Test
    fun collisionHandling_preservesTwoCoexistingIdenticalTimestampCalls_withoutDuplicatesOnReimport() = runTest {
        val identicalA = row(id = 100L, dateMs = 1_700_000_500_000L, number = "+14155559999", duration = 12L)
        val identicalB = row(id = 101L, dateMs = 1_700_000_500_000L, number = "+14155559999", duration = 12L)
        val source = FakeProviderSource(listOf(identicalA, identicalB))
        val repo = RoomCallArchiveRepository(database, source, clockEpochMs = { 1_700_001_000_000L })

        val first = repo.importAllAvailable(batchSize = 10) as ImportResult.Success
        assertEquals(2, first.inserted)
        assertEquals(2, database.callRecordDao().countAll())

        val second = repo.importAllAvailable(batchSize = 10) as ImportResult.Success
        assertEquals(0, second.inserted)
        assertEquals(2, second.unchanged)
        assertEquals(2, database.callRecordDao().countAll())
    }

    @Test
    fun duplicateProviderEmissionAcrossBatches_doesNotThrowConstraintExceptionOrDuplicate() = runTest {
        val rowA = row(id = 10L, dateMs = 1_700_000_200_000L, number = "+14155550110", duration = 20L)
        val rowB = row(id = 11L, dateMs = 1_700_000_100_000L, number = "+14155550111", duration = 15L)
        val overlappingSource = object : ProviderCallLogSource {
            var calls = 0
            override suspend fun readBatch(
                anchor: CallLogPageAnchor?,
                batchSize: Int,
                modifiedOrDateSinceMs: Long?,
            ): ProviderBatchResult {
                calls++
                return when (calls) {
                    1 -> ProviderBatchResult.Success(
                        rows = listOf(rowA),
                        nextAnchor = CallLogPageAnchor(rowA.dateEpochMs, rowA.providerCallId),
                        hasMore = true,
                    )
                    2 -> ProviderBatchResult.Success(
                        // Intentionally re-emit rowA in batch 2 to reproduce the 0.3.0-m2 crash vector
                        rows = listOf(rowA, rowB),
                        nextAnchor = null,
                        hasMore = false,
                    )
                    else -> ProviderBatchResult.Success(emptyList(), null, false)
                }
            }
        }

        val repo = RoomCallArchiveRepository(database, overlappingSource, clockEpochMs = { 1_700_001_000_000L })
        val result = repo.sync(SyncTrigger.FOREGROUND_RESUME, SyncMode.FULL, batchSize = 1) as ImportResult.Success

        assertEquals(2, result.inserted)
        assertEquals(1, result.unchanged)
        assertEquals(2, database.callRecordDao().countAll())
    }

    @Test
    fun updatingRowIntoExistingFingerprint_reallocatesOrdinalWithoutConstraintCrash() = runTest {
        val rowA = row(id = 10L, dateMs = 1_700_000_500_000L, number = "+14155550110", duration = 10L)
        val rowB = row(id = 11L, dateMs = 1_700_000_500_000L, number = "+14155550110", duration = 20L)
        val source = FakeProviderSource(listOf(rowA, rowB))
        val repo = RoomCallArchiveRepository(database, source, clockEpochMs = { 1_700_001_000_000L })

        repo.sync(SyncTrigger.MANUAL_FULL, SyncMode.FULL)
        assertEquals(2, database.callRecordDao().countAll())

        // Now rowA's duration updates from 10s to 20s, matching rowB's baseFingerprint
        source.rows = listOf(rowA.copy(durationSeconds = 20L), rowB)
        val second = repo.sync(SyncTrigger.MANUAL_FULL, SyncMode.FULL) as ImportResult.Success
        assertEquals(1, second.updated)
        assertEquals(2, database.callRecordDao().countAll())
        assertEquals(setOf(1, 2), database.callRecordDao().getAllOrdered().map { it.collisionOrdinal }.toSet())
    }

    @Test
    fun migrate2To3_preservesExistingArchiveAndAddsContactsTables() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val dbName = "migration-test-2-3.db"
        context.deleteDatabase(dbName)

        val v2Helper = FrameworkSQLiteOpenHelperFactory().create(
            SupportSQLiteOpenHelper.Configuration.builder(context)
                .name(dbName)
                .callback(
                    object : SupportSQLiteOpenHelper.Callback(2) {
                        override fun onCreate(db: SupportSQLiteDatabase) {
                            db.execSQL(
                                "CREATE TABLE IF NOT EXISTS `call_records` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, `provider_call_id` INTEGER, `base_fingerprint` TEXT NOT NULL, `dedup_key` TEXT NOT NULL, `collision_ordinal` INTEGER NOT NULL, `date_epoch_ms` INTEGER NOT NULL, `raw_number` TEXT NOT NULL, `normalized_number` TEXT, `country_iso` TEXT, `call_type` INTEGER NOT NULL, `duration_seconds` INTEGER NOT NULL, `cached_name` TEXT, `phone_account_id` TEXT, `phone_account_component_name` TEXT, `features_mask` INTEGER NOT NULL, `origin_classification` TEXT NOT NULL, `is_read` INTEGER NOT NULL, `provider_last_modified_ms` INTEGER NOT NULL, `first_seen_epoch_ms` INTEGER NOT NULL, `last_synced_epoch_ms` INTEGER NOT NULL)"
                            )
                            db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_call_records_dedup_key` ON `call_records` (`dedup_key`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_call_records_base_fingerprint` ON `call_records` (`base_fingerprint`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_call_records_date_epoch_ms` ON `call_records` (`date_epoch_ms`)")
                            db.execSQL("CREATE INDEX IF NOT EXISTS `index_call_records_provider_call_id` ON `call_records` (`provider_call_id`)")
                            db.execSQL(
                                "CREATE TABLE IF NOT EXISTS `sync_metadata` (`id` INTEGER NOT NULL, `last_import_started_epoch_ms` INTEGER, `last_successful_sync_epoch_ms` INTEGER, `provider_watermark_date_ms` INTEGER NOT NULL, `provider_watermark_modified_ms` INTEGER NOT NULL, `last_sync_trigger` TEXT, `last_import_status` TEXT NOT NULL, `consecutive_failure_count` INTEGER NOT NULL, `last_import_batch_count` INTEGER NOT NULL, `last_inserted_count` INTEGER NOT NULL, `last_updated_count` INTEGER NOT NULL, `last_unchanged_count` INTEGER NOT NULL, `last_error_message` TEXT, PRIMARY KEY(`id`))"
                            )
                            db.execSQL("CREATE TABLE IF NOT EXISTS room_master_table (id INTEGER PRIMARY KEY,identity_hash TEXT)")
                            db.execSQL("INSERT OR REPLACE INTO room_master_table (id,identity_hash) VALUES(42, '97c93bd05cc0b67dc14b211a91f7f05e')")
                        }

                        override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
                    }
                )
                .build()
        )
        v2Helper.writableDatabase.execSQL(
            """
            INSERT INTO call_records (
                id, provider_call_id, base_fingerprint, dedup_key, collision_ordinal,
                date_epoch_ms, raw_number, normalized_number, country_iso, call_type,
                duration_seconds, cached_name, phone_account_id, phone_account_component_name,
                features_mask, origin_classification, is_read, provider_last_modified_ms,
                first_seen_epoch_ms, last_synced_epoch_ms
            ) VALUES (
                1, 10, 'fp1', 'fp1', 1, 1700000000000, '+14155550110', '+14155550110', 'US', 2,
                45, 'Alice', '0', 'com.android.phone/TelephonyConnectionService',
                64, 'CELLULAR_CANDIDATE', 1, 1700000000000, 1700000001000, 1700000001000
            )
            """.trimIndent()
        )
        v2Helper.close()

        val migratedDb = Room.databaseBuilder(context, CallScopeDatabase::class.java, dbName)
            .addMigrations(CallScopeDatabase.MIGRATION_1_2, CallScopeDatabase.MIGRATION_2_3)
            .allowMainThreadQueries()
            .build()
        try {
            val records = migratedDb.callRecordDao().getAllOrdered()
            assertEquals(1, records.size)
            assertEquals("Alice", records.first().cachedName)
            assertEquals(0, migratedDb.contactDao().observeAllContacts().first().size)
        } finally {
            migratedDb.close()
            context.deleteDatabase(dbName)
        }
    }

    @Test
    fun contactsRepository_persistsMultiNumberMappingsAndHandlesPermissionMissing() = runTest {
        var permissionMissing = false
        val fakeDataSource = object : ContactsDataSource {
            override suspend fun readAllPhoneNumbers(): ContactsReadResult {
                return if (permissionMissing) {
                    ContactsReadResult.PermissionMissing
                } else {
                    ContactsReadResult.Success(
                        listOf(
                            ResolvedContactNumber("k1", "Alice", "+14155550101", "+14155550101", "Mobile"),
                            ResolvedContactNumber("k1", "Alice", "+14155550102", "+14155550102", "Work"),
                        )
                    )
                }
            }
        }
        val contactsRepo = RoomContactsRepository(database, fakeDataSource, clockEpochMs = { 1_700_000_000_000L })

        val success = contactsRepo.refreshFromSystemContacts() as ContactsSyncResult.Success
        assertEquals(1, success.contactsCount)
        assertEquals(2, success.mappingsCount)

        val snapshot = contactsRepo.observeDirectory().first()
        assertEquals("Alice", snapshot.namesByLookupKey["k1"])
        assertEquals("k1", snapshot.lookupKeyByNumberKey["+14155550101"])
        assertEquals("k1", snapshot.lookupKeyByNumberKey["+14155550102"])

        permissionMissing = true
        assertEquals(ContactsSyncResult.PermissionMissing, contactsRepo.refreshFromSystemContacts())
    }

    @Test
    fun backupExportAndRestore_mergePreventsDuplicates_andReplaceAtomicallyReplacesArchive() = runTest {
        val initialRows = listOf(
            row(id = 1L, dateMs = 1_700_000_100_000L, number = "+14155550101", duration = 25L),
            row(id = 2L, dateMs = 1_700_000_200_000L, number = "+14155550102", duration = 50L),
        )
        val source = FakeProviderSource(initialRows)
        val repo = RoomCallArchiveRepository(database, source, clockEpochMs = { 1_700_001_000_000L })
        repo.sync(SyncTrigger.MANUAL_FULL, SyncMode.FULL)
        assertEquals(2, database.callRecordDao().countAll())

        // Export archive snapshot and encode/decode through BackupCodec
        val exported = repo.exportArchiveSnapshot(exportedAtEpochMs = 1_700_002_000_000L)
        val encodedJson = BackupCodec.encode(exported)
        val parsed = BackupCodec.decodeAndValidate(encodedJson)
        assertTrue(parsed is BackupParseResult.Valid)
        val validDoc = (parsed as BackupParseResult.Valid).document
        assertEquals(2, validDoc.recordCount)

        // Add one new row into DB, then MERGE old backup -> duplicates skipped, 3rd record preserved
        source.rows = initialRows + row(id = 3L, dateMs = 1_700_000_300_000L, number = "+14155550103", duration = 15L)
        repo.sync(SyncTrigger.MANUAL_FULL, SyncMode.FULL)
        assertEquals(3, database.callRecordDao().countAll())

        val mergeResult = repo.restoreArchive(validDoc, RestoreMode.MERGE) as RestoreResult.Success
        assertEquals(0, mergeResult.inserted)
        assertEquals(2, mergeResult.skippedDuplicates)
        assertEquals(3, mergeResult.totalArchivedAfter)
        assertEquals(3, database.callRecordDao().countAll())

        // REPLACE removes the extra 3rd row and restores the exact 2 backup records cleanly
        val replaceResult = repo.restoreArchive(validDoc, RestoreMode.REPLACE) as RestoreResult.Success
        assertEquals(2, replaceResult.inserted)
        assertEquals(2, replaceResult.totalArchivedAfter)
        assertEquals(2, database.callRecordDao().countAll())
    }
}
