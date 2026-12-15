package com.callscope.app.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.callscope.app.R
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.ContributionDayCell
import com.callscope.app.domain.analytics.ContributionHeatmapEngine
import com.callscope.app.domain.analytics.ContributionHeatmapSnapshot
import com.callscope.app.domain.analytics.HeatmapIntensityMetric
import com.callscope.app.domain.analytics.HeatmapRangeFilter
import com.callscope.app.domain.analytics.HeatmapTypeFilter
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ContributionDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)
private val ArchiveSpanDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, yyyy", Locale.US)
private val ArchiveSpanShortFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d", Locale.US)

private enum class HeatmapViewMode(val label: String) {
    DAILY_GRID("Daily Grid"),
    WEEKLY_24H("Weekly 24h"),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityHeatmapCard(
    records: List<ArchivedCallRecord>,
    selectedPeriod: AnalyticsPeriod,
    modifier: Modifier = Modifier,
) {
    val zoneId = remember { ZoneId.systemDefault() }
    val availableYears = remember(records) {
        ContributionHeatmapEngine.extractAvailableYears(records, zoneId)
    }

    var viewMode by rememberSaveable { mutableStateOf(HeatmapViewMode.DAILY_GRID) }
    var selectedTypeFilter by rememberSaveable { mutableStateOf(HeatmapTypeFilter.ALL) }
    var selectedMetric by rememberSaveable { mutableStateOf(HeatmapIntensityMetric.CALLS) }
    var rangeKey by rememberSaveable { mutableStateOf("FULL") }
    var filterSheetOpen by remember { mutableStateOf(false) }

    val activeRangeFilter = remember(rangeKey) {
        when {
            rangeKey == "30D" -> HeatmapRangeFilter.Last30Days
            rangeKey == "90D" -> HeatmapRangeFilter.Last90Days
            rangeKey == "6M" -> HeatmapRangeFilter.Last6Months
            rangeKey == "1Y" -> HeatmapRangeFilter.Last12Months
            rangeKey.startsWith("YEAR_") -> {
                val yr = rangeKey.removePrefix("YEAR_").toIntOrNull()
                if (yr != null) HeatmapRangeFilter.Year(yr) else HeatmapRangeFilter.AllTime
            }

            else -> HeatmapRangeFilter.AllTime
        }
    }

    val contributionSnapshot = remember(records, activeRangeFilter, selectedTypeFilter, selectedMetric) {
        ContributionHeatmapEngine.computeContributionGrid(
            records = records,
            rangeFilter = activeRangeFilter,
            typeFilter = selectedTypeFilter,
            intensityMetric = selectedMetric,
            zoneId = zoneId,
        )
    }

    val weeklySnapshot = remember(records, activeRangeFilter, selectedTypeFilter, selectedMetric) {
        ContributionHeatmapEngine.computeWeeklyHourMatrix(
            records = records,
            rangeFilter = activeRangeFilter,
            typeFilter = selectedTypeFilter,
            intensityMetric = selectedMetric,
            zoneId = zoneId,
        )
    }

    val activeFilterCount = remember(rangeKey, selectedTypeFilter, selectedMetric) {
        var count = 0
        if (rangeKey != "FULL") count++
        if (selectedTypeFilter != HeatmapTypeFilter.ALL) count++
        if (selectedMetric != HeatmapIntensityMetric.CALLS) count++
        count
    }

    val resetAllFilters: () -> Unit = {
        rangeKey = "FULL"
        selectedTypeFilter = HeatmapTypeFilter.ALL
        selectedMetric = HeatmapIntensityMetric.CALLS
    }

    val archiveSpanText = remember(contributionSnapshot.earliestArchiveDate, contributionSnapshot.latestArchiveDate) {
        val start = contributionSnapshot.earliestArchiveDate
        val end = contributionSnapshot.latestArchiveDate
        if (start != null && end != null) {
            if (start.year == end.year) {
                "${ArchiveSpanShortFormatter.format(start)} – ${ArchiveSpanDateFormatter.format(end)}"
            } else {
                "${ArchiveSpanDateFormatter.format(start)} – ${ArchiveSpanDateFormatter.format(end)}"
            }
        } else {
            "No local archive yet"
        }
    }

    val semantic = LocalSemanticCallColors.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    CallScopeCard(modifier = modifier) {
        // Header + Mode Capsule (Daily Grid | Weekly 24h)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = if (viewMode == HeatmapViewMode.DAILY_GRID) {
                        "${contributionSnapshot.totalCalls} calls • ${DurationFormatter.formatSpacedHoursMinutes(contributionSnapshot.totalDurationSeconds)}"
                    } else {
                        "${weeklySnapshot.totalCalls} calls • ${DurationFormatter.formatSpacedHoursMinutes(weeklySnapshot.totalDurationSeconds)}"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Local archive: $archiveSpanText",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = semantic.heroContainer,
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    HeatmapViewMode.entries.forEach { mode ->
                        val isSelected = viewMode == mode
                        Surface(
                            onClick = { viewMode = mode },
                            shape = RoundedCornerShape(15.dp),
                            color = if (isSelected) semantic.accentLime else Color.Transparent,
                        ) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isSelected) semantic.onAccentLime else Color.White.copy(alpha = 0.84f),
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        // Modern single-row compact filter bar (matches History's acclaimed Filters + 1-tap chips UX)
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                onClick = { filterSheetOpen = true },
                shape = RoundedCornerShape(16.dp),
                color = if (activeFilterCount > 0) {
                    MaterialTheme.colorScheme.primaryContainer
                } else {
                    MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                },
                border = if (activeFilterCount == 0 && isLight) {
                    BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f))
                } else {
                    null
                },
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Icon(
                        painter = painterResource(R.drawable.ic_filter),
                        contentDescription = "Heatmap filters",
                        modifier = Modifier.size(15.dp),
                        tint = if (activeFilterCount > 0) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                    )
                    Text(
                        text = if (activeFilterCount > 0) "Filters • $activeFilterCount" else "Filters",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (activeFilterCount > 0) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                    )
                }
            }

            // Quick 1-tap toggle for Call Count vs Talk Time intensity
            val durationActive = selectedMetric == HeatmapIntensityMetric.DURATION
            QuickHeatmapPill(
                label = if (durationActive) "Talk Time ×" else "Talk Time",
                active = durationActive,
                isLight = isLight,
                onClick = {
                    selectedMetric = if (durationActive) {
                        HeatmapIntensityMetric.CALLS
                    } else {
                        HeatmapIntensityMetric.DURATION
                    }
                },
            )

            // Active non-default range badge (removable in 1 tap)
            if (rangeKey != "FULL") {
                QuickHeatmapPill(
                    label = "${activeRangeFilter.label} ×",
                    active = true,
                    isLight = isLight,
                    onClick = { rangeKey = "FULL" },
                )
            }

            // 1-tap Call Direction pills (tap to focus Incoming / Outgoing / Missed; tap again to clear)
            listOf(
                HeatmapTypeFilter.INCOMING,
                HeatmapTypeFilter.OUTGOING,
                HeatmapTypeFilter.MISSED,
            ).forEach { dir ->
                val isDirActive = selectedTypeFilter == dir
                QuickHeatmapPill(
                    label = if (isDirActive) "${dir.label} ×" else dir.label,
                    active = isDirActive,
                    isLight = isLight,
                    onClick = {
                        selectedTypeFilter = if (isDirActive) HeatmapTypeFilter.ALL else dir
                    },
                )
            }

            if (activeFilterCount > 0) {
                TextButton(onClick = resetAllFilters) {
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }

        if (viewMode == HeatmapViewMode.DAILY_GRID) {
            DailyArchiveContributionGrid(snapshot = contributionSnapshot)
        } else {
            WeekdayHourHeatmap(
                heatmapCounts = weeklySnapshot.countsBySlot,
                maxCount = weeklySnapshot.countsBySlot.values.maxOrNull() ?: 0,
                durationsBySlot = weeklySnapshot.durationsBySlot,
                byDuration = selectedMetric == HeatmapIntensityMetric.DURATION,
                maxDurationSeconds = weeklySnapshot.maxValue,
            )
        }
    }

    if (filterSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { filterSheetOpen = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            HeatmapFilterSheetContent(
                initialRangeKey = rangeKey,
                initialTypeFilter = selectedTypeFilter,
                initialMetric = selectedMetric,
                availableYears = availableYears,
                archiveSpanText = archiveSpanText,
                totalArchivedRecords = records.size,
                onApply = { newRange, newType, newMetric ->
                    rangeKey = newRange
                    selectedTypeFilter = newType
                    selectedMetric = newMetric
                    filterSheetOpen = false
                },
                onResetAll = {
                    resetAllFilters()
                    filterSheetOpen = false
                },
            )
        }
    }
}

@Composable
private fun QuickHeatmapPill(
    label: String,
    active: Boolean,
    isLight: Boolean,
    onClick: () -> Unit,
) {
    val semantic = LocalSemanticCallColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = when {
            active && isLight -> semantic.heroContainer
            active -> semantic.accentLime
            else -> MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f)
        },
        border = if (!active && isLight) {
            BorderStroke(0.65.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
        } else {
            null
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            color = when {
                active && isLight -> Color.White
                active -> semantic.onAccentLime
                else -> MaterialTheme.colorScheme.onSurfaceVariant
            },
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeatmapFilterSheetContent(
    initialRangeKey: String,
    initialTypeFilter: HeatmapTypeFilter,
    initialMetric: HeatmapIntensityMetric,
    availableYears: List<Int>,
    archiveSpanText: String,
    totalArchivedRecords: Int,
    onApply: (String, HeatmapTypeFilter, HeatmapIntensityMetric) -> Unit,
    onResetAll: () -> Unit,
) {
    var draftRange by remember(initialRangeKey) { mutableStateOf(initialRangeKey) }
    var draftType by remember(initialTypeFilter) { mutableStateOf(initialTypeFilter) }
    var draftMetric by remember(initialMetric) { mutableStateOf(initialMetric) }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = CallScopeSpacing.lg)
            .padding(bottom = 28.dp),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Heatmap Filters",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
            )
            TextButton(onClick = onResetAll) {
                Text("Reset All")
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Color Intensity By",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeatmapIntensityMetric.entries.forEach { metric ->
                    FilterChip(
                        selected = draftMetric == metric,
                        onClick = { draftMetric = metric },
                        label = { Text(metric.label) },
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Call Direction",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                HeatmapTypeFilter.entries.forEach { typeFilter ->
                    FilterChip(
                        selected = draftType == typeFilter,
                        onClick = { draftType = typeFilter },
                        label = { Text(typeFilter.label) },
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                text = "Date Range",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val rangeChoices = buildList {
                add("FULL" to "Entire Archive")
                add("30D" to "Last 30 Days")
                add("90D" to "Last 90 Days")
                add("6M" to "Last 6 Months")
                add("1Y" to "Last 12 Months")
                if (availableYears.size > 1) {
                    availableYears.forEach { year -> add("YEAR_$year" to year.toString()) }
                }
            }
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rangeChoices.forEach { (key, label) ->
                    FilterChip(
                        selected = draftRange == key,
                        onClick = { draftRange = key },
                        label = { Text(label) },
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                }
            }
            Text(
                text = "Archive coverage: $archiveSpanText ($totalArchivedRecords calls).",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Button(
            onClick = { onApply(draftRange, draftType, draftMetric) },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text("Apply Heatmap Filters")
        }
    }
}

@Composable
private fun DailyArchiveContributionGrid(snapshot: ContributionHeatmapSnapshot) {
    val semantic = LocalSemanticCallColors.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    val emptyColor = if (isLight) Color(0xFFEAEFED) else Color(0xFF15241E)
    val level1 = if (isLight) Color(0xFFCDE1D8) else Color(0xFF1A3A2C)
    val level2 = if (isLight) Color(0xFF8DBEAA) else Color(0xFF255B44)
    val level3 = if (isLight) Color(0xFF2E7C5E) else Color(0xFF358663)
    val peakColor = if (isLight) Color(0xFF0B3B2B) else semantic.accentLime
    val selectedOutline = MaterialTheme.colorScheme.onSurface

    val cellSize = 12.dp
    val cellGap = 3.dp
    val columnStep = cellSize + cellGap
    val safeMax = snapshot.maxCellValue.coerceAtLeast(1L)

    var selectedDate by remember(
        snapshot.rangeFilter,
        snapshot.typeFilter,
        snapshot.intensityMetric,
        snapshot.defaultSelectedDate,
    ) {
        mutableStateOf(snapshot.defaultSelectedDate)
    }

    val selectedCell: ContributionDayCell? = remember(snapshot, selectedDate) {
        snapshot.weeks
            .asSequence()
            .flatMap { it.days.asSequence() }
            .firstOrNull { it.date == selectedDate && it.isInRange && !it.isFuture }
    }

    val scrollState = rememberScrollState()
    LaunchedEffect(snapshot.weeks.size, snapshot.rangeFilter) {
        val targetMax = snapshotFlow { scrollState.maxValue }.filter { it > 0 }.first()
        scrollState.scrollTo(targetMax)
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Daily activity heatmap showing ${snapshot.totalCalls} calls across ${snapshot.activeDays} days"
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (selectedCell != null) {
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = ContributionDateFormatter.format(selectedCell.date),
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    val rightLabel = if (selectedCell.callCount > 0) {
                        val dur = if (selectedCell.totalDurationSeconds > 0L) {
                            " • ${DurationFormatter.formatSpacedHoursMinutes(selectedCell.totalDurationSeconds)}"
                        } else {
                            ""
                        }
                        "${selectedCell.callCount} ${if (selectedCell.callCount == 1) "call" else "calls"}$dur"
                    } else {
                        "No calls"
                    }
                    Text(
                        text = rightLabel,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        if (snapshot.weeks.isEmpty()) {
            Text(
                text = "No archived calls match this filter.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        } else {
            val totalGridWidth = columnStep * snapshot.weeks.size

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.width(30.dp),
                    verticalArrangement = Arrangement.spacedBy(cellGap),
                ) {
                    Spacer(modifier = Modifier.height(16.dp))
                    DayOfWeek.entries.forEach { day ->
                        val label = when (day) {
                            DayOfWeek.MONDAY -> "Mon"
                            DayOfWeek.WEDNESDAY -> "Wed"
                            DayOfWeek.FRIDAY -> "Fri"
                            else -> ""
                        }
                        Box(
                            modifier = Modifier.height(cellSize),
                            contentAlignment = Alignment.CenterStart,
                        ) {
                            if (label.isNotEmpty()) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                Column(
                    modifier = Modifier
                        .weight(1f)
                        .horizontalScroll(scrollState),
                    verticalArrangement = Arrangement.spacedBy(cellGap),
                ) {
                    Box(
                        modifier = Modifier
                            .width(totalGridWidth)
                            .height(16.dp),
                    ) {
                        var lastShownXIndex = -10
                        snapshot.weeks.forEachIndexed { idx, col ->
                            val lbl = col.monthHeaderLabel
                            if (lbl != null && (idx - lastShownXIndex) >= 2) {
                                lastShownXIndex = idx
                                Text(
                                    text = lbl,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.offset(x = columnStep * idx),
                                )
                            }
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(cellGap)) {
                        snapshot.weeks.forEach { week ->
                            Column(verticalArrangement = Arrangement.spacedBy(cellGap)) {
                                week.days.forEach { cell ->
                                    if (!cell.isInRange || cell.isFuture) {
                                        Spacer(modifier = Modifier.size(cellSize))
                                    } else {
                                        val metricVal = when (snapshot.intensityMetric) {
                                            HeatmapIntensityMetric.CALLS -> cell.callCount.toLong()
                                            HeatmapIntensityMetric.DURATION -> cell.totalDurationSeconds
                                        }
                                        val ratio = metricVal.toFloat() / safeMax.toFloat()
                                        val fillColor = when {
                                            metricVal <= 0L -> emptyColor
                                            ratio >= 0.78f -> peakColor
                                            ratio >= 0.52f -> level3
                                            ratio >= 0.25f -> level2
                                            else -> level1
                                        }
                                        val isSelected = selectedDate == cell.date
                                        Box(
                                            modifier = Modifier
                                                .size(cellSize)
                                                .clip(RoundedCornerShape(3.dp))
                                                .background(fillColor)
                                                .then(
                                                    if (isSelected) {
                                                        Modifier.border(1.5.dp, selectedOutline, RoundedCornerShape(3.dp))
                                                    } else {
                                                        Modifier
                                                    }
                                                )
                                                .clickable { selectedDate = cell.date },
                                        )
                                    }
                                }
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
                Text(
                    text = if (snapshot.longestStreakDays > 1) {
                        "Best streak: ${snapshot.longestStreakDays} days"
                    } else {
                        "Scroll horizontally across weeks"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Text(
                        text = "Less",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    listOf(emptyColor, level1, level2, level3, peakColor).forEach { swatch ->
                        Box(
                            modifier = Modifier
                                .size(10.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(swatch),
                        )
                    }
                    Text(
                        text = "More",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}
