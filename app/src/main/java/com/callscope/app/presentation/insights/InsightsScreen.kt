package com.callscope.app.presentation.insights

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.EmptyStateCard
import com.callscope.app.presentation.components.HourlyActivityChart
import com.callscope.app.presentation.components.StatMetricTile
import com.callscope.app.presentation.components.TrendBarChart
import com.callscope.app.presentation.components.WeekdayBarChart
import com.callscope.app.presentation.components.WeekdayHourHeatmap
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing

@Composable
fun InsightsScreen(
    uiState: CallArchiveUiState,
    onSelectPeriod: (AnalyticsPeriod) -> Unit,
    modifier: Modifier = Modifier,
) {
    val analytics = uiState.analytics

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(CallScopeSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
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
                    )
                }
            }
        }

        if (analytics == null || uiState.totalArchivedCount == 0) {
            item(key = "insights_empty") {
                EmptyStateCard(
                    title = "Waiting for archived records",
                    message = "Import your call history first so trends and activity distributions can be computed locally.",
                )
            }
        } else {
            val peakHour = analytics.hourActivity.maxByOrNull { it.callCount }
            val peakWeekday = analytics.weekdayActivity.maxByOrNull { it.callCount }

            item(key = "insights_highlights") {
                CallScopeCard {
                    Text(
                        text = "Activity Highlights (${analytics.period.label})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                    ) {
                        StatMetricTile(
                            label = "Peak Hour",
                            value = peakHour?.takeIf { it.callCount > 0 }?.let { "%02d:00".format(it.hour) } ?: "—",
                            supportingText = peakHour?.let { "${it.callCount} calls" },
                            modifier = Modifier.weight(1f),
                        )
                        StatMetricTile(
                            label = "Busiest Weekday",
                            value = peakWeekday?.takeIf { it.callCount > 0 }?.shortLabel ?: "—",
                            supportingText = peakWeekday?.let { "${it.callCount} calls" },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    analytics.comparison?.let { cmp ->
                        Text(
                            text = "Comparison vs previous ${analytics.period.days}d: ${cmp.currentCalls} vs ${cmp.previousCalls} calls, " +
                                "${DurationFormatter.formatSeconds(cmp.currentDurationSeconds)} vs ${DurationFormatter.formatSeconds(cmp.previousDurationSeconds)} talk time.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            item(key = "insights_heatmap") {
                CallScopeCard {
                    Text(
                        text = "Weekday × Hour Heatmap",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Darker cells indicate higher call activity across local hours.",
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
                        text = "Activity by Hour",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    HourlyActivityChart(hours = analytics.hourActivity)
                }
            }

            item(key = "insights_weekday") {
                CallScopeCard {
                    Text(
                        text = "Activity by Weekday",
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
                        barColor = MaterialTheme.colorScheme.tertiary,
                    )
                }
            }

            if (analytics.topContactsByDuration.isNotEmpty()) {
                item(key = "insights_top_duration") {
                    CallScopeCard {
                        Text(
                            text = "Top Contacts by Talk Time",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        analytics.topContactsByDuration.take(5).forEach { metric ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = metric.displayName,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "${metric.completedCount} completed of ${metric.callCount} total",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Text(
                                    text = DurationFormatter.formatSeconds(metric.totalDurationSeconds),
                                    style = MaterialTheme.typography.labelMedium,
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
