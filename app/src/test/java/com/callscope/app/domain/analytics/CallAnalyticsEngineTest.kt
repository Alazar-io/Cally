package com.callscope.app.domain.analytics

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.domain.model.ArchivedCallRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDateTime
import java.time.ZoneOffset

class CallAnalyticsEngineTest {

    private val utc = ZoneOffset.UTC

    private fun epoch(year: Int, month: Int, day: Int, hour: Int, minute: Int = 0): Long {
        return LocalDateTime.of(year, month, day, hour, minute).toInstant(utc).toEpochMilli()
    }

    private fun call(
        id: Long,
        dateMs: Long,
        type: CallTypeKind,
        durationSeconds: Long,
        rawNumber: String = "+14155550100",
        cachedName: String? = "Alice",
    ) = ArchivedCallRecord(
        id = id,
        providerCallId = id,
        dateEpochMs = dateMs,
        rawNumber = rawNumber,
        normalizedNumber = rawNumber,
        countryIso = "US",
        callType = type,
        durationSeconds = durationSeconds,
        cachedName = cachedName,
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
    fun `empty record list returns zero metrics without throwing`() {
        val snapshot = CallAnalyticsEngine.compute(
            records = emptyList(),
            period = AnalyticsPeriod.THIRTY_DAYS,
            nowEpochMs = epoch(2026, 12, 14, 12),
            zoneId = utc,
        )

        assertEquals(0, snapshot.breakdown.totalCalls)
        assertEquals(0, snapshot.breakdown.completedCalls)
        assertEquals(0L, snapshot.breakdown.totalDurationSeconds)
        assertEquals(0L, snapshot.breakdown.averageCompletedDurationSeconds)
        assertNull(snapshot.busiestDay)
        assertTrue(snapshot.topContactsByCount.isEmpty())
    }

    @Test
    fun `outgoing zero-duration calls are counted as attempted and excluded from completed average`() {
        val now = epoch(2026, 12, 14, 12)
        val records = listOf(
            call(1, epoch(2026, 12, 14, 10), CallTypeKind.Outgoing, 120L),
            call(2, epoch(2026, 12, 14, 10, 5), CallTypeKind.Outgoing, 0L),
            call(3, epoch(2026, 12, 14, 10, 10), CallTypeKind.Incoming, 60L),
            call(4, epoch(2026, 12, 14, 10, 15), CallTypeKind.Missed, 0L),
            call(5, epoch(2026, 12, 14, 10, 20), CallTypeKind.Rejected, 30L),
            call(6, epoch(2026, 12, 14, 10, 25), CallTypeKind.Blocked, 10L),
        )

        val snapshot = CallAnalyticsEngine.compute(
            records = records,
            period = AnalyticsPeriod.SEVEN_DAYS,
            nowEpochMs = now,
            zoneId = utc,
        )
        val b = snapshot.breakdown

        assertEquals(6, b.totalCalls)
        assertEquals(2, b.completedCalls)
        assertEquals(1, b.outgoingCompletedCount)
        assertEquals(1, b.outgoingAttemptedCount)
        assertEquals(1, b.incomingCompletedCount)
        assertEquals(1, b.missedCount)
        assertEquals(1, b.rejectedCount)
        assertEquals(1, b.blockedCount)
        // Only the 2 completed calls (120s + 60s = 180s) count toward talk time and average (90s)
        assertEquals(180L, b.totalDurationSeconds)
        assertEquals(90L, b.averageCompletedDurationSeconds)
        assertEquals(120L, b.longestCallSeconds)
        // No double counting across categories
        assertEquals(
            b.totalCalls,
            b.incomingTotalCount + b.outgoingTotalCount + b.missedCount + b.rejectedCount + b.blockedCount + b.otherCount,
        )
    }

    @Test
    fun `period filtering and previous-period comparison calculate deltas accurately`() {
        val now = epoch(2026, 12, 14, 12)
        val records = listOf(
            // Current 7d window (Dec 7 12:00 .. Dec 14 12:00): 2 completed calls, 200s
            call(1, epoch(2026, 12, 13, 9), CallTypeKind.Incoming, 100L),
            call(2, epoch(2026, 12, 10, 15), CallTypeKind.Outgoing, 100L),
            // Previous 7d window (Nov 30 12:00 .. Dec 7 12:00): 1 completed call, 100s
            call(3, epoch(2026, 12, 3, 11), CallTypeKind.Incoming, 100L),
            // Older than 14d: excluded from both 7D windows
            call(4, epoch(2026, 11, 1, 8), CallTypeKind.Incoming, 500L),
        )

        val sevenDay = CallAnalyticsEngine.compute(records, AnalyticsPeriod.SEVEN_DAYS, now, utc)
        assertEquals(2, sevenDay.breakdown.totalCalls)
        assertEquals(200L, sevenDay.breakdown.totalDurationSeconds)
        assertNotNull(sevenDay.comparison)
        assertEquals(1, sevenDay.comparison!!.previousCalls)
        assertEquals(100, sevenDay.comparison!!.callCountDeltaPercent)
        assertEquals(100, sevenDay.comparison!!.durationDeltaPercent)

        val allTime = CallAnalyticsEngine.compute(records, AnalyticsPeriod.ALL_TIME, now, utc)
        assertEquals(4, allTime.breakdown.totalCalls)
        assertEquals(800L, allTime.breakdown.totalDurationSeconds)
        assertNull(allTime.comparison)
    }

    @Test
    fun `weekday, hour, heatmap, and unknown number top-contact grouping work cleanly`() {
        // 2026-12-14 is a Monday
        val now = epoch(2026, 12, 14, 23)
        val records = listOf(
            call(1, epoch(2026, 12, 14, 14), CallTypeKind.Incoming, 50L, rawNumber = "-1", cachedName = null),
            call(2, epoch(2026, 12, 14, 14, 10), CallTypeKind.Missed, 0L, rawNumber = "", cachedName = null),
            call(3, epoch(2026, 12, 14, 14, 20), CallTypeKind.Outgoing, 80L, rawNumber = "+14155550999", cachedName = null),
        )

        val snapshot = CallAnalyticsEngine.compute(
            records = records,
            period = AnalyticsPeriod.SEVEN_DAYS,
            nowEpochMs = now,
            zoneId = utc,
            maskNumbersForTopList = true,
        )

        assertEquals(3, snapshot.weekdayActivity.first { it.dayOfWeek == DayOfWeek.MONDAY }.callCount)
        assertEquals(3, snapshot.hourActivity.first { it.hour == 14 }.callCount)
        assertEquals(3, snapshot.heatmapCounts[DayOfWeek.MONDAY to 14])
        assertEquals(3, snapshot.maxHeatmapCount)

        val unknownGroup = snapshot.topContactsByCount.first { it.key == "unknown" }
        assertEquals("Unknown / Withheld", unknownGroup.displayName)
        assertEquals(2, unknownGroup.callCount)
        assertEquals(1, unknownGroup.completedCount)
        assertEquals(50L, unknownGroup.totalDurationSeconds)

        val maskedGroup = snapshot.topContactsByCount.first { it.key == "num:+14155550999" }
        assertTrue(maskedGroup.displayName.contains("•"))
        assertTrue(maskedGroup.displayName.endsWith("0999"))
    }

    @Test
    fun `weekly reports compute 4 ISO weeks with daily average and incoming outgoing split`() {
        // Mon Dec 14, 2026 (W51)
        val now = epoch(2026, 12, 14, 20)
        val records = listOf(
            call(1, epoch(2026, 12, 14, 10), CallTypeKind.Incoming, 600L, rawNumber = "+14155550101", cachedName = "Maya"), // W51 Mon: 10m in
            call(2, epoch(2026, 12, 14, 15), CallTypeKind.Outgoing, 1200L, rawNumber = "+14155550202", cachedName = "Daniel"), // W51 Mon: 20m out
            call(3, epoch(2026, 12, 14, 16), CallTypeKind.Outgoing, 0L, rawNumber = "+14155550202", cachedName = "Daniel"), // unanswered out
            call(4, epoch(2026, 12, 10, 12), CallTypeKind.Incoming, 700L), // W50 Thu
            call(5, epoch(2026, 12, 3, 12), CallTypeKind.Outgoing, 1400L), // W49 Thu
        )

        val reports = CallAnalyticsEngine.computeWeeklyReports(records, nowEpochMs = now, zoneId = utc)
        assertEquals(4, reports.size)
        val current = reports.last()
        assertEquals("W51", current.weekPillLabel)
        assertEquals(7, current.dailyBuckets.size)
        assertEquals(1800L, current.totalDurationSeconds)
        assertEquals(1800L, current.dailyAverageDurationSeconds) // Monday elapsedDays = 1
        assertEquals(600L, current.incomingDurationSeconds)
        assertEquals(1200L, current.outgoingDurationSeconds)
        assertEquals(1, current.incomingCount)
        assertEquals(2, current.outgoingCount)
        assertTrue(current.previousWeeksAverageDurationSeconds > 0L)

        // Verify per-day & per-week top contact ranking and exact durations
        val monday = current.dailyBuckets.first()
        assertEquals(600L, monday.incomingDurationSeconds)
        assertEquals(1200L, monday.outgoingDurationSeconds)
        assertEquals(3, monday.records.size)
        assertEquals("Daniel", monday.topContacts.first().displayName)
        assertEquals(1200L, monday.topContacts.first().totalDurationSeconds)
        assertEquals("Daniel", current.topContacts.first().displayName)
        assertEquals("Maya", current.topContacts[1].displayName)
    }

    @Test
    fun `computes busiest day month habits length buckets and longest conversations`() {
        // Mon Dec 14, 2026
        val now = epoch(2026, 12, 15, 22)
        val records = listOf(
            // Sun Dec 6: 2 long completed calls (1800s total)
            call(1, epoch(2026, 12, 6, 21), CallTypeKind.Outgoing, 1200L, cachedName = "Maya"),
            call(2, epoch(2026, 12, 6, 21, 30), CallTypeKind.Incoming, 600L, cachedName = "Daniel"),
            // Mon Dec 14: 1 quick call (60s), 1 missed call (0s) -> more attempts, less duration than Dec 6
            call(3, epoch(2026, 12, 14, 9), CallTypeKind.Outgoing, 60L, cachedName = "Sofia"),
            call(4, epoch(2026, 12, 14, 10), CallTypeKind.Missed, 0L, cachedName = "Sofia"),
            call(5, epoch(2026, 12, 14, 11), CallTypeKind.Outgoing, 0L, cachedName = "Liam"),
        )

        val snapshot = CallAnalyticsEngine.compute(records, AnalyticsPeriod.THIRTY_DAYS, now, utc)

        assertEquals(java.time.LocalDate.of(2026, 12, 6), snapshot.busiestDay)
        assertEquals(2, snapshot.busiestDayCalls)
        assertEquals(1800L, snapshot.busiestDayDurationSeconds)

        assertEquals(java.time.YearMonth.of(2026, 12), snapshot.activeMonth)
        assertEquals(5, snapshot.activeMonthCalls)
        assertEquals(1860L, snapshot.activeMonthDurationSeconds)

        val habits = snapshot.behaviorInsights
        assertEquals(60, habits.completedRatePercent) // 3 of 5
        assertEquals(60, habits.outgoingInitiationPercent) // 3 outgoing vs 2 inbound
        assertEquals(1, habits.quickCallsCount) // 60s
        assertEquals(1, habits.normalCallsCount) // 600s
        assertEquals(1, habits.longCallsCount) // 1200s
        assertEquals(1800L, habits.weekendDurationSeconds)
        assertEquals(60L, habits.weekdayDurationSeconds)

        assertEquals(3, snapshot.longestCalls.size)
        assertEquals(1200L, snapshot.longestCalls[0].durationSeconds)
        assertEquals("Maya", snapshot.longestCalls[0].displayName)
        assertEquals(600L, snapshot.longestCalls[1].durationSeconds)
        assertEquals(60L, snapshot.longestCalls[2].durationSeconds)
    }
}
