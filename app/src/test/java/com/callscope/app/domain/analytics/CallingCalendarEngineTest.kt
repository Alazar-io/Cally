package com.callscope.app.domain.analytics

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.domain.model.ArchivedCallRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class CallingCalendarEngineTest {

    private fun record(
        id: Long,
        isoTimestamp: String,
        callType: CallTypeKind,
        durationSeconds: Long,
    ): ArchivedCallRecord {
        val ms = Instant.parse(isoTimestamp).toEpochMilli()
        return ArchivedCallRecord(
            id = id,
            providerCallId = id,
            dateEpochMs = ms,
            rawNumber = "+1415555010$id",
            normalizedNumber = "+1415555010$id",
            countryIso = "US",
            callType = callType,
            durationSeconds = durationSeconds,
            cachedName = null,
            phoneAccountId = "0",
            phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
            featuresMask = 0,
            featureFlags = emptyList(),
            originClassification = OriginClassification.CELLULAR_CANDIDATE,
            isRead = true,
            firstSeenEpochMs = ms,
            lastSyncedEpochMs = ms,
        )
    }

    @Test
    fun `month calendar computes incoming outgoing missed totals, leading weekday offset, and future dates`() {
        val nowMs = Instant.parse("2026-12-14T12:00:00Z").toEpochMilli()
        val records = listOf(
            record(1L, "2026-12-01T10:00:00Z", CallTypeKind.Incoming, 120L),
            record(2L, "2026-12-01T11:00:00Z", CallTypeKind.Outgoing, 60L),
            record(3L, "2026-12-01T12:00:00Z", CallTypeKind.Outgoing, 0L), // attempted out
            record(4L, "2026-12-01T13:00:00Z", CallTypeKind.Missed, 0L),
            record(5L, "2026-12-14T09:00:00Z", CallTypeKind.Incoming, 300L),
            record(6L, "2026-11-28T09:00:00Z", CallTypeKind.Incoming, 200L), // previous month
            record(7L, "2026-12-20T09:00:00Z", CallTypeKind.Incoming, 90L), // future timestamp guard
        )

        val dec = CallingCalendarEngine.build(
            records = records,
            mode = CalendarPeriodMode.MONTH,
            periodOffset = 0,
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
        )

        assertEquals("December 2026", dec.periodTitle)
        assertEquals("Nov", dec.previousLabel)
        assertEquals("Jan '27", dec.nextLabel)
        assertTrue(dec.canNavigatePrevious)
        assertFalse(dec.canNavigateNext)
        assertEquals(2, dec.incomingTotal)
        assertEquals(2, dec.outgoingTotal)
        assertEquals(1, dec.missedTotal)
        assertEquals(5, dec.totalCalls)

        val grid = dec.months.single()
        // Dec 1, 2026 is Tuesday -> Monday-first leading offset = 1
        assertEquals(1, grid.leadingEmptyCount)
        assertEquals(31, grid.days.size)

        val dec1 = grid.days.first { it.date == LocalDate.of(2026, 12, 1) }
        assertEquals(4, dec1.totalCalls)
        assertEquals(2, dec1.completedCalls)
        assertEquals(1, dec1.incomingCount)
        assertEquals(1, dec1.outgoingCompletedCount)
        assertEquals(1, dec1.outgoingAttemptedCount)
        assertEquals(1, dec1.missedCount)
        assertEquals(90L, dec1.averageDurationSeconds)
        assertFalse(dec1.isFuture)

        val dec14 = grid.days.first { it.date == LocalDate.of(2026, 12, 14) }
        assertTrue(dec14.isToday)
        assertEquals(1, dec14.totalCalls)

        val dec20 = grid.days.first { it.date == LocalDate.of(2026, 12, 20) }
        assertTrue(dec20.isFuture)
        assertEquals(0, dec20.totalCalls)

        // Navigate back to November 2026
        val nov = CallingCalendarEngine.build(
            records = records,
            mode = CalendarPeriodMode.MONTH,
            periodOffset = -1,
            nowEpochMs = nowMs,
            zoneId = ZoneOffset.UTC,
        )
        assertTrue(nov.canNavigateNext)
        assertFalse(nov.canNavigatePrevious)
        assertEquals("November 2026", nov.periodTitle)
        assertEquals(1, nov.incomingTotal)
        assertEquals(1, nov.totalCalls)
    }

    @Test
    fun `week and quarter modes group records accurately by local timezone date`() {
        // 2026-12-13T22:30:00Z is Dec 14 01:30 in UTC+03:00!
        val nowMs = Instant.parse("2026-12-14T12:00:00Z").toEpochMilli()
        val zonePlus3 = ZoneId.of("UTC+03:00")
        val records = listOf(
            record(1L, "2026-12-13T22:30:00Z", CallTypeKind.Incoming, 100L),
            record(2L, "2026-10-05T10:00:00Z", CallTypeKind.Outgoing, 50L),
        )

        val week = CallingCalendarEngine.build(
            records = records,
            mode = CalendarPeriodMode.WEEK,
            periodOffset = 0,
            nowEpochMs = nowMs,
            zoneId = zonePlus3,
        )
        assertEquals(7, week.months.single().days.size)
        // Monday Dec 14..Sunday Dec 20 -> record 1 falls in Monday Dec 14 in UTC+3!
        assertEquals(1, week.totalCalls)
        assertEquals(1, week.months.single().days.first().incomingCount)

        assertEquals("Dec 14–20", week.periodTitle)
        assertEquals("Dec 7–13", week.previousLabel)
        assertTrue(week.canNavigatePrevious)

        val quarter = CallingCalendarEngine.build(
            records = records,
            mode = CalendarPeriodMode.QUARTER,
            periodOffset = 0,
            nowEpochMs = nowMs,
            zoneId = zonePlus3,
        )
        assertEquals(3, quarter.months.size)
        assertEquals("Q4 2026", quarter.periodTitle)
        assertEquals(2, quarter.totalCalls)
    }
}
