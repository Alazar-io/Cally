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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.CalendarPeriodMode
import com.callscope.app.domain.analytics.CallAnalyticsSnapshot
import com.callscope.app.domain.analytics.HourBucket
import com.callscope.app.domain.analytics.WeekdayBucket
import com.callscope.app.presentation.components.ActivityHeatmapCard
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
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val PeakDateFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMM d", Locale.US)
private val PeakMonthFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.US)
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
                    message = "Import your call history first so CALLY can compute your calendar, activity heatmap, personal facts, and patterns locally.",
                )
            }
        } else {
            // 1. Calling Activity Calendar FIRST at the beginning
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

            // 2. GitHub-Style Activity Heatmap + Weekly 24h AM/PM Rhythm (with full filters across all calls)
            item(key = "insights_heatmap_header") {
                CallySectionHeader(
                    title = "Activity Heatmap",
                    subtitle = "All-time GitHub grid or weekly 24h AM/PM rhythm",
                )
            }

            item(key = "insights_github_heatmap") {
                ActivityHeatmapCard(
                    records = uiState.archivedRecords,
                    selectedPeriod = uiState.selectedPeriod,
                )
            }

            // 3. Timeframe Selector driving Personal Facts + Calling Patterns + Longest Calls
            item(key = "insights_period_header") {
                CallySectionHeader(
                    title = "Facts About You",
                    subtitle = "Personal calling highlights for ${analytics.period.label}",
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

            item(key = "insights_facts_card") {
                PersonalFactsHeroCard(
                    analytics = analytics,
                    isLight = isLight,
                    onOpenContact = onOpenContact,
                )
            }

            // 4. Calling Patterns (By Time AM/PM · By Month · Outcomes)
            item(key = "insights_patterns_header") {
                CallySectionHeader(
                    title = "Calling Patterns",
                    subtitle = "Explore AM/PM rhythm, monthly trend, or outcome split",
                )
            }

            item(key = "insights_patterns_card") {
                CallScopeCard {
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

            // 5. Longest Conversations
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
internal fun PersonalFactsHeroCard(
    analytics: CallAnalyticsSnapshot,
    isLight: Boolean,
    onOpenContact: ((String) -> Unit)?,
) {
    val semantic = LocalSemanticCallColors.current
    val peakHour = remember(analytics.hourActivity) {
        analytics.hourActivity
            .filter { it.callCount > 0 }
            .maxWithOrNull(
                compareBy<HourBucket> { it.totalDurationSeconds }.thenBy { it.callCount },
            )
    }
    val peakWeekday = remember(analytics.weekdayActivity) {
        analytics.weekdayActivity
            .filter { it.callCount > 0 }
            .maxWithOrNull(
                compareBy<WeekdayBucket> { it.totalDurationSeconds }.thenBy { it.callCount },
            )
    }
    val longest = analytics.longestCalls.firstOrNull()

    val heroBrush = Brush.linearGradient(
        colors = listOf(
            semantic.heroGradientStart,
            semantic.heroGradientEnd,
        ),
    )

    val highlightStyle = SpanStyle(
        fontWeight = FontWeight.Bold,
        color = semantic.accentLime,
    )
    val crispWhiteBold = SpanStyle(
        fontWeight = FontWeight.Bold,
        color = Color.White,
    )

    val facts = remember(analytics, peakHour, peakWeekday, longest) {
        buildList {
            if (peakHour != null && peakWeekday != null) {
                val dayName = peakWeekday.dayOfWeek.name.lowercase(Locale.US)
                    .replaceFirstChar { it.titlecase(Locale.US) }
                val windowText = DurationFormatter.formatHourWindowAmPm(peakHour.hour)
                val durText = DurationFormatter.formatSpacedHoursMinutes(peakWeekday.totalDurationSeconds)
                add(
                    FactItem(
                        dotColor = semantic.accentLime,
                        text = buildAnnotatedString {
                            append("You're most active on ")
                            withStyle(highlightStyle) { append("${dayName}s") }
                            append(" around ")
                            withStyle(highlightStyle) { append(windowText) }
                            append(" — ")
                            withStyle(crispWhiteBold) { append("${peakWeekday.callCount} calls") }
                            append(" (")
                            append(durText)
                            append(" on that weekday).")
                        },
                    ),
                )
            }

            if (analytics.activeMonth != null && analytics.busiestDay != null) {
                val monthText = PeakMonthFormatter.format(analytics.activeMonth)
                val dayText = PeakDateFormatter.format(analytics.busiestDay)
                val monthDur = DurationFormatter.formatSpacedHoursMinutes(analytics.activeMonthDurationSeconds)
                add(
                    FactItem(
                        dotColor = semantic.outgoing,
                        text = buildAnnotatedString {
                            append("Your busiest month was ")
                            withStyle(crispWhiteBold) { append(monthText) }
                            append(" with ")
                            withStyle(highlightStyle) { append("${analytics.activeMonthCalls} calls ($monthDur)") }
                            append(", peaking on ")
                            withStyle(crispWhiteBold) { append(dayText) }
                            append(" (${analytics.busiestDayCalls} calls).")
                        },
                    ),
                )
            }

            if (longest != null) {
                val longestDur = DurationFormatter.formatSeconds(longest.durationSeconds)
                add(
                    FactItem(
                        dotColor = Color(0xFF7AD2A9),
                        contactKey = longest.contactKey,
                        text = buildAnnotatedString {
                            append("Your longest conversation lasted ")
                            withStyle(highlightStyle) { append(longestDur) }
                            append(" with ")
                            withStyle(crispWhiteBold) { append(longest.displayName) }
                            append(".")
                        },
                    ),
                )
            }

            val delta = analytics.comparison?.durationDeltaPercent
            if (delta != null && analytics.period.days != null) {
                val direction = if (delta >= 0) "up ${delta}%" else "down ${abs(delta)}%"
                add(
                    FactItem(
                        dotColor = semantic.missed,
                        text = buildAnnotatedString {
                            append("Your talk time is ")
                            withStyle(highlightStyle) { append(direction) }
                            append(" compared to the previous ${analytics.period.days} days.")
                        },
                    ),
                )
            }
        }
    }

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
                    Text(
                        text = "Your Calling Story • ${analytics.period.label}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = semantic.heroOnContainer,
                    )
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = Color.White.copy(alpha = 0.14f),
                    ) {
                        Text(
                            text = "${analytics.breakdown.totalCalls} calls",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
                        )
                    }
                }

                facts.forEach { fact ->
                    val clickableModifier = if (fact.contactKey != null && onOpenContact != null) {
                        Modifier
                            .clip(RoundedCornerShape(14.dp))
                            .clickable { onOpenContact(fact.contactKey) }
                    } else {
                        Modifier
                    }

                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .then(clickableModifier),
                        shape = RoundedCornerShape(14.dp),
                        color = Color.White.copy(alpha = 0.10f),
                        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.14f)),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(top = 6.dp)
                                    .size(7.dp)
                                    .clip(CircleShape)
                                    .background(fact.dotColor),
                            )
                            Text(
                                text = fact.text,
                                style = MaterialTheme.typography.bodyMedium,
                                color = Color.White.copy(alpha = 0.90f),
                            )
                        }
                    }
                }
            }
        }
    }
}

private data class FactItem(
    val dotColor: Color,
    val text: AnnotatedString,
    val contactKey: String? = null,
)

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
