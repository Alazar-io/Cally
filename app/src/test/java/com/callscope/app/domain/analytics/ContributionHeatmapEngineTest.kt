package com.callscope.app.domain.analytics

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.domain.model.ArchivedCallRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneOffset

class ContributionHeatmapEngineTest {

    private val utc = ZoneOffset.UTC

    private fun epoch(year: Int, month: Int, day: Int, hour: Int = 12): Long {
        return LocalDateTime.of(year, month, day, hour, 0).toInstant(utc).toEpochMilli()
    }

    private fun call(
        id: Long,
        dateMs: Long,
        type: CallTypeKind,
        durationSeconds: Long = 120L,
    ) = ArchivedCallRecord(
        id = id,
        providerCallId = id,
        dateEpochMs = dateMs,
        rawNumber = "+14155550101",
        normalizedNumber = "+14155550101",
        countryIso = "US",
        callType = type,
        durationSeconds = durationSeconds,
        cachedName = "Maya Lin",
        phoneAccountId = "0",
        phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
        featuresMask = 0,
        featureFlags = emptyList(),
        originClassification = OriginClassification.CELLULAR_CANDIDATE,
        isRead = true,
        firstSeenEpochMs = dateMs,
        lastSyncedEpochMs = dateMs,
    )

    @Test
    fun `computes rolling 12-month github grid, active days, and longest streak`() {
        val now = epoch(2026, 12, 15, 18)
        val records = listOf(
            call(1, epoch(2026, 12, 6, 10), CallTypeKind.Incoming, 600L),
            call(2, epoch(2026, 12, 6, 15), CallTypeKind.Outgoing, 300L),
            call(3, epoch(2026, 12, 7, 9), CallTypeKind.Outgoing, 120L),
            call(4, epoch(2026, 12, 8, 11), CallTypeKind.Missed, 0L),
            // 2025 record outside Last12Months (Dec 15 2025 - 52 weeks ~ Dec 2025)
            call(5, epoch(2024, 5, 12, 14), CallTypeKind.Incoming, 900L),
        )

        val snap = ContributionHeatmapEngine.computeContributionGrid(
            records = records,
            rangeFilter = HeatmapRangeFilter.Last12Months,
            typeFilter = HeatmapTypeFilter.ALL,
            nowEpochMs = now,
            zoneId = utc,
        )

        assertEquals(listOf(2026, 2024), snap.availableYears)
        assertTrue(snap.weeks.size >= 52)
        assertEquals(4, snap.totalCalls)
        assertEquals(1020L, snap.totalDurationSeconds)
        assertEquals(3, snap.activeDays)
        assertEquals(3, snap.longestStreakDays) // Dec 6, 7, 8
        assertEquals(2L, snap.maxCellValue)
        assertTrue(snap.weeks.any { it.monthHeaderLabel == "Dec" })
    }

    @Test
    fun `supports multi-year AllTime, Oct-Dec month labels, duration scaling, and filters`() {
        val now = epoch(2026, 12, 15, 18)
        val records = listOf(
            call(1, epoch(2024, 3, 10), CallTypeKind.Incoming, 400L),
            call(2, epoch(2025, 7, 20), CallTypeKind.Outgoing, 200L),
            call(3, epoch(2026, 10, 28), CallTypeKind.Incoming, 150L),
            call(4, epoch(2026, 12, 14), CallTypeKind.Missed, 0L),
            call(5, epoch(2026, 12, 15), CallTypeKind.Outgoing, 500L),
        )

        val allTimeAll = ContributionHeatmapEngine.computeContributionGrid(
            records = records,
            rangeFilter = HeatmapRangeFilter.AllTime,
            typeFilter = HeatmapTypeFilter.ALL,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(5, allTimeAll.totalCalls)
        assertTrue(allTimeAll.weeks.size > 100)
        assertTrue(allTimeAll.weeks.any { it.monthHeaderLabel == "Oct" })
        assertTrue(allTimeAll.weeks.any { it.monthHeaderLabel == "Nov" })
        assertTrue(allTimeAll.weeks.any { it.monthHeaderLabel == "Dec" })

        val outgoingDuration = ContributionHeatmapEngine.computeContributionGrid(
            records = records,
            rangeFilter = HeatmapRangeFilter.AllTime,
            typeFilter = HeatmapTypeFilter.OUTGOING,
            intensityMetric = HeatmapIntensityMetric.DURATION,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(2, outgoingDuration.totalCalls)
        assertEquals(700L, outgoingDuration.totalDurationSeconds)
        assertEquals(500L, outgoingDuration.maxCellValue)

        val year2024Only = ContributionHeatmapEngine.computeContributionGrid(
            records = records,
            rangeFilter = HeatmapRangeFilter.Year(2024),
            typeFilter = HeatmapTypeFilter.ALL,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(1, year2024Only.totalCalls)
        assertEquals(400L, year2024Only.totalDurationSeconds)

        val last90Days = ContributionHeatmapEngine.computeContributionGrid(
            records = records,
            rangeFilter = HeatmapRangeFilter.Last90Days,
            typeFilter = HeatmapTypeFilter.ALL,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(3, last90Days.totalCalls)
        assertEquals(650L, last90Days.totalDurationSeconds)
    }

    @Test
    fun `weekly hour matrix filters by call type and scales by duration cleanly`() {
        val now = epoch(2026, 12, 15, 22)
        // Dec 15 2026 is Tuesday
        val records = listOf(
            call(1, epoch(2026, 12, 15, 9), CallTypeKind.Incoming, 120L),
            call(2, epoch(2026, 12, 15, 9), CallTypeKind.Missed, 0L),
        )

        val allSnap = ContributionHeatmapEngine.computeWeeklyHourMatrix(
            records = records,
            rangeFilter = HeatmapRangeFilter.AllTime,
            typeFilter = HeatmapTypeFilter.ALL,
            intensityMetric = HeatmapIntensityMetric.CALLS,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(2, allSnap.countsBySlot[DayOfWeek.TUESDAY to 9])
        assertEquals(2L, allSnap.maxValue)
        assertEquals(120L, allSnap.durationsBySlot[DayOfWeek.TUESDAY to 9])

        val missedSnap = ContributionHeatmapEngine.computeWeeklyHourMatrix(
            records = records,
            rangeFilter = HeatmapRangeFilter.AllTime,
            typeFilter = HeatmapTypeFilter.MISSED,
            intensityMetric = HeatmapIntensityMetric.CALLS,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(1, missedSnap.countsBySlot[DayOfWeek.TUESDAY to 9])
        assertEquals(1L, missedSnap.maxValue)

        val durationSnap = ContributionHeatmapEngine.computeWeeklyHourMatrix(
            records = records,
            rangeFilter = HeatmapRangeFilter.AllTime,
            typeFilter = HeatmapTypeFilter.ALL,
            intensityMetric = HeatmapIntensityMetric.DURATION,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(120L, durationSnap.maxValue)
    }
}
