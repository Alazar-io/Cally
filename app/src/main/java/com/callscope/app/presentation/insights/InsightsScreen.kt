package com.callscope.app.presentation.insights

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.CalendarPeriodMode
import com.callscope.app.domain.analytics.CallAnalyticsSnapshot
import com.callscope.app.presentation.components.CallBreakdownBar
import com.callscope.app.presentation.components.CallOutcomeDonutChart
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.CallingCalendarSection
import com.callscope.app.presentation.components.CallySectionHeader
import com.callscope.app.presentation.components.ChartDisplayStyle
import com.callscope.app.presentation.components.ChartStyleTogglePill
import com.callscope.app.presentation.components.EmptyStateCard
import com.callscope.app.presentation.components.InitialsAvatar
import com.callscope.app.presentation.components.OutcomeChartStyle
import com.callscope.app.presentation.components.OutcomeStyleTogglePill
import com.callscope.app.presentation.components.PatternTrendChart
import com.callscope.app.presentation.components.WeekdayHourHeatmap
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val PeakDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val PeakMonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM yyyy", Locale.US)
private val LongestCallDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d, h:mm a", Locale.US)

private enum class PatternDimension(val label: String) {
    BY_TIME("By Time"),
    BY_MONTH("By Month"),
    OUTCOMES("Outcomes"),
}

private enum class PatternMetric(val label: String) {
    DURATION("Talk Time"),
    COUNT("Calls"),
}

@Composable
fun InsightsScreen(
    uiState: CallArchiveUiState,
    onSelectPeriod: (AnalyticsPeriod) -> Unit,
    onSelectCalendarMode: (CalendarPeriodMode) -> Unit = {},
    onNavigateCalendarPrevious: () -> Unit = {},
    onNavigateCalendarNext: () -> Unit = {},
    onOpenContact: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val analytics = uiState.analytics
    val calendarSnapshot = uiState.calendarSnapshot
    val semantic = LocalSemanticCallColors.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    var selectedDimension by rememberSaveable { mutableStateOf(PatternDimension.BY_TIME) }
    var selectedMetric by rememberSaveable { mutableStateOf(PatternMetric.DURATION) }
    var trendStyle by rememberSaveable { mutableStateOf(ChartDisplayStyle.BARS) }
    var outcomeStyle by rememberSaveable { mutableStateOf(OutcomeChartStyle.DONUT) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = CallScopeSpacing.lg,
            end = CallScopeSpacing.lg,
            top = CallScopeSpacing.sm,
            bottom = 104.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        if (analytics == null || uiState.totalArchivedCount == 0) {
            item(key = "insights_empty") {
                EmptyStateCard(
                    title = "Waiting for archived records",
                    message = "Import your call history first so CALLY can compute calling peaks, habits, heatmaps, and calendars locally.",
                )
            }
        } else {
            // 1. Unified Period Selector + "When You're Busiest" Hero Card
            item(key = "insights_period_selector") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    AnalyticsPeriod.entries.forEach { period ->
                        val selected = uiState.selectedPeriod == period
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPeriod(period) },
                            label = {
                                Text(
                                    text = period.label,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            },
                            shape = RoundedCornerShape(20.dp),
                            border = if (!selected && isLight) {
                                FilterChipDefaults.filterChipBorder(
                                    enabled = true,
                                    selected = false,
                                    borderColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f),
                                )
                            } else {
                                null
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = if (isLight) semantic.heroContainer else semantic.accentLime,
                                selectedLabelColor = if (isLight) Color.White else semantic.onAccentLime,
                            ),
                        )
                    }
                }
            }

            item(key = "insights_peaks_hero") {
                CallingPeaksHeroCard(
                    analytics = analytics,
                    isLight = isLight,
                )
            }

            // 2. Call Habits (Connect Rate, Initiation Balance, Length Mix, Weekday vs Weekend)
            item(key = "insights_habits_header") {
                CallySectionHeader(
                    title = "Call Habits",
                    subtitle = "Connection rate, initiation & conversation length",
                )
            }

            item(key = "insights_habits") {
                CallHabitsCard(analytics = analytics)
            }

            // 3. Calling Patterns (By Time AM/PM · By Month · Outcomes)
            item(key = "insights_patterns_header") {
                CallySectionHeader(
                    title = "Calling Patterns",
                    subtitle = "Explore AM/PM rhythm, monthly trend, or outcome split",
                )
            }

            item(key = "insights_patterns_card") {
                CallScopeCard {
                    // Clean Forest-Emerald dimension capsule (By Time | By Month | Outcomes)
                    Surface(
                        shape = RoundedCornerShape(22.dp),
                        color = semantic.heroContainer,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(4.dp),
                            horizontalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            PatternDimension.entries.forEach { dim ->
                                val isSelected = selectedDimension == dim
                                Surface(
                                    onClick = { selectedDimension = dim },
                                    shape = RoundedCornerShape(18.dp),
                                    color = if (isSelected) semantic.accentLime else Color.Transparent,
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Box(
                                        modifier = Modifier.padding(vertical = 8.dp),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Text(
                                            text = dim.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                            color = if (isSelected) semantic.onAccentLime else Color.White.copy(alpha = 0.84f),
                                            maxLines = 1,
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (selectedDimension != PatternDimension.OUTCOMES) {
                            Surface(
                                shape = RoundedCornerShape(18.dp),
                                color = semantic.heroContainer,
                            ) {
                                Row(modifier = Modifier.padding(3.dp)) {
                                    PatternMetric.entries.forEach { metric ->
                                        val sel = selectedMetric == metric
                                        Surface(
                                            onClick = { selectedMetric = metric },
                                            shape = RoundedCornerShape(15.dp),
                                            color = if (sel) semantic.accentLime else Color.Transparent,
                                        ) {
                                            Text(
                                                text = metric.label,
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                                color = if (sel) semantic.onAccentLime else Color.White.copy(alpha = 0.84f),
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                            )
                                        }
                                    }
                                }
                            }
                            ChartStyleTogglePill(
                                style = trendStyle,
                                onSelectStyle = { trendStyle = it },
                            )
                        } else {
                            Text(
                                text = "Outcome Breakdown",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                            )
                            OutcomeStyleTogglePill(
                                style = outcomeStyle,
                                onSelectStyle = { outcomeStyle = it },
                            )
                        }
                    }

                    when (selectedDimension) {
                        PatternDimension.BY_TIME -> {
                            val isDur = selectedMetric == PatternMetric.DURATION
                            val values = remember(analytics.hourActivity, isDur) {
                                analytics.hourActivity.map { if (isDur) it.totalDurationSeconds else it.callCount.toLong() }
                            }
                            val xLabels = remember(analytics.hourActivity) {
                                analytics.hourActivity.map { DurationFormatter.formatHourAxisCompact(it.hour) }
                            }
                            PatternTrendChart(
                                xLabels = xLabels,
                                values = values,
                                isDurationSeconds = isDur,
                                style = trendStyle,
                                showSparseXAxisLabels = true,
                            )
                        }

                        PatternDimension.BY_MONTH -> {
                            val isDur = selectedMetric == PatternMetric.DURATION
                            val values = remember(analytics.monthlyTrends, isDur) {
                                analytics.monthlyTrends.map { if (isDur) it.totalDurationSeconds else it.callCount.toLong() }
                            }
                            val xLabels = remember(analytics.monthlyTrends) {
                                analytics.monthlyTrends.map { it.label }
                            }
                            PatternTrendChart(
                                xLabels = xLabels,
                                values = values,
                                isDurationSeconds = isDur,
                                style = trendStyle,
                                accentColor = MaterialTheme.colorScheme.secondary,
                            )
                        }

                        PatternDimension.OUTCOMES -> {
                            if (outcomeStyle == OutcomeChartStyle.DONUT) {
                                CallOutcomeDonutChart(breakdown = analytics.breakdown)
                            } else {
                                CallBreakdownBar(breakdown = analytics.breakdown)
                            }
                        }
                    }
                }
            }

            // 4. Weekly 7×24 Rhythm Heatmap (AM/PM axis + interactive AM/PM slot readout)
            item(key = "insights_heatmap_header") {
                CallySectionHeader(
                    title = "Weekly Rhythm (7×24)",
                    subtitle = "Tap any block to inspect day & AM/PM hour activity",
                )
            }

            item(key = "insights_heatmap") {
                CallScopeCard {
                    WeekdayHourHeatmap(
                        heatmapCounts = analytics.heatmapCounts,
                        maxCount = analytics.maxHeatmapCount,
                    )
                }
            }

            // 5. Calendar-Based Activity Summary (Week / Month / Qtr)
            if (calendarSnapshot != null) {
                item(key = "insights_calendar_header") {
                    CallySectionHeader(
                        title = "Calling Activity Calendar",
                        subtitle = "Local-time daily volume & missed-call history",
                    )
                }

                item(key = "insights_calendar") {
                    CallingCalendarSection(
                        snapshot = calendarSnapshot,
                        onSelectMode = onSelectCalendarMode,
                        onNavigatePrevious = onNavigateCalendarPrevious,
                        onNavigateNext = onNavigateCalendarNext,
                    )
                }
            }

            // 6. Longest Single Conversations (distinct from Frequent Contacts)
            if (analytics.longestCalls.isNotEmpty()) {
                item(key = "insights_longest_calls") {
                    LongestConversationsCard(
                        analytics = analytics,
                        onOpenContact = onOpenContact,
                    )
                }
            }
        }
    }
}

@Composable
private fun CallingPeaksHeroCard(
    analytics: CallAnalyticsSnapshot,
    isLight: Boolean,
) {
    val semantic = LocalSemanticCallColors.current
    val peakHour = remember(analytics.hourActivity) {
        analytics.hourActivity
            .filter { it.callCount > 0 }
            .maxWithOrNull(
                compareBy<com.callscope.app.domain.analytics.HourBucket> { it.totalDurationSeconds }
                    .thenBy { it.callCount },
            )
    }
    val peakWeekday = remember(analytics.weekdayActivity) {
        analytics.weekdayActivity
            .filter { it.callCount > 0 }
            .maxWithOrNull(
                compareBy<com.callscope.app.domain.analytics.WeekdayBucket> { it.totalDurationSeconds }
                    .thenBy { it.callCount },
            )
    }

    val heroBrush = Brush.linearGradient(
        colors = listOf(
            semantic.heroGradientStart,
            semantic.heroGradientEnd,
        ),
    )

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(26.dp),
        color = Color.Transparent,
        shadowElevation = if (isLight) 5.dp else 0.dp,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(heroBrush),
        ) {
            Canvas(modifier = Modifier.matchParentSize()) {
                val w = size.width
                val h = size.height
                val sweep = Path().apply {
                    moveTo(w * 0.48f, 0f)
                    lineTo(w, 0f)
                    lineTo(w, h * 0.78f)
                    cubicTo(w * 0.70f, h * 0.50f, w * 0.56f, h * 0.22f, w * 0.48f, 0f)
                    close()
                }
                drawPath(path = sweep, color = Color.White.copy(alpha = 0.05f))
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "When You're Busiest • ${analytics.period.label}",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = semantic.heroOnContainer,
                        )
                        Text(
                            text = "Ranked by talk time with call totals",
                            style = MaterialTheme.typography.bodySmall,
                            color = semantic.heroOnContainer.copy(alpha = 0.76f),
                        )
                    }
                    analytics.comparison?.durationDeltaPercent?.let { delta ->
                        val sign = if (delta >= 0) "+" else ""
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = semantic.accentLime,
                        ) {
                            Text(
                                text = "$sign$delta%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = semantic.onAccentLime,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PeakTile(
                        label = "Busiest Time",
                        value = peakHour?.let { DurationFormatter.formatHourWindowAmPm(it.hour) } ?: "—",
                        detail = peakHour?.let {
                            "${DurationFormatter.formatSpacedHoursMinutes(it.totalDurationSeconds)} • ${it.callCount} calls"
                        } ?: "No activity",
                        dotColor = semantic.accentLime,
                        modifier = Modifier.weight(1f),
                    )
                    PeakTile(
                        label = "Busiest Day",
                        value = peakWeekday?.dayOfWeek?.name?.lowercase(Locale.US)
                            ?.replaceFirstChar { it.titlecase(Locale.US) } ?: "—",
                        detail = peakWeekday?.let {
                            "${DurationFormatter.formatSpacedHoursMinutes(it.totalDurationSeconds)} • ${it.callCount} calls"
                        } ?: "No activity",
                        dotColor = semantic.incoming,
                        modifier = Modifier.weight(1f),
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    PeakTile(
                        label = "Peak Date",
                        value = analytics.busiestDay?.let { PeakDateFormatter.format(it) } ?: "—",
                        detail = if (analytics.busiestDayCalls > 0) {
                            "${DurationFormatter.formatSpacedHoursMinutes(analytics.busiestDayDurationSeconds)} • ${analytics.busiestDayCalls} calls"
                        } else {
                            "No activity"
                        },
                        dotColor = semantic.outgoing,
                        modifier = Modifier.weight(1f),
                    )
                    PeakTile(
                        label = "Busiest Month",
                        value = analytics.activeMonth?.let { PeakMonthFormatter.format(it) } ?: "—",
                        detail = if (analytics.activeMonthCalls > 0) {
                            "${DurationFormatter.formatSpacedHoursMinutes(analytics.activeMonthDurationSeconds)} • ${analytics.activeMonthCalls} calls"
                        } else {
                            "No activity"
                        },
                        dotColor = semantic.missed,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }
    }
}

@Composable
private fun PeakTile(
    label: String,
    value: String,
    detail: String,
    dotColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.11f),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.15f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp))
                        .background(dotColor),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.78f),
                    maxLines = 1,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = detail,
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.76f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun CallHabitsCard(analytics: CallAnalyticsSnapshot) {
    val habits = analytics.behaviorInsights
    val semantic = LocalSemanticCallColors.current
    val totalCompleted = (habits.quickCallsCount + habits.normalCallsCount + habits.longCallsCount)
        .coerceAtLeast(1)

    CallScopeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
        ) {
            HabitStatBlock(
                label = "Connect Rate",
                value = "${habits.completedRatePercent}%",
                caption = "${analytics.breakdown.completedCalls} of ${analytics.breakdown.totalCalls}",
                accentColor = semantic.incoming,
                modifier = Modifier.weight(1f),
            )
            HabitStatBlock(
                label = "You Initiate",
                value = "${habits.outgoingInitiationPercent}%",
                caption = "outgoing share",
                accentColor = semantic.outgoing,
                modifier = Modifier.weight(1f),
            )
            HabitStatBlock(
                label = "Deep Talks",
                value = "${habits.longCallsCount}",
                caption = "${habits.longCallsDurationSharePercent}% of time",
                accentColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f),
            )
        }

        if (analytics.breakdown.completedCalls > 0) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.40f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Call Length Mix",
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = "Mon–Fri ${DurationFormatter.formatSpacedHoursMinutes(habits.weekdayDurationSeconds)} • " +
                            "Wknd ${DurationFormatter.formatSpacedHoursMinutes(habits.weekendDurationSeconds)}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                // Visual 3-bucket proportional length bar: Quick (<2m) | Normal (2-15m) | Long (15m+)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp))
                        .background(MaterialTheme.colorScheme.surfaceVariant),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    val quickWeight = (habits.quickCallsCount.toFloat() / totalCompleted.toFloat())
                    val normalWeight = (habits.normalCallsCount.toFloat() / totalCompleted.toFloat())
                    val longWeight = (habits.longCallsCount.toFloat() / totalCompleted.toFloat())
                    if (quickWeight > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(quickWeight)
                                .height(10.dp)
                                .background(MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)),
                        )
                    }
                    if (normalWeight > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(normalWeight)
                                .height(10.dp)
                                .background(semantic.incoming),
                        )
                    }
                    if (longWeight > 0f) {
                        Box(
                            modifier = Modifier
                                .weight(longWeight)
                                .height(10.dp)
                                .background(semantic.accentLime),
                        )
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        text = "Quick <2m: ${habits.quickCallsCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Normal 2–15m: ${habits.normalCallsCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "Deep 15m+: ${habits.longCallsCount}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

@Composable
private fun HabitStatBlock(
    label: String,
    value: String,
    caption: String,
    accentColor: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = accentColor,
                maxLines = 1,
            )
            Text(
                text = caption,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun LongestConversationsCard(
    analytics: CallAnalyticsSnapshot,
    onOpenContact: ((String) -> Unit)?,
) {
    val zoneId = remember { ZoneId.systemDefault() }
    CallScopeCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Longest Conversations",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = analytics.period.label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        analytics.longestCalls.forEachIndexed { idx, item ->
            if (idx > 0) {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
            }
            val dateText = remember(item.dateEpochMs) {
                LongestCallDateFormatter.format(
                    Instant.ofEpochMilli(item.dateEpochMs).atZone(zoneId),
                )
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.small)
                    .clickable(enabled = onOpenContact != null) {
                        onOpenContact?.invoke(item.contactKey)
                    }
                    .padding(vertical = 4.dp),
                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InitialsAvatar(
                    displayName = item.displayName,
                    isResolvedContact = item.hasContactName,
                    size = 38.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = item.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${item.callType.label} • $dateText",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Text(
                    text = DurationFormatter.formatSeconds(item.durationSeconds),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }
    }
}
