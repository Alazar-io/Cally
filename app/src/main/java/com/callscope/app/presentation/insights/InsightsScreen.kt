package com.callscope.app.presentation.insights

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.CalendarPeriodMode
import com.callscope.app.presentation.components.CallBreakdownBar
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.CallingCalendarSection
import com.callscope.app.presentation.components.CallySectionHeader
import com.callscope.app.presentation.components.EmptyStateCard
import com.callscope.app.presentation.components.HourlyActivityChart
import com.callscope.app.presentation.components.InitialsAvatar
import com.callscope.app.presentation.components.StatMetricTile
import com.callscope.app.presentation.components.TrendBarChart
import com.callscope.app.presentation.components.WeekdayBarChart
import com.callscope.app.presentation.components.WeekdayHourHeatmap
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors

@Composable
fun InsightsScreen(
    uiState: CallArchiveUiState,
    onSelectPeriod: (AnalyticsPeriod) -> Unit,
    onSelectCalendarMode: (CalendarPeriodMode) -> Unit = {},
    onNavigateCalendarPrevious: () -> Unit = {},
    onNavigateCalendarNext: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val analytics = uiState.analytics
    val calendarSnapshot = uiState.calendarSnapshot
    val semanticColors = LocalSemanticCallColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = CallScopeSpacing.lg, vertical = CallScopeSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        if (analytics == null || uiState.totalArchivedCount == 0) {
            item(key = "insights_empty") {
                EmptyStateCard(
                    title = "Waiting for archived records",
                    message = "Import your call history first so CALLY can compute local patterns, calendars, heatmaps, and comparisons.",
                )
            }
        } else {
            if (calendarSnapshot != null) {
                item(key = "insights_calendar_header") {
                    CallySectionHeader(
                        title = "Calling Activity Calendar",
                        subtitle = "Local-time daily call volume & missed indicators",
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

            item(key = "insights_patterns_header") {
                CallySectionHeader(
                    title = "Trends & Patterns",
                    subtitle = "Explore cadence, peak hours, and top callers",
                )
            }

            item(key = "insights_period_selector") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    AnalyticsPeriod.entries.forEach { period ->
                        FilterChip(
                            selected = uiState.selectedPeriod == period,
                            onClick = { onSelectPeriod(period) },
                            label = { Text(period.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }

            val breakdown = analytics.breakdown
            val peakHour = analytics.hourActivity.maxByOrNull { it.callCount }
            val peakWeekday = analytics.weekdayActivity.maxByOrNull { it.callCount }

            item(key = "insights_highlights") {
                Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                    ) {
                        StatMetricTile(
                            label = "Peak Hour",
                            value = peakHour?.takeIf { it.callCount > 0 }?.let { "%02d:00".format(it.hour) } ?: "—",
                            supportingText = peakHour?.let { "${it.callCount} calls" },
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f),
                        )
                        StatMetricTile(
                            label = "Busiest Day",
                            value = peakWeekday?.takeIf { it.callCount > 0 }?.shortLabel ?: "—",
                            supportingText = peakWeekday?.let { "${it.callCount} calls" },
                            accentColor = semanticColors.incoming,
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                    ) {
                        StatMetricTile(
                            label = "Longest Call",
                            value = DurationFormatter.formatSeconds(breakdown.longestCallSeconds),
                            supportingText = "Avg ${DurationFormatter.formatSeconds(breakdown.averageCompletedDurationSeconds)}",
                            accentColor = semanticColors.outgoing,
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f),
                        )
                        val missedPct = if (breakdown.totalCalls > 0) {
                            ((breakdown.missedCount.toFloat() / breakdown.totalCalls.toFloat()) * 100f).toInt()
                        } else {
                            0
                        }
                        StatMetricTile(
                            label = "Missed Rate",
                            value = "$missedPct%",
                            supportingText = "${breakdown.missedCount} missed of ${breakdown.totalCalls}",
                            accentColor = semanticColors.missed,
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f),
                        )
                    }

                    analytics.comparison?.let { cmp ->
                        Surface(
                            shape = MaterialTheme.shapes.medium,
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(CallScopeSpacing.md),
                                verticalArrangement = Arrangement.spacedBy(2.dp),
                            ) {
                                Text(
                                    text = "Compared with previous ${analytics.period.days} days",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    text = "Volume: ${cmp.currentCalls} vs ${cmp.previousCalls} calls • " +
                                        "Talk time: ${DurationFormatter.formatSeconds(cmp.currentDurationSeconds)} vs ${DurationFormatter.formatSeconds(cmp.previousDurationSeconds)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            }

            item(key = "insights_heatmap") {
                CallScopeCard {
                    Text(
                        text = "Calling Activity Heatmap",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Tap any day & hour block to inspect exact local-time activity.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    WeekdayHourHeatmap(
                        heatmapCounts = analytics.heatmapCounts,
                        maxCount = analytics.maxHeatmapCount,
                    )
                }
            }

            item(key = "insights_hourly") {
                CallScopeCard {
                    Text(
                        text = "Hourly Distribution",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    HourlyActivityChart(hours = analytics.hourActivity)
                }
            }

            item(key = "insights_weekday") {
                CallScopeCard {
                    Text(
                        text = "Day of Week",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    WeekdayBarChart(weekdays = analytics.weekdayActivity)
                }
            }

            item(key = "insights_monthly") {
                CallScopeCard {
                    Text(
                        text = "Monthly Trends (Last 6 Months)",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    TrendBarChart(
                        buckets = analytics.monthlyTrends,
                        barColor = MaterialTheme.colorScheme.secondary,
                    )
                }
            }

            item(key = "insights_distribution") {
                CallScopeCard {
                    Text(
                        text = "Direction & Missed Outcomes (${analytics.period.label})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    CallBreakdownBar(breakdown = breakdown)
                }
            }

            if (analytics.topContactsByDuration.isNotEmpty()) {
                item(key = "insights_top_duration") {
                    CallScopeCard {
                        Text(
                            text = "Top Contacts by Talk Time",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        analytics.topContactsByDuration.take(5).forEachIndexed { idx, metric ->
                            if (idx > 0) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 2.dp),
                                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                InitialsAvatar(
                                    displayName = metric.displayName,
                                    isResolvedContact = metric.hasContactName,
                                    size = 36.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = metric.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${metric.completedCount} completed of ${metric.callCount} calls",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = DurationFormatter.formatSeconds(metric.totalDurationSeconds),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
