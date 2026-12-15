package com.callscope.app.domain.analytics

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.domain.model.ArchivedCallRecord
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class CalendarPeriodMode(val label: String) {
    WEEK("Week"),
    MONTH("Month"),
    QUARTER("Qtr"),
}

data class CalendarDaySummary(
    val date: LocalDate,
    val isToday: Boolean,
    val isFuture: Boolean,
    val totalCalls: Int,
    val completedCalls: Int,
    val incomingCount: Int,
    val outgoingCompletedCount: Int,
    val outgoingAttemptedCount: Int,
    val missedCount: Int,
    val rejectedBlockedCount: Int,
    val totalDurationSeconds: Long,
    val averageDurationSeconds: Long,
) {
    val outgoingTotalCount: Int get() = outgoingCompletedCount + outgoingAttemptedCount
}

data class CalendarMonthGrid(
    val yearMonth: YearMonth,
    val title: String,
    val leadingEmptyCount: Int,
    val days: List<CalendarDaySummary>,
    val incomingTotal: Int,
    val outgoingTotal: Int,
    val missedTotal: Int,
    val totalCalls: Int,
)

data class CallingCalendarSnapshot(
    val mode: CalendarPeriodMode,
    val periodOffset: Int,
    val periodTitle: String,
    val previousLabel: String,
    val nextLabel: String,
    val canNavigatePrevious: Boolean = true,
    val canNavigateNext: Boolean,
    val incomingTotal: Int,
    val outgoingTotal: Int,
    val missedTotal: Int,
    val totalCalls: Int,
    val totalDurationSeconds: Long,
    val maxDailyCalls: Int,
    val months: List<CalendarMonthGrid>,
    val defaultSelectedDate: LocalDate,
)

/**
 * Pure Kotlin calendar activity aggregator grouping archived cellular calls by local [LocalDate]
 * using the supplied [ZoneId]. Supports Week, Month, and Quarter views with restrained period
 * navigation and strict semantic separation of Incoming, Outgoing (completed vs 0s attempted),
 * and Missed outcomes.
 */
object CallingCalendarEngine {

    private val shortMonthFormatter = DateTimeFormatter.ofPattern("MMM", Locale.US)
    private val monthYearShortFormatter = DateTimeFormatter.ofPattern("MMM ''yy", Locale.US)
    private val monthFullFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
    private val weekRangeSameMonthFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)

    fun build(
        records: List<ArchivedCallRecord>,
        mode: CalendarPeriodMode,
        periodOffset: Int = 0,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): CallingCalendarSnapshot {
        val safeOffset = periodOffset.coerceAtMost(0)
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()

        val recordsByDate: Map<LocalDate, List<ArchivedCallRecord>> = records.groupBy { record ->
            Instant.ofEpochMilli(record.dateEpochMs).atZone(zoneId).toLocalDate()
        }
        val earliestRecordDate = recordsByDate.keys.minOrNull()

        return when (mode) {
            CalendarPeriodMode.WEEK -> buildWeekSnapshot(recordsByDate, earliestRecordDate, today, safeOffset)
            CalendarPeriodMode.MONTH -> buildMonthSnapshot(recordsByDate, earliestRecordDate, today, safeOffset)
            CalendarPeriodMode.QUARTER -> buildQuarterSnapshot(recordsByDate, earliestRecordDate, today, safeOffset)
        }
    }

    private fun buildWeekSnapshot(
        recordsByDate: Map<LocalDate, List<ArchivedCallRecord>>,
        earliestRecordDate: LocalDate?,
        today: LocalDate,
        offset: Int,
    ): CallingCalendarSnapshot {
        val currentWeekMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val targetMonday = currentWeekMonday.plusWeeks(offset.toLong())
        val targetSunday = targetMonday.plusDays(6L)
        val prevMonday = targetMonday.minusWeeks(1L)
        val prevSunday = prevMonday.plusDays(6L)
        val nextMonday = targetMonday.plusWeeks(1L)
        val nextSunday = nextMonday.plusDays(6L)

        val days = (0L..6L).map { idx ->
            buildDaySummary(targetMonday.plusDays(idx), today, recordsByDate)
        }

        val monthGrid = CalendarMonthGrid(
            yearMonth = YearMonth.from(targetMonday),
            title = formatWeekTitle(targetMonday, targetSunday),
            leadingEmptyCount = 0,
            days = days,
            incomingTotal = days.sumOf { it.incomingCount },
            outgoingTotal = days.sumOf { it.outgoingTotalCount },
            missedTotal = days.sumOf { it.missedCount },
            totalCalls = days.sumOf { it.totalCalls },
        )

        val allDays = monthGrid.days
        val canGoPrev = earliestRecordDate?.isBefore(targetMonday) ?: false
        return CallingCalendarSnapshot(
            mode = CalendarPeriodMode.WEEK,
            periodOffset = offset,
            periodTitle = formatWeekTitle(targetMonday, targetSunday),
            previousLabel = formatWeekTitle(prevMonday, prevSunday),
            nextLabel = formatWeekTitle(nextMonday, nextSunday),
            canNavigatePrevious = canGoPrev,
            canNavigateNext = offset < 0,
            incomingTotal = monthGrid.incomingTotal,
            outgoingTotal = monthGrid.outgoingTotal,
            missedTotal = monthGrid.missedTotal,
            totalCalls = monthGrid.totalCalls,
            totalDurationSeconds = allDays.sumOf { it.totalDurationSeconds },
            maxDailyCalls = allDays.maxOfOrNull { it.totalCalls } ?: 0,
            months = listOf(monthGrid),
            defaultSelectedDate = pickDefaultSelectedDate(allDays, today),
        )
    }

    private fun buildMonthSnapshot(
        recordsByDate: Map<LocalDate, List<ArchivedCallRecord>>,
        earliestRecordDate: LocalDate?,
        today: LocalDate,
        offset: Int,
    ): CallingCalendarSnapshot {
        val currentYm = YearMonth.from(today)
        val targetYm = currentYm.plusMonths(offset.toLong())
        val prevYm = targetYm.minusMonths(1L)
        val nextYm = targetYm.plusMonths(1L)

        val monthGrid = buildMonthGrid(targetYm, today, recordsByDate)
        val allDays = monthGrid.days
        val canGoPrev = earliestRecordDate?.isBefore(targetYm.atDay(1)) ?: false

        return CallingCalendarSnapshot(
            mode = CalendarPeriodMode.MONTH,
            periodOffset = offset,
            periodTitle = monthFullFormatter.format(targetYm),
            previousLabel = formatNavMonthLabel(prevYm, targetYm.year),
            nextLabel = formatNavMonthLabel(nextYm, targetYm.year),
            canNavigatePrevious = canGoPrev,
            canNavigateNext = offset < 0,
            incomingTotal = monthGrid.incomingTotal,
            outgoingTotal = monthGrid.outgoingTotal,
            missedTotal = monthGrid.missedTotal,
            totalCalls = monthGrid.totalCalls,
            totalDurationSeconds = allDays.sumOf { it.totalDurationSeconds },
            maxDailyCalls = allDays.maxOfOrNull { it.totalCalls } ?: 0,
            months = listOf(monthGrid),
            defaultSelectedDate = pickDefaultSelectedDate(allDays, today),
        )
    }

    private fun buildQuarterSnapshot(
        recordsByDate: Map<LocalDate, List<ArchivedCallRecord>>,
        earliestRecordDate: LocalDate?,
        today: LocalDate,
        offset: Int,
    ): CallingCalendarSnapshot {
        val currentQuarterStartMonth = ((today.monthValue - 1) / 3) * 3 + 1
        val currentQuarterStartYm = YearMonth.of(today.year, currentQuarterStartMonth)
        val targetStartYm = currentQuarterStartYm.plusMonths(offset.toLong() * 3L)

        val targetMonths = (0L..2L).map { m ->
            buildMonthGrid(targetStartYm.plusMonths(m), today, recordsByDate)
        }

        val quarterNum = ((targetStartYm.monthValue - 1) / 3) + 1
        val prevStart = targetStartYm.minusMonths(3L)
        val nextStart = targetStartYm.plusMonths(3L)
        val prevQ = ((prevStart.monthValue - 1) / 3) + 1
        val nextQ = ((nextStart.monthValue - 1) / 3) + 1

        val allDays = targetMonths.flatMap { it.days }
        val canGoPrev = earliestRecordDate?.isBefore(targetStartYm.atDay(1)) ?: false
        return CallingCalendarSnapshot(
            mode = CalendarPeriodMode.QUARTER,
            periodOffset = offset,
            periodTitle = "Q$quarterNum ${targetStartYm.year}",
            previousLabel = "Q$prevQ '${(prevStart.year % 100).toString().padStart(2, '0')}",
            nextLabel = "Q$nextQ '${(nextStart.year % 100).toString().padStart(2, '0')}",
            canNavigatePrevious = canGoPrev,
            canNavigateNext = offset < 0,
            incomingTotal = targetMonths.sumOf { it.incomingTotal },
            outgoingTotal = targetMonths.sumOf { it.outgoingTotal },
            missedTotal = targetMonths.sumOf { it.missedTotal },
            totalCalls = targetMonths.sumOf { it.totalCalls },
            totalDurationSeconds = allDays.sumOf { it.totalDurationSeconds },
            maxDailyCalls = allDays.maxOfOrNull { it.totalCalls } ?: 0,
            months = targetMonths,
            defaultSelectedDate = pickDefaultSelectedDate(allDays, today),
        )
    }

    private fun buildMonthGrid(
        ym: YearMonth,
        today: LocalDate,
        recordsByDate: Map<LocalDate, List<ArchivedCallRecord>>,
    ): CalendarMonthGrid {
        val firstDay = ym.atDay(1)
        val leadingEmpty = firstDay.dayOfWeek.value - 1 // Monday=0 .. Sunday=6
        val days = (1..ym.lengthOfMonth()).map { dayOfMonth ->
            buildDaySummary(ym.atDay(dayOfMonth), today, recordsByDate)
        }
        return CalendarMonthGrid(
            yearMonth = ym,
            title = monthFullFormatter.format(ym),
            leadingEmptyCount = leadingEmpty,
            days = days,
            incomingTotal = days.sumOf { it.incomingCount },
            outgoingTotal = days.sumOf { it.outgoingTotalCount },
            missedTotal = days.sumOf { it.missedCount },
            totalCalls = days.sumOf { it.totalCalls },
        )
    }

    private fun buildDaySummary(
        date: LocalDate,
        today: LocalDate,
        recordsByDate: Map<LocalDate, List<ArchivedCallRecord>>,
    ): CalendarDaySummary {
        val isFuture = date.isAfter(today)
        val dayRecords = if (isFuture) emptyList() else recordsByDate[date].orEmpty()
        val breakdown = CallAnalyticsEngine.computeBreakdown(dayRecords)
        return CalendarDaySummary(
            date = date,
            isToday = date == today,
            isFuture = isFuture,
            totalCalls = breakdown.totalCalls,
            completedCalls = breakdown.completedCalls,
            incomingCount = breakdown.incomingTotalCount,
            outgoingCompletedCount = breakdown.outgoingCompletedCount,
            outgoingAttemptedCount = breakdown.outgoingAttemptedCount,
            missedCount = breakdown.missedCount,
            rejectedBlockedCount = breakdown.rejectedCount + breakdown.blockedCount,
            totalDurationSeconds = breakdown.totalDurationSeconds,
            averageDurationSeconds = breakdown.averageCompletedDurationSeconds,
        )
    }

    private fun pickDefaultSelectedDate(days: List<CalendarDaySummary>, today: LocalDate): LocalDate {
        val todayMatch = days.firstOrNull { it.date == today }
        if (todayMatch != null && todayMatch.totalCalls > 0) return todayMatch.date
        val latestActive = days.lastOrNull { !it.isFuture && it.totalCalls > 0 }
        if (latestActive != null) return latestActive.date
        return todayMatch?.date ?: days.firstOrNull { !it.isFuture }?.date ?: days.first().date
    }

    private fun formatWeekTitle(start: LocalDate, end: LocalDate): String {
        val startStr = weekRangeSameMonthFormatter.format(start)
        val endStr = if (start.month == end.month) {
            end.dayOfMonth.toString()
        } else {
            weekRangeSameMonthFormatter.format(end)
        }
        return "$startStr–$endStr"
    }

    private fun formatNavMonthLabel(ym: YearMonth, referenceYear: Int): String {
        return if (ym.year == referenceYear) {
            shortMonthFormatter.format(ym)
        } else {
            monthYearShortFormatter.format(ym)
        }
    }
}
