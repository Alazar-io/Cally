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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.CalendarPeriodMode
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

private enum class PatternDimension(val label: String) {
    HOURLY("Hourly"),
    WEEKDAYS("Weekdays"),
    MONTHLY("Monthly"),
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
    modifier: Modifier = Modifier,
) {
    val analytics = uiState.analytics
    val calendarSnapshot = uiState.calendarSnapshot

    var selectedDimension by rememberSaveable { mutableStateOf(PatternDimension.HOURLY) }
    var selectedMetric by rememberSaveable { mutableStateOf(PatternMetric.DURATION) }
    var trendStyle by rememberSaveable { mutableStateOf(ChartDisplayStyle.BARS) }
    var outcomeStyle by rememberSaveable { mutableStateOf(OutcomeChartStyle.DONUT) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = CallScopeSpacing.lg,
            end = CallScopeSpacing.lg,
            top = CallScopeSpacing.md,
            bottom = 104.dp,
        ),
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
            // 1. Calendar-Based Activity Summary (Week / Month / Qtr)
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

            // 2. Concise, zero-duplication Interactive Pattern Explorer (multiple chart types + explicit units)
            item(key = "insights_patterns_header") {
                CallySectionHeader(
                    title = "Pattern Explorer",
                    subtitle = "Switch dimensions, units, or graph visualization",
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
                            border = null,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }

            item(key = "insights_explorer_card") {
                CallScopeCard {
                    // Dimension selector chips (Hourly / Weekdays / Monthly / Outcomes)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                    ) {
                        PatternDimension.entries.forEach { dim ->
                            FilterChip(
                                selected = selectedDimension == dim,
                                onClick = { selectedDimension = dim },
                                label = { Text(dim.label) },
                                border = null,
                                colors = FilterChipDefaults.filterChipColors(
                                    containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                                    labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                    selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                    selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                ),
                            )
                        }
                    }

                    // Metric unit & graph style controls (clean, unambiguous controls)
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                    if (selectedDimension != PatternDimension.OUTCOMES) {
                        val semantic = LocalSemanticCallColors.current
                        val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
                        Surface(
                            shape = androidx.compose.foundation.shape.RoundedCornerShape(20.dp),
                            color = if (isLight) semantic.heroContainer else MaterialTheme.colorScheme.surfaceVariant,
                        ) {
                            Row(modifier = Modifier.padding(3.dp)) {
                                PatternMetric.entries.forEach { metric ->
                                    val sel = selectedMetric == metric
                                    Surface(
                                        onClick = { selectedMetric = metric },
                                        shape = androidx.compose.foundation.shape.RoundedCornerShape(17.dp),
                                        color = if (sel) {
                                            if (isLight) semantic.accentLime else MaterialTheme.colorScheme.primary
                                        } else {
                                            Color.Transparent
                                        },
                                    ) {
                                        Text(
                                            text = metric.label,
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Medium,
                                            color = if (sel) {
                                                if (isLight) semantic.onAccentLime else MaterialTheme.colorScheme.onPrimary
                                            } else {
                                                Color.White.copy(alpha = 0.80f)
                                            },
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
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
                                text = "Direction & Outcome Split",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            OutcomeStyleTogglePill(
                                style = outcomeStyle,
                                onSelectStyle = { outcomeStyle = it },
                            )
                        }
                    }

                    when (selectedDimension) {
                        PatternDimension.HOURLY -> {
                            val isDur = selectedMetric == PatternMetric.DURATION
                            val values = remember(analytics.hourActivity, isDur) {
                                analytics.hourActivity.map { if (isDur) it.totalDurationSeconds else it.callCount.toLong() }
                            }
                            val xLabels = remember(analytics.hourActivity) {
                                analytics.hourActivity.map { "%02d".format(it.hour) }
                            }
                            PatternTrendChart(
                                xLabels = xLabels,
                                values = values,
                                isDurationSeconds = isDur,
                                style = trendStyle,
                                showSparseXAxisLabels = true,
                            )
                        }

                        PatternDimension.WEEKDAYS -> {
                            val isDur = selectedMetric == PatternMetric.DURATION
                            val values = remember(analytics.weekdayActivity, isDur) {
                                analytics.weekdayActivity.map { if (isDur) it.totalDurationSeconds else it.callCount.toLong() }
                            }
                            val xLabels = remember(analytics.weekdayActivity) {
                                analytics.weekdayActivity.map { it.shortLabel }
                            }
                            PatternTrendChart(
                                xLabels = xLabels,
                                values = values,
                                isDurationSeconds = isDur,
                                style = trendStyle,
                                accentColor = MaterialTheme.colorScheme.secondary,
                            )
                        }

                        PatternDimension.MONTHLY -> {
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

            // 3. Weekday × Hour Heatmap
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

            // 4. Period Comparison + Top Contacts by Talk Time
            analytics.comparison?.let { cmp ->
                item(key = "insights_comparison") {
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
                                text = "Period Comparison (vs previous ${analytics.period.days} days)",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                            )
                            Text(
                                text = "${cmp.currentCalls} vs ${cmp.previousCalls} calls • " +
                                    "${DurationFormatter.formatSpacedHoursMinutes(cmp.currentDurationSeconds)} vs ${DurationFormatter.formatSpacedHoursMinutes(cmp.previousDurationSeconds)} talk time",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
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
