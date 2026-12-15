package com.callscope.app.domain.analytics

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.domain.model.ArchivedCallRecord
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters
import java.util.Locale

enum class HeatmapTypeFilter(val label: String) {
    ALL("All Calls"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MISSED("Missed"),
}

sealed interface HeatmapRangeFilter {
    val label: String

    data object Last3Months : HeatmapRangeFilter {
        override val label: String = "3M"
    }

    data object Last6Months : HeatmapRangeFilter {
        override val label: String = "6M"
    }

    data object Last12Months : HeatmapRangeFilter {
        override val label: String = "1Y"
    }

    data class Year(val year: Int) : HeatmapRangeFilter {
        override val label: String = year.toString()
    }

    data object AllTime : HeatmapRangeFilter {
        override val label: String = "Full"
    }
}

data class ContributionDayCell(
    val date: LocalDate,
    val callCount: Int,
    val totalDurationSeconds: Long,
    val isFuture: Boolean,
    val isInRange: Boolean,
)

data class ContributionWeekColumn(
    val weekStartMonday: LocalDate,
    val monthHeaderLabel: String?,
    val days: List<ContributionDayCell>,
)

data class ContributionHeatmapSnapshot(
    val rangeFilter: HeatmapRangeFilter,
    val typeFilter: HeatmapTypeFilter,
    val availableYears: List<Int>,
    val weeks: List<ContributionWeekColumn>,
    val totalCalls: Int,
    val totalDurationSeconds: Long,
    val activeDays: Int,
    val longestStreakDays: Int,
    val maxDailyCalls: Int,
    val defaultSelectedDate: LocalDate?,
)

object ContributionHeatmapEngine {

    private val shortMonthFormatter = DateTimeFormatter.ofPattern("MMM", Locale.US)

    fun extractAvailableYears(
        records: List<ArchivedCallRecord>,
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): List<Int> {
        return records
            .asSequence()
            .filter { it.dateEpochMs > 0L }
            .map { Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).year }
            .distinct()
            .sortedDescending()
            .toList()
    }

    fun filterRecordsByType(
        records: List<ArchivedCallRecord>,
        typeFilter: HeatmapTypeFilter,
    ): List<ArchivedCallRecord> {
        return when (typeFilter) {
            HeatmapTypeFilter.ALL -> records
            HeatmapTypeFilter.INCOMING -> records.filter {
                it.callType == CallTypeKind.Incoming || it.callType == CallTypeKind.AnsweredExternally
            }

            HeatmapTypeFilter.OUTGOING -> records.filter { it.callType == CallTypeKind.Outgoing }
            HeatmapTypeFilter.MISSED -> records.filter {
                it.callType == CallTypeKind.Missed || it.callType == CallTypeKind.Rejected
            }
        }
    }

    fun computeContributionGrid(
        records: List<ArchivedCallRecord>,
        rangeFilter: HeatmapRangeFilter = HeatmapRangeFilter.Last12Months,
        typeFilter: HeatmapTypeFilter = HeatmapTypeFilter.ALL,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ContributionHeatmapSnapshot {
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val availableYears = extractAvailableYears(records, zoneId)
        val nonFutureRecords = records.filter { it.dateEpochMs in 1L..nowEpochMs }
        val filtered = filterRecordsByType(nonFutureRecords, typeFilter)

        val (rangeStart, rangeEnd) = when (rangeFilter) {
            HeatmapRangeFilter.Last3Months -> {
                val start = today.minusWeeks(13).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                start to today
            }

            HeatmapRangeFilter.Last6Months -> {
                val start = today.minusWeeks(26).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                start to today
            }

            HeatmapRangeFilter.Last12Months -> {
                val end = today
                val start = today.minusWeeks(52).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                start to end
            }

            is HeatmapRangeFilter.Year -> {
                val jan1 = LocalDate.of(rangeFilter.year, 1, 1)
                val dec31 = LocalDate.of(rangeFilter.year, 12, 31)
                val clampedEnd = if (dec31.isAfter(today)) today else dec31
                jan1 to clampedEnd
            }

            HeatmapRangeFilter.AllTime -> {
                val earliest = filtered
                    .minOfOrNull { Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).toLocalDate() }
                    ?: nonFutureRecords.minOfOrNull {
                        Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).toLocalDate()
                    }
                    ?: today.minusWeeks(12)
                val safeStart = if (ChronoUnit.WEEKS.between(earliest, today) < 12L) {
                    today.minusWeeks(12).with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
                } else {
                    earliest
                }
                safeStart to today
            }
        }

        val gridStartMonday = rangeStart.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val gridEndMonday = rangeEnd.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        val byDate = filtered
            .map { Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).toLocalDate() to it }
            .filter { (date, _) -> !date.isBefore(rangeStart) && !date.isAfter(rangeEnd) }
            .groupBy({ it.first }, { it.second })

        val weeks = mutableListOf<ContributionWeekColumn>()
        var cursorMonday = gridStartMonday
        var lastLabeledMonthKey: Pair<Int, Int>? = null

        while (!cursorMonday.isAfter(gridEndMonday)) {
            val days = (0L..6L).map { offset ->
                val date = cursorMonday.plusDays(offset)
                val inRange = !date.isBefore(rangeStart) && !date.isAfter(rangeEnd)
                val isFuture = date.isAfter(today)
                val dayRecords = if (inRange && !isFuture) byDate[date].orEmpty() else emptyList()
                val completedDuration = dayRecords
                    .filter { CallAnalyticsEngine.isCompletedConversation(it) }
                    .sumOf { it.durationSeconds }
                ContributionDayCell(
                    date = date,
                    callCount = dayRecords.size,
                    totalDurationSeconds = completedDuration,
                    isFuture = isFuture,
                    isInRange = inRange,
                )
            }

            // Label a month column at the week containing the 1st of that month (or the first visible in-range week)
            val firstInRangeDay = days.firstOrNull { it.isInRange && !it.isFuture }
            val monthAnchorDay = days.firstOrNull { it.isInRange && !it.isFuture && it.date.dayOfMonth == 1 }
                ?: if (weeks.isEmpty()) firstInRangeDay else null

            val monthLabel = monthAnchorDay?.date?.let { d ->
                val key = d.year to d.monthValue
                if (key != lastLabeledMonthKey) {
                    lastLabeledMonthKey = key
                    shortMonthFormatter.format(d)
                } else {
                    null
                }
            }

            weeks += ContributionWeekColumn(
                weekStartMonday = cursorMonday,
                monthHeaderLabel = monthLabel,
                days = days,
            )
            cursorMonday = cursorMonday.plusWeeks(1)
        }

        val activeCells = weeks.asSequence()
            .flatMap { it.days.asSequence() }
            .filter { it.isInRange && !it.isFuture && it.callCount > 0 }
            .toList()

        val totalCalls = activeCells.sumOf { it.callCount }
        val totalDuration = activeCells.sumOf { it.totalDurationSeconds }
        val maxDailyCalls = activeCells.maxOfOrNull { it.callCount } ?: 0
        val longestStreak = computeLongestStreak(activeCells.map { it.date }.sorted())
        val defaultSelected = activeCells
            .maxWithOrNull(compareBy<ContributionDayCell> { it.callCount }.thenBy { it.totalDurationSeconds })
            ?.date
            ?: weeks.lastOrNull()?.days?.lastOrNull { it.isInRange && !it.isFuture }?.date

        return ContributionHeatmapSnapshot(
            rangeFilter = rangeFilter,
            typeFilter = typeFilter,
            availableYears = availableYears,
            weeks = weeks,
            totalCalls = totalCalls,
            totalDurationSeconds = totalDuration,
            activeDays = activeCells.size,
            longestStreakDays = longestStreak,
            maxDailyCalls = maxDailyCalls,
            defaultSelectedDate = defaultSelected,
        )
    }

    fun computeWeeklyHourMatrix(
        records: List<ArchivedCallRecord>,
        period: AnalyticsPeriod,
        typeFilter: HeatmapTypeFilter,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): Pair<Map<Pair<DayOfWeek, Int>, Int>, Int> {
        val windowStart = period.days?.let { days -> nowEpochMs - (days * 86_400_000L) }
        val scoped = if (windowStart != null) {
            records.filter { it.dateEpochMs in windowStart..nowEpochMs }
        } else {
            records.filter { it.dateEpochMs in 1L..nowEpochMs }
        }
        val filtered = filterRecordsByType(scoped, typeFilter)
        val counts = mutableMapOf<Pair<DayOfWeek, Int>, Int>()
        for (record in filtered) {
            val zdt = Instant.ofEpochMilli(record.dateEpochMs).atZone(zoneId)
            val key = zdt.dayOfWeek to zdt.hour
            counts[key] = (counts[key] ?: 0) + 1
        }
        val maxCount = counts.values.maxOrNull() ?: 0
        return counts to maxCount
    }

    private fun computeLongestStreak(sortedActiveDates: List<LocalDate>): Int {
        if (sortedActiveDates.isEmpty()) return 0
        var best = 1
        var current = 1
        for (i in 1 until sortedActiveDates.size) {
            val prev = sortedActiveDates[i - 1]
            val curr = sortedActiveDates[i]
            if (prev.plusDays(1L) == curr) {
                current++
                if (current > best) best = current
            } else if (curr != prev) {
                current = 1
            }
        }
        return best
    }
}
