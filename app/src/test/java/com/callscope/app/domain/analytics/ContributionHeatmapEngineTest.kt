package com.callscope.app.domain.analytics

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.domain.model.ArchivedCallRecord
import org.junit.Assert.assertEquals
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
    fun `weekly hour matrix filters by period and call type accurately`() {
        // Dec 15 2026 is Tuesday
        val now = epoch(2026, 12, 15, 22)
        val records = listOf(
            call(1, epoch(2026, 12, 15, 9), CallTypeKind.Incoming, 120L),
            call(2, epoch(2026, 12, 15, 9), CallTypeKind.Missed, 0L),
            call(3, epoch(2026, 11, 20, 18), CallTypeKind.Outgoing, 600L), // outside 7D, inside 30D
            call(4, epoch(2026, 10, 28, 20), CallTypeKind.Outgoing, 300L), // outside 30D, inside 90D
        )

        val sevenDaysAll = ContributionHeatmapEngine.computeWeeklyHourMatrix(
            records = records,
            period = AnalyticsPeriod.SEVEN_DAYS,
            typeFilter = HeatmapTypeFilter.ALL,
            intensityMetric = HeatmapIntensityMetric.CALLS,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(2, sevenDaysAll.totalCalls)
        assertEquals(120L, sevenDaysAll.totalDurationSeconds)
        assertEquals(2, sevenDaysAll.countsBySlot[DayOfWeek.TUESDAY to 9])
        assertEquals(2L, sevenDaysAll.maxValue)

        val thirtyDaysOutgoing = ContributionHeatmapEngine.computeWeeklyHourMatrix(
            records = records,
            period = AnalyticsPeriod.THIRTY_DAYS,
            typeFilter = HeatmapTypeFilter.OUTGOING,
            intensityMetric = HeatmapIntensityMetric.DURATION,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(1, thirtyDaysOutgoing.totalCalls)
        assertEquals(600L, thirtyDaysOutgoing.totalDurationSeconds)
        assertEquals(600L, thirtyDaysOutgoing.maxValue)

        val fullArchiveAll = ContributionHeatmapEngine.computeWeeklyHourMatrix(
            records = records,
            period = AnalyticsPeriod.ALL_TIME,
            typeFilter = HeatmapTypeFilter.ALL,
            intensityMetric = HeatmapIntensityMetric.CALLS,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(4, fullArchiveAll.totalCalls)
        assertEquals(1020L, fullArchiveAll.totalDurationSeconds)
    }

    @Test
    fun `missed filter gracefully scales by call count even if duration metric is passed`() {
        val now = epoch(2026, 12, 15, 22)
        val records = listOf(
            call(1, epoch(2026, 12, 15, 9), CallTypeKind.Missed, 0L),
            call(2, epoch(2026, 12, 15, 9), CallTypeKind.Missed, 0L),
        )

        val missedSnap = ContributionHeatmapEngine.computeWeeklyHourMatrix(
            records = records,
            period = AnalyticsPeriod.SEVEN_DAYS,
            typeFilter = HeatmapTypeFilter.MISSED,
            intensityMetric = HeatmapIntensityMetric.DURATION,
            nowEpochMs = now,
            zoneId = utc,
        )
        assertEquals(HeatmapIntensityMetric.CALLS, missedSnap.intensityMetric)
        assertEquals(2, missedSnap.totalCalls)
        assertEquals(2L, missedSnap.maxValue)
    }
}
