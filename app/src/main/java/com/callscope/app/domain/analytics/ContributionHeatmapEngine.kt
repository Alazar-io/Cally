package com.callscope.app.domain.analytics

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.domain.model.ArchivedCallRecord
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

enum class HeatmapTypeFilter(val label: String) {
    ALL("All Calls"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MISSED("Missed"),
}

enum class HeatmapIntensityMetric(val label: String) {
    CALLS("Call Count"),
    DURATION("Talk Time"),
}

sealed interface HeatmapRangeFilter {
    val label: String

    data object Last30Days : HeatmapRangeFilter {
        override val label: String = "Last 30D"
    }

    data object Last90Days : HeatmapRangeFilter {
        override val label: String = "Last 90D"
    }

    data object Last6Months : HeatmapRangeFilter {
        override val label: String = "Last 6M"
    }

    data object Last12Months : HeatmapRangeFilter {
        override val label: String = "Last 12M"
    }

    data class Year(val year: Int) : HeatmapRangeFilter {
        override val label: String = year.toString()
    }

    data object AllTime : HeatmapRangeFilter {
        override val label: String = "Entire Archive"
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
    val intensityMetric: HeatmapIntensityMetric,
    val availableYears: List<Int>,
    val earliestArchiveDate: LocalDate?,
    val latestArchiveDate: LocalDate?,
    val weeks: List<ContributionWeekColumn>,
    val totalCalls: Int,
    val totalDurationSeconds: Long,
    val activeDays: Int,
    val longestStreakDays: Int,
    val maxCellValue: Long,
    val defaultSelectedDate: LocalDate?,
)

data class WeeklyHourHeatmapSnapshot(
    val countsBySlot: Map<Pair<DayOfWeek, Int>, Int>,
    val durationsBySlot: Map<Pair<DayOfWeek, Int>, Long>,
    val intensityMetric: HeatmapIntensityMetric,
    val maxValue: Long,
    val totalCalls: Int,
    val totalDurationSeconds: Long,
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
        rangeFilter: HeatmapRangeFilter = HeatmapRangeFilter.AllTime,
        typeFilter: HeatmapTypeFilter = HeatmapTypeFilter.ALL,
        intensityMetric: HeatmapIntensityMetric = HeatmapIntensityMetric.CALLS,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): ContributionHeatmapSnapshot {
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val nonFutureRecords = records.filter { it.dateEpochMs in 1L..nowEpochMs }
        val availableYears = extractAvailableYears(nonFutureRecords, zoneId)
        val allDates = nonFutureRecords.map { Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).toLocalDate() }
        val earliestArchiveDate = allDates.minOrNull()
        val latestArchiveDate = allDates.maxOrNull()

        val filtered = filterRecordsByType(nonFutureRecords, typeFilter)

        val (rangeStart, rangeEnd) = when (rangeFilter) {
            HeatmapRangeFilter.Last30Days -> {
                today.minusDays(29L) to today
            }

            HeatmapRangeFilter.Last90Days -> {
                today.minusDays(89L) to today
            }

            HeatmapRangeFilter.Last6Months -> {
                today.minusWeeks(26).with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) to today
            }

            HeatmapRangeFilter.Last12Months -> {
                today.minusWeeks(52).with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY)) to today
            }

            is HeatmapRangeFilter.Year -> {
                val jan1 = LocalDate.of(rangeFilter.year, 1, 1)
                val dec31 = LocalDate.of(rangeFilter.year, 12, 31)
                val clampedEnd = if (dec31.isAfter(today)) today else dec31
                jan1 to clampedEnd
            }

            HeatmapRangeFilter.AllTime -> {
                // Start cleanly at the 1st of the earliest call's month so every recorded month renders cleanly without phantom prior months
                val start = (earliestArchiveDate ?: today.minusMonths(2)).withDayOfMonth(1)
                start to today
            }
        }

        val gridStartMonday = rangeStart.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val gridEndMonday = rangeEnd.with(java.time.temporal.TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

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
        val maxCellValue = when (intensityMetric) {
            HeatmapIntensityMetric.CALLS -> activeCells.maxOfOrNull { it.callCount.toLong() } ?: 0L
            HeatmapIntensityMetric.DURATION -> activeCells.maxOfOrNull { it.totalDurationSeconds } ?: 0L
        }
        val longestStreak = computeLongestStreak(activeCells.map { it.date }.sorted())
        val defaultSelected = when (intensityMetric) {
            HeatmapIntensityMetric.CALLS -> activeCells.maxWithOrNull(
                compareBy<ContributionDayCell> { it.callCount }.thenBy { it.totalDurationSeconds },
            )

            HeatmapIntensityMetric.DURATION -> activeCells.maxWithOrNull(
                compareBy<ContributionDayCell> { it.totalDurationSeconds }.thenBy { it.callCount },
            )
        }?.date ?: weeks.lastOrNull()?.days?.lastOrNull { it.isInRange && !it.isFuture }?.date

        return ContributionHeatmapSnapshot(
            rangeFilter = rangeFilter,
            typeFilter = typeFilter,
            intensityMetric = intensityMetric,
            availableYears = availableYears,
            earliestArchiveDate = earliestArchiveDate,
            latestArchiveDate = latestArchiveDate,
            weeks = weeks,
            totalCalls = totalCalls,
            totalDurationSeconds = totalDuration,
            activeDays = activeCells.size,
            longestStreakDays = longestStreak,
            maxCellValue = maxCellValue,
            defaultSelectedDate = defaultSelected,
        )
    }

    fun computeWeeklyHourMatrix(
        records: List<ArchivedCallRecord>,
        rangeFilter: HeatmapRangeFilter = HeatmapRangeFilter.AllTime,
        typeFilter: HeatmapTypeFilter = HeatmapTypeFilter.ALL,
        intensityMetric: HeatmapIntensityMetric = HeatmapIntensityMetric.CALLS,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): WeeklyHourHeatmapSnapshot {
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val nonFuture = records.filter { it.dateEpochMs in 1L..nowEpochMs }
        val scopedByRange = when (rangeFilter) {
            HeatmapRangeFilter.Last30Days -> {
                val minDate = today.minusDays(29L)
                nonFuture.filter { !Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).toLocalDate().isBefore(minDate) }
            }

            HeatmapRangeFilter.Last90Days -> {
                val minDate = today.minusDays(89L)
                nonFuture.filter { !Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).toLocalDate().isBefore(minDate) }
            }

            HeatmapRangeFilter.Last6Months -> {
                val minDate = today.minusMonths(6L)
                nonFuture.filter { !Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).toLocalDate().isBefore(minDate) }
            }

            HeatmapRangeFilter.Last12Months -> {
                val minDate = today.minusMonths(12L)
                nonFuture.filter { !Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).toLocalDate().isBefore(minDate) }
            }

            is HeatmapRangeFilter.Year -> nonFuture.filter {
                Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).year == rangeFilter.year
            }

            HeatmapRangeFilter.AllTime -> nonFuture
        }

        val filtered = filterRecordsByType(scopedByRange, typeFilter)
        val counts = mutableMapOf<Pair<DayOfWeek, Int>, Int>()
        val durations = mutableMapOf<Pair<DayOfWeek, Int>, Long>()
        var totalDuration = 0L

        for (record in filtered) {
            val zdt = Instant.ofEpochMilli(record.dateEpochMs).atZone(zoneId)
            val key = zdt.dayOfWeek to zdt.hour
            counts[key] = (counts[key] ?: 0) + 1
            if (CallAnalyticsEngine.isCompletedConversation(record)) {
                durations[key] = (durations[key] ?: 0L) + record.durationSeconds
                totalDuration += record.durationSeconds
            }
        }

        val maxValue = when (intensityMetric) {
            HeatmapIntensityMetric.CALLS -> counts.values.maxOrNull()?.toLong() ?: 0L
            HeatmapIntensityMetric.DURATION -> durations.values.maxOrNull() ?: 0L
        }

        return WeeklyHourHeatmapSnapshot(
            countsBySlot = counts,
            durationsBySlot = durations,
            intensityMetric = intensityMetric,
            maxValue = maxValue,
            totalCalls = filtered.size,
            totalDurationSeconds = totalDuration,
        )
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
