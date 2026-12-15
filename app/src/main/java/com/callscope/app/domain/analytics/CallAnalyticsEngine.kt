package com.callscope.app.domain.analytics

import com.callscope.app.core.util.PhoneNumberMasker
import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.domain.model.ArchivedCallRecord
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.time.temporal.TemporalAdjusters
import java.time.temporal.WeekFields
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Pure, deterministic analytics engine operating over archived Room records.
 * Follows PROJECT_SPEC Section 5:
 * - Outgoing calls with 0s duration are counted as attempted, NOT completed conversations.
 * - Missed, rejected, and blocked calls never contribute to completed duration.
 * - Averages divide by eligible completed calls only (0 when none exist).
 * - Local calendar grouping uses [zoneId] while preserving original epoch timestamps.
 */
object CallAnalyticsEngine {

    private val weekLabelFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
    private val weekLongDateFormatter = DateTimeFormatter.ofPattern("d MMMM", Locale.US)
    private val monthLabelFormatter = DateTimeFormatter.ofPattern("MMM yy", Locale.US)

    fun computeWeeklyReports(
        records: List<ArchivedCallRecord>,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        weeksCount: Int = 4,
        maskNumbersForTopList: Boolean = true,
        contactKeySelector: ((ArchivedCallRecord) -> ContactGroupIdentity)? = null,
    ): List<WeeklyReportSnapshot> {
        val today = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        val currentWeekMonday = today.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        val byDate = records
            .filter { it.dateEpochMs <= nowEpochMs }
            .groupBy { Instant.ofEpochMilli(it.dateEpochMs).atZone(zoneId).toLocalDate() }

        val isoFields = WeekFields.ISO
        // Build (weeksCount + 3) weeks so each of the returned weeks knows its prior 3 weeks' average
        val allCount = weeksCount + 3
        val rawWeeks = (allCount - 1 downTo 0).map { offset ->
            val monday = currentWeekMonday.minusWeeks(offset.toLong())
            val sunday = monday.plusDays(6L)
            val weekNum = monday.get(isoFields.weekOfWeekBasedYear())

            val dailyBuckets = (0L..6L).map { d ->
                val date = monday.plusDays(d)
                val dayRecords = if (date.isAfter(today)) {
                    emptyList()
                } else {
                    byDate[date].orEmpty().sortedByDescending { it.dateEpochMs }
                }
                val dayBreakdown = computeBreakdown(dayRecords)
                val dayInDuration = dayRecords
                    .filter { it.callType == CallTypeKind.Incoming && it.durationSeconds > 0L }
                    .sumOf { it.durationSeconds }
                val dayOutDuration = dayRecords
                    .filter { it.callType == CallTypeKind.Outgoing && it.durationSeconds > 0L }
                    .sumOf { it.durationSeconds }
                val dayTopContacts = if (dayRecords.isNotEmpty()) {
                    buildTopContacts(
                        records = dayRecords,
                        maskNumbersForTopList = maskNumbersForTopList,
                        contactKeySelector = contactKeySelector,
                    ).sortedWith(
                        compareByDescending<TopContactMetric> { it.totalDurationSeconds }
                            .thenByDescending { it.callCount },
                    )
                } else {
                    emptyList()
                }
                val shortName = date.dayOfWeek.name.take(3).lowercase(Locale.US)
                    .replaceFirstChar { it.titlecase(Locale.US) }
                WeeklyDayBucket(
                    date = date,
                    letterLabel = shortName.take(1),
                    shortDayName = shortName,
                    callCount = dayRecords.size,
                    totalDurationSeconds = dayBreakdown.totalDurationSeconds,
                    incomingCount = dayBreakdown.incomingTotalCount,
                    outgoingCount = dayBreakdown.outgoingTotalCount,
                    missedCount = dayBreakdown.missedCount,
                    incomingDurationSeconds = dayInDuration,
                    outgoingDurationSeconds = dayOutDuration,
                    topContacts = dayTopContacts,
                    records = dayRecords,
                )
            }

            val weekRecords = dailyBuckets.flatMap { it.records }
            val breakdown = computeBreakdown(weekRecords)
            val incomingDuration = weekRecords
                .filter { it.callType == CallTypeKind.Incoming && it.durationSeconds > 0L }
                .sumOf { it.durationSeconds }
            val outgoingDuration = weekRecords
                .filter { it.callType == CallTypeKind.Outgoing && it.durationSeconds > 0L }
                .sumOf { it.durationSeconds }
            val weekTopContacts = if (weekRecords.isNotEmpty()) {
                buildTopContacts(
                    records = weekRecords,
                    maskNumbersForTopList = maskNumbersForTopList,
                    contactKeySelector = contactKeySelector,
                ).sortedWith(
                    compareByDescending<TopContactMetric> { it.totalDurationSeconds }
                        .thenByDescending { it.callCount },
                )
            } else {
                emptyList()
            }
            val elapsedDays = if (monday == currentWeekMonday) {
                today.dayOfWeek.value.coerceIn(1, 7)
            } else {
                7
            }

            val rangeText = "${weekLongDateFormatter.format(monday)} – ${weekLongDateFormatter.format(sunday)} (Week $weekNum)"
            WeeklyReportSnapshot(
                isoWeekNumber = weekNum,
                weekPillLabel = "W$weekNum",
                dateRangeLabel = rangeText,
                dailyBuckets = dailyBuckets,
                totalDurationSeconds = breakdown.totalDurationSeconds,
                dailyAverageDurationSeconds = breakdown.totalDurationSeconds / elapsedDays,
                totalCalls = breakdown.totalCalls,
                incomingDurationSeconds = incomingDuration,
                outgoingDurationSeconds = outgoingDuration,
                incomingCount = breakdown.incomingTotalCount,
                outgoingCount = breakdown.outgoingTotalCount,
                missedCount = breakdown.missedCount,
                previousWeeksAverageDurationSeconds = 0L,
                topContacts = weekTopContacts,
            )
        }

        return rawWeeks.drop(3).mapIndexed { idx, snap ->
            val priorThree = rawWeeks.subList(idx, idx + 3)
            val avgPrior = priorThree.sumOf { it.totalDurationSeconds } / 3L
            snap.copy(previousWeeksAverageDurationSeconds = avgPrior)
        }
    }

    fun compute(
        records: List<ArchivedCallRecord>,
        period: AnalyticsPeriod,
        nowEpochMs: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
        maskNumbersForTopList: Boolean = true,
        contactKeySelector: ((ArchivedCallRecord) -> ContactGroupIdentity)? = null,
    ): CallAnalyticsSnapshot {
        val windowStartMs = period.days?.let { days ->
            nowEpochMs - (days * MILLIS_PER_DAY)
        }

        val currentRecords = if (windowStartMs != null) {
            records.filter { it.dateEpochMs in windowStartMs..nowEpochMs }
        } else {
            records
        }

        val currentBreakdown = computeBreakdown(currentRecords)

        val comparison = period.days?.let { days ->
            val currentStart = windowStartMs ?: 0L
            val previousStart = currentStart - (days * MILLIS_PER_DAY)
            val previousRecords = records.filter {
                it.dateEpochMs >= previousStart && it.dateEpochMs < currentStart
            }
            val prevBreakdown = computeBreakdown(previousRecords)
            PeriodComparison(
                currentCalls = currentBreakdown.totalCalls,
                previousCalls = prevBreakdown.totalCalls,
                callCountDeltaPercent = computeDeltaPercent(
                    current = currentBreakdown.totalCalls.toLong(),
                    previous = prevBreakdown.totalCalls.toLong(),
                ),
                currentDurationSeconds = currentBreakdown.totalDurationSeconds,
                previousDurationSeconds = prevBreakdown.totalDurationSeconds,
                durationDeltaPercent = computeDeltaPercent(
                    current = currentBreakdown.totalDurationSeconds,
                    previous = prevBreakdown.totalDurationSeconds,
                ),
            )
        }

        val localized = currentRecords.map { record ->
            val zdt = Instant.ofEpochMilli(record.dateEpochMs).atZone(zoneId)
            LocalizedRecord(
                record = record,
                date = zdt.toLocalDate(),
                dayOfWeek = zdt.dayOfWeek,
                hour = zdt.hour,
                yearMonth = YearMonth.from(zdt),
            )
        }

        val weeklyTrends = buildWeeklyTrends(localized, nowEpochMs, zoneId)
        val monthlyTrends = buildMonthlyTrends(localized, nowEpochMs, zoneId)
        val weekdayActivity = buildWeekdayActivity(localized)
        val hourActivity = buildHourActivity(localized)

        val heatmapCounts = mutableMapOf<Pair<DayOfWeek, Int>, Int>()
        for (item in localized) {
            val key = item.dayOfWeek to item.hour
            heatmapCounts[key] = (heatmapCounts[key] ?: 0) + 1
        }
        val maxHeatmapCount = heatmapCounts.values.maxOrNull() ?: 0

        val topMetrics = buildTopContacts(
            records = currentRecords,
            maskNumbersForTopList = maskNumbersForTopList,
            contactKeySelector = contactKeySelector,
        )

        val busiestDayEntry = localized
            .groupBy { it.date }
            .entries
            .maxWithOrNull(
                compareBy<Map.Entry<LocalDate, List<LocalizedRecord>>> { entry ->
                    entry.value.filter { isCompletedConversation(it.record) }.sumOf { it.record.durationSeconds }
                }.thenBy { it.value.size },
            )
        val busiestDay = busiestDayEntry?.key
        val busiestDayCalls = busiestDayEntry?.value?.size ?: 0
        val busiestDayDurationSeconds = busiestDayEntry?.value
            ?.filter { isCompletedConversation(it.record) }
            ?.sumOf { it.record.durationSeconds }
            ?: 0L

        val activeMonthEntry = localized
            .groupBy { it.yearMonth }
            .entries
            .maxWithOrNull(
                compareBy<Map.Entry<YearMonth, List<LocalizedRecord>>> { entry ->
                    entry.value.filter { isCompletedConversation(it.record) }.sumOf { it.record.durationSeconds }
                }.thenBy { it.value.size },
            )
        val activeMonth = activeMonthEntry?.key
        val activeMonthCalls = activeMonthEntry?.value?.size ?: 0
        val activeMonthDurationSeconds = activeMonthEntry?.value
            ?.filter { isCompletedConversation(it.record) }
            ?.sumOf { it.record.durationSeconds }
            ?: 0L

        val behaviorInsights = buildBehaviorInsights(
            localized = localized,
            breakdown = currentBreakdown,
        )

        val longestCalls = buildLongestCalls(
            records = currentRecords,
            maskNumbersForTopList = maskNumbersForTopList,
            contactKeySelector = contactKeySelector,
        )

        return CallAnalyticsSnapshot(
            period = period,
            breakdown = currentBreakdown,
            comparison = comparison,
            weeklyTrends = weeklyTrends,
            monthlyTrends = monthlyTrends,
            weekdayActivity = weekdayActivity,
            hourActivity = hourActivity,
            heatmapCounts = heatmapCounts,
            maxHeatmapCount = maxHeatmapCount,
            topContactsByCount = topMetrics.sortedByDescending { it.callCount }.take(10),
            topContactsByDuration = topMetrics
                .filter { it.totalDurationSeconds > 0L }
                .sortedByDescending { it.totalDurationSeconds }
                .take(10),
            busiestDay = busiestDay,
            activeMonth = activeMonth,
            busiestDayCalls = busiestDayCalls,
            busiestDayDurationSeconds = busiestDayDurationSeconds,
            activeMonthCalls = activeMonthCalls,
            activeMonthDurationSeconds = activeMonthDurationSeconds,
            behaviorInsights = behaviorInsights,
            longestCalls = longestCalls,
        )
    }

    fun isCompletedConversation(record: ArchivedCallRecord): Boolean {
        if (record.durationSeconds <= 0L) return false
        return when (record.callType) {
            CallTypeKind.Incoming,
            CallTypeKind.Outgoing,
            CallTypeKind.AnsweredExternally -> true
            CallTypeKind.Missed,
            CallTypeKind.Rejected,
            CallTypeKind.Blocked,
            CallTypeKind.Voicemail,
            is CallTypeKind.Unknown -> false
        }
    }

    fun computeBreakdown(records: List<ArchivedCallRecord>): CallBreakdown {
        var incomingCompleted = 0
        var incomingZero = 0
        var outgoingCompleted = 0
        var outgoingAttempted = 0
        var missed = 0
        var rejected = 0
        var blocked = 0
        var other = 0
        var completedCalls = 0
        var totalDuration = 0L
        var longest = 0L

        for (record in records) {
            val duration = record.durationSeconds.coerceAtLeast(0L)
            when (record.callType) {
                CallTypeKind.Incoming -> {
                    if (duration > 0L) {
                        incomingCompleted++
                        completedCalls++
                        totalDuration += duration
                        if (duration > longest) longest = duration
                    } else {
                        incomingZero++
                    }
                }

                CallTypeKind.Outgoing -> {
                    if (duration > 0L) {
                        outgoingCompleted++
                        completedCalls++
                        totalDuration += duration
                        if (duration > longest) longest = duration
                    } else {
                        outgoingAttempted++
                    }
                }

                CallTypeKind.AnsweredExternally -> {
                    other++
                    if (duration > 0L) {
                        completedCalls++
                        totalDuration += duration
                        if (duration > longest) longest = duration
                    }
                }

                CallTypeKind.Missed -> missed++
                CallTypeKind.Rejected -> rejected++
                CallTypeKind.Blocked -> blocked++
                CallTypeKind.Voicemail,
                is CallTypeKind.Unknown -> other++
            }
        }

        val averageDuration = if (completedCalls > 0) totalDuration / completedCalls else 0L
        return CallBreakdown(
            totalCalls = records.size,
            completedCalls = completedCalls,
            incomingCompletedCount = incomingCompleted,
            incomingZeroDurationCount = incomingZero,
            outgoingCompletedCount = outgoingCompleted,
            outgoingAttemptedCount = outgoingAttempted,
            missedCount = missed,
            rejectedCount = rejected,
            blockedCount = blocked,
            otherCount = other,
            totalDurationSeconds = totalDuration,
            averageCompletedDurationSeconds = averageDuration,
            longestCallSeconds = longest,
        )
    }

    private fun buildWeeklyTrends(
        localized: List<LocalizedRecord>,
        nowEpochMs: Long,
        zoneId: ZoneId,
    ): List<TrendBucket> {
        val currentWeekStart = Instant.ofEpochMilli(nowEpochMs)
            .atZone(zoneId)
            .toLocalDate()
            .with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

        val weekStarts = (7L downTo 0L).map { offset -> currentWeekStart.minusWeeks(offset) }
        val grouped = localized.groupBy { item ->
            item.date.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))
        }

        return weekStarts.map { start ->
            val items = grouped[start].orEmpty()
            val completed = items.filter { isCompletedConversation(it.record) }
            TrendBucket(
                label = weekLabelFormatter.format(start),
                callCount = items.size,
                completedCount = completed.size,
                totalDurationSeconds = completed.sumOf { it.record.durationSeconds },
            )
        }
    }

    private fun buildMonthlyTrends(
        localized: List<LocalizedRecord>,
        nowEpochMs: Long,
        zoneId: ZoneId,
    ): List<TrendBucket> {
        val currentMonth = YearMonth.from(Instant.ofEpochMilli(nowEpochMs).atZone(zoneId))
        val months = (5L downTo 0L).map { offset -> currentMonth.minusMonths(offset) }
        val grouped = localized.groupBy { it.yearMonth }

        return months.map { month ->
            val items = grouped[month].orEmpty()
            val completed = items.filter { isCompletedConversation(it.record) }
            TrendBucket(
                label = monthLabelFormatter.format(month),
                callCount = items.size,
                completedCount = completed.size,
                totalDurationSeconds = completed.sumOf { it.record.durationSeconds },
            )
        }
    }

    private fun buildWeekdayActivity(localized: List<LocalizedRecord>): List<WeekdayBucket> {
        val grouped = localized.groupBy { it.dayOfWeek }
        return DayOfWeek.entries.map { day ->
            val items = grouped[day].orEmpty()
            val duration = items.filter { isCompletedConversation(it.record) }
                .sumOf { it.record.durationSeconds }
            WeekdayBucket(
                dayOfWeek = day,
                shortLabel = day.name.take(3).lowercase(Locale.US)
                    .replaceFirstChar { it.titlecase(Locale.US) },
                callCount = items.size,
                totalDurationSeconds = duration,
            )
        }
    }

    private fun buildHourActivity(localized: List<LocalizedRecord>): List<HourBucket> {
        val grouped = localized.groupBy { it.hour }
        return (0..23).map { hour ->
            val items = grouped[hour].orEmpty()
            val duration = items.filter { isCompletedConversation(it.record) }
                .sumOf { it.record.durationSeconds }
            HourBucket(
                hour = hour,
                callCount = items.size,
                totalDurationSeconds = duration,
            )
        }
    }

    private fun buildTopContacts(
        records: List<ArchivedCallRecord>,
        maskNumbersForTopList: Boolean,
        contactKeySelector: ((ArchivedCallRecord) -> ContactGroupIdentity)?,
    ): List<TopContactMetric> {
        val grouped = records
            .map { record ->
                val identity = contactKeySelector?.invoke(record) ?: defaultContactIdentity(record, maskNumbersForTopList)
                identity to record
            }
            .groupBy { (identity, _) -> identity.key }

        return grouped.map { (_, pairs) ->
            val identity = pairs.first().first
            val groupRecords = pairs.map { it.second }
            val completed = groupRecords.filter { isCompletedConversation(it) }
            TopContactMetric(
                key = identity.key,
                displayName = identity.displayName,
                rawNumber = identity.representativeNumber,
                hasContactName = identity.hasContactName,
                callCount = groupRecords.size,
                completedCount = completed.size,
                totalDurationSeconds = completed.sumOf { it.durationSeconds },
            )
        }
    }

    private fun buildBehaviorInsights(
        localized: List<LocalizedRecord>,
        breakdown: CallBreakdown,
    ): CallBehaviorInsights {
        if (localized.isEmpty()) return CallBehaviorInsights()

        val completedRate = if (breakdown.totalCalls > 0) {
            ((breakdown.completedCalls * 100.0) / breakdown.totalCalls).roundToInt()
        } else {
            0
        }

        val inboundAttempts = breakdown.incomingTotalCount + breakdown.missedCount + breakdown.rejectedCount
        val outboundAttempts = breakdown.outgoingTotalCount
        val totalDirectionAttempts = inboundAttempts + outboundAttempts
        val outgoingShare = if (totalDirectionAttempts > 0) {
            ((outboundAttempts * 100.0) / totalDirectionAttempts).roundToInt()
        } else {
            0
        }

        val completedRecords = localized.map { it.record }.filter { isCompletedConversation(it) }
        val quickCount = completedRecords.count { it.durationSeconds < 120L }
        val normalCount = completedRecords.count { it.durationSeconds in 120L..899L }
        val longRecords = completedRecords.filter { it.durationSeconds >= 900L }
        val longDurationSum = longRecords.sumOf { it.durationSeconds }
        val longDurationShare = if (breakdown.totalDurationSeconds > 0L) {
            ((longDurationSum * 100.0) / breakdown.totalDurationSeconds).roundToInt()
        } else {
            0
        }

        val weekendItems = localized.filter { it.dayOfWeek == DayOfWeek.SATURDAY || it.dayOfWeek == DayOfWeek.SUNDAY }
        val weekdayItems = localized.filter { it.dayOfWeek != DayOfWeek.SATURDAY && it.dayOfWeek != DayOfWeek.SUNDAY }

        return CallBehaviorInsights(
            completedRatePercent = completedRate,
            outgoingInitiationPercent = outgoingShare,
            quickCallsCount = quickCount,
            normalCallsCount = normalCount,
            longCallsCount = longRecords.size,
            longCallsDurationSharePercent = longDurationShare,
            weekdayCallCount = weekdayItems.size,
            weekdayDurationSeconds = weekdayItems
                .filter { isCompletedConversation(it.record) }
                .sumOf { it.record.durationSeconds },
            weekendCallCount = weekendItems.size,
            weekendDurationSeconds = weekendItems
                .filter { isCompletedConversation(it.record) }
                .sumOf { it.record.durationSeconds },
        )
    }

    private fun buildLongestCalls(
        records: List<ArchivedCallRecord>,
        maskNumbersForTopList: Boolean,
        contactKeySelector: ((ArchivedCallRecord) -> ContactGroupIdentity)?,
    ): List<LongestCallHighlight> {
        return records
            .filter { isCompletedConversation(it) }
            .sortedWith(
                compareByDescending<ArchivedCallRecord> { it.durationSeconds }
                    .thenByDescending { it.dateEpochMs },
            )
            .take(3)
            .map { record ->
                val identity = contactKeySelector?.invoke(record) ?: defaultContactIdentity(record, maskNumbersForTopList)
                LongestCallHighlight(
                    recordId = record.id,
                    contactKey = identity.key,
                    displayName = identity.displayName,
                    hasContactName = identity.hasContactName,
                    callType = record.callType,
                    dateEpochMs = record.dateEpochMs,
                    durationSeconds = record.durationSeconds,
                )
            }
    }

    private fun defaultContactIdentity(
        record: ArchivedCallRecord,
        maskNumbersForTopList: Boolean,
    ): ContactGroupIdentity {
        val cached = record.cachedName?.trim()?.takeIf { it.isNotEmpty() }
        val raw = record.rawNumber.trim()
        val isUnknownPresentation = isWithheldOrUnknown(raw)
        val normalized = if (isUnknownPresentation) {
            null
        } else {
            record.normalizedNumber?.trim()?.takeIf { it.isNotEmpty() && !isWithheldOrUnknown(it) }
        }
        val numberDisplay = if (maskNumbersForTopList) {
            PhoneNumberMasker.mask(raw)
        } else {
            raw.ifBlank { "Unknown / Withheld" }
        }
        return when {
            cached != null -> ContactGroupIdentity(
                key = "name:${cached.lowercase(Locale.US)}",
                displayName = cached,
                representativeNumber = numberDisplay,
                hasContactName = true,
            )

            normalized != null -> ContactGroupIdentity(
                key = "num:$normalized",
                displayName = numberDisplay,
                representativeNumber = numberDisplay,
                hasContactName = false,
            )

            raw.isNotEmpty() && !isUnknownPresentation -> ContactGroupIdentity(
                key = "raw:$raw",
                displayName = numberDisplay,
                representativeNumber = numberDisplay,
                hasContactName = false,
            )

            else -> ContactGroupIdentity(
                key = "unknown",
                displayName = "Unknown / Withheld",
                representativeNumber = "Unknown / Withheld",
                hasContactName = false,
            )
        }
    }

    private fun isWithheldOrUnknown(value: String): Boolean {
        val lower = value.lowercase(Locale.US)
        return value.isEmpty() ||
            value in setOf("-1", "-2", "-3") ||
            lower in setOf("unknown", "private", "restricted", "anonymous")
    }

    private fun computeDeltaPercent(current: Long, previous: Long): Int? {
        if (previous <= 0L) return null
        return (((current - previous).toDouble() / previous.toDouble()) * 100.0).roundToInt()
    }

    private data class LocalizedRecord(
        val record: ArchivedCallRecord,
        val date: LocalDate,
        val dayOfWeek: DayOfWeek,
        val hour: Int,
        val yearMonth: YearMonth,
    )

    private const val MILLIS_PER_DAY = 86_400_000L
}

data class ContactGroupIdentity(
    val key: String,
    val displayName: String,
    val representativeNumber: String,
    val hasContactName: Boolean,
)
