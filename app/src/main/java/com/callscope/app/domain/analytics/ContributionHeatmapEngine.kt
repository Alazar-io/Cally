package com.callscope.app.domain.analytics

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.domain.model.ArchivedCallRecord
import java.time.DayOfWeek
import java.time.Instant
import java.time.ZoneId

enum class HeatmapTypeFilter(val label: String) {
    ALL("All"),
    INCOMING("Incoming"),
    OUTGOING("Outgoing"),
    MISSED("Missed"),
}

enum class HeatmapIntensityMetric(val label: String) {
    CALLS("Calls"),
    DURATION("Talk Time"),
}

data class WeeklyHourHeatmapSnapshot(
    val countsBySlot: Map<Pair<DayOfWeek, Int>, Int>,
    val durationsBySlot: Map<Pair<DayOfWeek, Int>, Long>,
    val intensityMetric: HeatmapIntensityMetric,
    val maxValue: Long,
    val totalCalls: Int,
    val totalDurationSeconds: Long,
)

object ContributionHeatmapEngine {

    private const val MILLIS_PER_DAY = 86_400_000L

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

    fun computeWeeklyHourMatrix(
        records: List<ArchivedCallRecord>,
        period: AnalyticsPeriod = AnalyticsPeriod.ALL_TIME,
        typeFilter: HeatmapTypeFilter = HeatmapTypeFilter.ALL,
        intensityMetric: HeatmapIntensityMetric = HeatmapIntensityMetric.CALLS,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): WeeklyHourHeatmapSnapshot {
        val windowStart = period.days?.let { days -> nowEpochMs - (days * MILLIS_PER_DAY) }
        val nonFuture = if (windowStart != null) {
            records.filter { it.dateEpochMs in windowStart..nowEpochMs }
        } else {
            records.filter { it.dateEpochMs in 1L..nowEpochMs }
        }

        val filtered = filterRecordsByType(nonFuture, typeFilter)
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

        val effectiveMetric = if (typeFilter == HeatmapTypeFilter.MISSED) {
            HeatmapIntensityMetric.CALLS
        } else {
            intensityMetric
        }

        val maxValue = when (effectiveMetric) {
            HeatmapIntensityMetric.CALLS -> counts.values.maxOrNull()?.toLong() ?: 0L
            HeatmapIntensityMetric.DURATION -> durations.values.maxOrNull() ?: 0L
        }

        return WeeklyHourHeatmapSnapshot(
            countsBySlot = counts,
            durationsBySlot = durations,
            intensityMetric = effectiveMetric,
            maxValue = maxValue,
            totalCalls = filtered.size,
            totalDurationSeconds = totalDuration,
        )
    }
}
