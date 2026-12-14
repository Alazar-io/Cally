package com.callscope.app.domain.analytics

import com.callscope.app.domain.model.ArchivedCallRecord
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

enum class AnalyticsPeriod(val label: String, val days: Long?) {
    SEVEN_DAYS("7D", 7L),
    THIRTY_DAYS("30D", 30L),
    NINETY_DAYS("90D", 90L),
    ALL_TIME("All", null),
}

data class CallBreakdown(
    val totalCalls: Int,
    val completedCalls: Int,
    val incomingCompletedCount: Int,
    val incomingZeroDurationCount: Int,
    val outgoingCompletedCount: Int,
    val outgoingAttemptedCount: Int,
    val missedCount: Int,
    val rejectedCount: Int,
    val blockedCount: Int,
    val otherCount: Int,
    val totalDurationSeconds: Long,
    val averageCompletedDurationSeconds: Long,
    val longestCallSeconds: Long,
) {
    val incomingTotalCount: Int get() = incomingCompletedCount + incomingZeroDurationCount
    val outgoingTotalCount: Int get() = outgoingCompletedCount + outgoingAttemptedCount
}

data class PeriodComparison(
    val currentCalls: Int,
    val previousCalls: Int,
    val callCountDeltaPercent: Int?,
    val currentDurationSeconds: Long,
    val previousDurationSeconds: Long,
    val durationDeltaPercent: Int?,
)

data class TrendBucket(
    val label: String,
    val callCount: Int,
    val completedCount: Int,
    val totalDurationSeconds: Long,
)

data class WeekdayBucket(
    val dayOfWeek: DayOfWeek,
    val shortLabel: String,
    val callCount: Int,
    val totalDurationSeconds: Long,
)

data class HourBucket(
    val hour: Int,
    val callCount: Int,
    val totalDurationSeconds: Long,
)

data class TopContactMetric(
    val key: String,
    val displayName: String,
    val rawNumber: String,
    val hasContactName: Boolean,
    val callCount: Int,
    val completedCount: Int,
    val totalDurationSeconds: Long,
)

data class CallAnalyticsSnapshot(
    val period: AnalyticsPeriod,
    val breakdown: CallBreakdown,
    val comparison: PeriodComparison?,
    val weeklyTrends: List<TrendBucket>,
    val monthlyTrends: List<TrendBucket>,
    val weekdayActivity: List<WeekdayBucket>,
    val hourActivity: List<HourBucket>,
    val heatmapCounts: Map<Pair<DayOfWeek, Int>, Int>,
    val maxHeatmapCount: Int,
    val topContactsByCount: List<TopContactMetric>,
    val topContactsByDuration: List<TopContactMetric>,
    val busiestDay: LocalDate?,
    val activeMonth: YearMonth?,
)

data class WeeklyDayBucket(
    val date: LocalDate,
    val letterLabel: String,
    val shortDayName: String,
    val callCount: Int,
    val totalDurationSeconds: Long,
    val incomingCount: Int = 0,
    val outgoingCount: Int = 0,
    val missedCount: Int = 0,
    val incomingDurationSeconds: Long = 0L,
    val outgoingDurationSeconds: Long = 0L,
    val topContacts: List<TopContactMetric> = emptyList(),
    val records: List<ArchivedCallRecord> = emptyList(),
)

data class WeeklyReportSnapshot(
    val isoWeekNumber: Int,
    val weekPillLabel: String,
    val dateRangeLabel: String,
    val dailyBuckets: List<WeeklyDayBucket>,
    val totalDurationSeconds: Long,
    val dailyAverageDurationSeconds: Long,
    val totalCalls: Int,
    val incomingDurationSeconds: Long,
    val outgoingDurationSeconds: Long,
    val incomingCount: Int,
    val outgoingCount: Int,
    val missedCount: Int,
    val previousWeeksAverageDurationSeconds: Long,
    val topContacts: List<TopContactMetric> = emptyList(),
)
