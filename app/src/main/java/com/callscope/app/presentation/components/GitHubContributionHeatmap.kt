package com.callscope.app.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.ContributionDayCell
import com.callscope.app.domain.analytics.ContributionHeatmapEngine
import com.callscope.app.domain.analytics.ContributionHeatmapSnapshot
import com.callscope.app.domain.analytics.HeatmapRangeFilter
import com.callscope.app.domain.analytics.HeatmapTypeFilter
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.first
import java.time.DayOfWeek
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val ContributionDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)

private enum class HeatmapViewMode(val label: String) {
    DAILY_GRID("Daily Grid"),
    WEEKLY_24H("Weekly 24h"),
}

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
    var typeMenuExpanded by remember { mutableStateOf(false) }
    // Default to FULL archive so single-quarter/multi-month archives fill cleanly without empty padding
    var rangeKey by rememberSaveable { mutableStateOf("FULL") }
    var weeklyPeriod by rememberSaveable { mutableStateOf(selectedPeriod) }

    val activeRangeFilter = remember(rangeKey) {
        when {
            rangeKey == "3M" -> HeatmapRangeFilter.Last3Months
            rangeKey == "6M" -> HeatmapRangeFilter.Last6Months
            rangeKey == "1Y" -> HeatmapRangeFilter.Last12Months
            rangeKey.startsWith("YEAR_") -> {
                val yr = rangeKey.removePrefix("YEAR_").toIntOrNull()
                if (yr != null) HeatmapRangeFilter.Year(yr) else HeatmapRangeFilter.AllTime
            }

            else -> HeatmapRangeFilter.AllTime
        }
    }

    val contributionSnapshot = remember(records, activeRangeFilter, selectedTypeFilter) {
        ContributionHeatmapEngine.computeContributionGrid(
            records = records,
            rangeFilter = activeRangeFilter,
            typeFilter = selectedTypeFilter,
            zoneId = zoneId,
        )
    }

    val weeklyMatrix = remember(records, weeklyPeriod, selectedTypeFilter) {
        ContributionHeatmapEngine.computeWeeklyHourMatrix(
            records = records,
            period = weeklyPeriod,
            typeFilter = selectedTypeFilter,
            zoneId = zoneId,
        )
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
                        val totalWeekly = weeklyMatrix.first.values.sum()
                        "$totalWeekly calls • ${weeklyPeriod.label}"
                    },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = if (viewMode == HeatmapViewMode.DAILY_GRID) {
                        "${contributionSnapshot.activeDays} active days • ${contributionSnapshot.rangeFilter.label}"
                    } else {
                        "Weekly Day × AM/PM Hour rhythm"
                    },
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

        // Standard 2-part filter bar: Call-Type dropdown on left, clean Range selector on right
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box {
                val typeFiltered = selectedTypeFilter != HeatmapTypeFilter.ALL
                Surface(
                    onClick = { typeMenuExpanded = true },
                    shape = RoundedCornerShape(16.dp),
                    color = if (typeFiltered) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                    },
                    border = if (!typeFiltered && isLight) {
                        BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                    } else {
                        null
                    },
                ) {
                    Text(
                        text = "${selectedTypeFilter.label} ▾",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (typeFiltered) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }

                DropdownMenu(
                    expanded = typeMenuExpanded,
                    onDismissRequest = { typeMenuExpanded = false },
                ) {
                    HeatmapTypeFilter.entries.forEach { option ->
                        DropdownMenuItem(
                            text = {
                                Text(
                                    text = if (option == selectedTypeFilter) "✓  ${option.label}" else option.label,
                                    fontWeight = if (option == selectedTypeFilter) FontWeight.Bold else FontWeight.Normal,
                                )
                            },
                            onClick = {
                                selectedTypeFilter = option
                                typeMenuExpanded = false
                            },
                        )
                    }
                }
            }

            Row(
                modifier = Modifier
                    .weight(1f)
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (viewMode == HeatmapViewMode.DAILY_GRID) {
                    val rangeOptions = buildList {
                        add("3M" to "3M")
                        add("6M" to "6M")
                        add("1Y" to "1Y")
                        if (availableYears.size > 1) {
                            availableYears.forEach { year ->
                                add("YEAR_$year" to year.toString())
                            }
                        }
                        add("FULL" to "Full")
                    }
                    rangeOptions.forEach { (key, label) ->
                        HeatmapFilterChip(
                            label = label,
                            selected = rangeKey == key,
                            isLight = isLight,
                            onClick = { rangeKey = key },
                        )
                    }
                } else {
                    AnalyticsPeriod.entries.forEach { period ->
                        val chipLabel = if (period == AnalyticsPeriod.ALL_TIME) "Max" else period.label
                        HeatmapFilterChip(
                            label = chipLabel,
                            selected = weeklyPeriod == period,
                            isLight = isLight,
                            onClick = { weeklyPeriod = period },
                        )
                    }
                }
            }
        }

        if (viewMode == HeatmapViewMode.DAILY_GRID) {
            DailyArchiveContributionGrid(snapshot = contributionSnapshot)
        } else {
            WeekdayHourHeatmap(
                heatmapCounts = weeklyMatrix.first,
                maxCount = weeklyMatrix.second,
            )
        }
    }
}

@Composable
private fun HeatmapFilterChip(
    label: String,
    selected: Boolean,
    isLight: Boolean,
    onClick: () -> Unit,
) {
    val semantic = LocalSemanticCallColors.current
    FilterChip(
        selected = selected,
        onClick = onClick,
        label = {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            )
        },
        shape = RoundedCornerShape(16.dp),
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
            containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.50f),
            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
            selectedContainerColor = if (isLight) semantic.heroContainer else semantic.accentLime,
            selectedLabelColor = if (isLight) Color.White else semantic.onAccentLime,
        ),
    )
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
    val safeMax = snapshot.maxDailyCalls.coerceAtLeast(1)

    var selectedDate by remember(snapshot.rangeFilter, snapshot.typeFilter, snapshot.defaultSelectedDate) {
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
                            if (lbl != null && (idx - lastShownXIndex) >= 3) {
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
                                        val ratio = cell.callCount.toFloat() / safeMax.toFloat()
                                        val fillColor = when {
                                            cell.callCount == 0 -> emptyColor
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
