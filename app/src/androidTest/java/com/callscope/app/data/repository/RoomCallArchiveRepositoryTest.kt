package com.callscope.app.data.repository

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.callscope.app.data.local.database.CallScopeDatabase
import com.callscope.app.data.platform.calllog.CallLogPageAnchor
import com.callscope.app.data.platform.calllog.ProviderBatchResult
import com.callscope.app.data.platform.calllog.ProviderCallLogSource
import com.callscope.app.data.platform.calllog.ProviderCallRow
import com.callscope.app.domain.model.ImportResult
import com.callscope.app.domain.model.ImportStatus
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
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
        var errorMessage: String? = null,
    ) : ProviderCallLogSource {
        override suspend fun readBatch(
            anchor: CallLogPageAnchor?,
            batchSize: Int,
        ): ProviderBatchResult {
            errorMessage?.let { return ProviderBatchResult.Error(it) }
            val sorted = rows.sortedWith(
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
        providerLastModifiedMs = dateMs,
    )

    @Test
    fun batchedImport_isIdempotent_updatesChanges_andPreservesEvictedRows() = runTest {
        val initialRows = (1..5).map { idx ->
            row(id = idx.toLong(), dateMs = 1_700_000_000_000L + idx * 10_000L)
        }
        val source = FakeProviderSource(initialRows)
        var now = 1_700_001_000_000L
        val repo = RoomCallArchiveRepository(database, source) { now }

        // 1. Initial batched import (5 rows with batchSize=2 -> 3 batches)
        val first = repo.importAllAvailable(batchSize = 2)
        assertTrue(first is ImportResult.Success)
        first as ImportResult.Success
        assertEquals(5, first.inserted)
        assertEquals(0, first.updated)
        assertEquals(0, first.unchanged)
        assertEquals(3, first.batchesProcessed)
        assertEquals(5, database.callRecordDao().countAll())

        // 2. Repeated import of exact same rows -> zero duplicates
        now += 5_000L
        val second = repo.importAllAvailable(batchSize = 2) as ImportResult.Success
        assertEquals(0, second.inserted)
        assertEquals(0, second.updated)
        assertEquals(5, second.unchanged)
        assertEquals(5, database.callRecordDao().countAll())

        // 3. Update an existing row (e.g. cachedName & duration) -> updated in place, still 5 rows
        source.rows = initialRows.map {
            if (it.providerCallId == 3L) it.copy(cachedName = "Renamed Contact 3", durationSeconds = 99L) else it
        }
        now += 5_000L
        val third = repo.importAllAvailable(batchSize = 2) as ImportResult.Success
        assertEquals(0, third.inserted)
        assertEquals(1, third.updated)
        assertEquals(4, third.unchanged)
        assertEquals(5, database.callRecordDao().countAll())
        val updatedEntity = database.callRecordDao().getAllOrdered().first { it.providerCallId == 3L }
        assertEquals("Renamed Contact 3", updatedEntity.cachedName)
        assertEquals(99L, updatedEntity.durationSeconds)

        // 4. Simulate Android CallLogProvider evicting the oldest 3 rows + adding 1 new row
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
        // Oldest 3 rows MUST remain archived in Room
        assertEquals(6, database.callRecordDao().countAll())
        val syncMeta = database.syncMetadataDao().get()!!
        assertEquals(ImportStatus.SUCCESS.name, syncMeta.lastImportStatus)
        assertEquals(now, syncMeta.lastSuccessfulSyncEpochMs)
    }

    @Test
    fun collisionHandling_preservesTwoCoexistingIdenticalTimestampCalls_withoutDuplicatesOnReimport() = runTest {
        val identicalA = row(id = 100L, dateMs = 1_700_000_500_000L, number = "+14155559999", duration = 12L)
        val identicalB = row(id = 101L, dateMs = 1_700_000_500_000L, number = "+14155559999", duration = 12L)
        val source = FakeProviderSource(listOf(identicalA, identicalB))
        val repo = RoomCallArchiveRepository(database, source) { 1_700_001_000_000L }

        val first = repo.importAllAvailable(batchSize = 10) as ImportResult.Success
        assertEquals(2, first.inserted)
        assertEquals(2, database.callRecordDao().countAll())

        val stored = database.callRecordDao().getAllOrdered()
        assertEquals(setOf(1, 2), stored.map { it.collisionOrdinal }.toSet())
        assertEquals(setOf(100L, 101L), stored.map { it.providerCallId }.toSet())

        val second = repo.importAllAvailable(batchSize = 10) as ImportResult.Success
        assertEquals(0, second.inserted)
        assertEquals(0, second.updated)
        assertEquals(2, second.unchanged)
        assertEquals(2, database.callRecordDao().countAll())
    }

    @Test
    fun failedImport_recordsErrorStatus_andPreservesExistingArchive() = runTest {
        val source = FakeProviderSource(listOf(row(id = 1L, dateMs = 1_700_000_000_000L)))
        val repo = RoomCallArchiveRepository(database, source) { 1_700_001_000_000L }
        repo.importAllAvailable()
        assertEquals(1, database.callRecordDao().countAll())

        source.errorMessage = "Simulated failure"
        val failed = repo.importAllAvailable()
        assertTrue(failed is ImportResult.Error)
        assertEquals(1, database.callRecordDao().countAll())
        val syncMeta = database.syncMetadataDao().get()!!
        assertEquals(ImportStatus.ERROR.name, syncMeta.lastImportStatus)
        assertEquals("Simulated failure", syncMeta.lastErrorMessage)
    }
}
