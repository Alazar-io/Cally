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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.CalendarDaySummary
import com.callscope.app.domain.analytics.CalendarMonthGrid
import com.callscope.app.domain.analytics.CalendarPeriodMode
import com.callscope.app.domain.analytics.CallingCalendarSnapshot
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val SelectedDayTitleFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)

private val WeekdayColumnLabels = listOf("Mon", "Tue", "Wed", "Thu", "Fri", "Sat", "Sun")

@Composable
fun CallingCalendarSection(
    snapshot: CallingCalendarSnapshot,
    onSelectMode: (CalendarPeriodMode) -> Unit,
    onNavigatePrevious: () -> Unit,
    onNavigateNext: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalSemanticCallColors.current
    val isDark = MaterialTheme.colorScheme.surface.luminance() < 0.5f

    var selectedDate by remember(
        snapshot.mode,
        snapshot.periodOffset,
        snapshot.defaultSelectedDate,
    ) {
        mutableStateOf(snapshot.defaultSelectedDate)
    }

    val selectedDaySummary = remember(snapshot, selectedDate) {
        snapshot.months
            .asSequence()
            .flatMap { it.days.asSequence() }
            .firstOrNull { it.date == selectedDate }
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        // 1. Mode capsule (Week | Month | Qtr) + quick Today reset when viewing past periods
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Surface(
                shape = RoundedCornerShape(22.dp),
                color = semantic.heroContainer,
                border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
            ) {
                Row(
                    modifier = Modifier.padding(3.dp),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CalendarPeriodMode.entries.forEach { mode ->
                        PeriodSelectorPill(
                            label = mode.label,
                            selected = snapshot.mode == mode,
                            onClick = { onSelectMode(mode) },
                        )
                    }
                }
            }

            if (snapshot.periodOffset < 0) {
                Surface(
                    onClick = { onSelectMode(snapshot.mode) },
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = "Today",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }
            } else {
                Text(
                    text = DurationFormatter.formatSpacedHoursMinutes(snapshot.totalDurationSeconds),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        // 2. Main calendar card
        CallScopeCard {
            // Standard calendar header: <  December 2026 / Dec 14-20  >  + Incoming / Outgoing / Missed totals
            Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    NavStepPill(
                        label = "‹",
                        enabled = snapshot.canNavigatePrevious,
                        onClick = onNavigatePrevious,
                        contentDesc = "Previous period ${snapshot.previousLabel}",
                    )
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 8.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text(
                            text = snapshot.periodTitle,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            text = "${snapshot.totalCalls} calls • ${DurationFormatter.formatSpacedHoursMinutes(snapshot.totalDurationSeconds)}",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                        )
                    }
                    NavStepPill(
                        label = "›",
                        enabled = snapshot.canNavigateNext,
                        onClick = onNavigateNext,
                        contentDesc = "Next period ${snapshot.nextLabel}",
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    SemanticTotalBadge(
                        prefix = "↙",
                        label = "In",
                        count = snapshot.incomingTotal,
                        tint = semantic.incoming,
                    )
                    SemanticTotalBadge(
                        prefix = "↗",
                        label = "Out",
                        count = snapshot.outgoingTotal,
                        tint = semantic.outgoing,
                    )
                    SemanticTotalBadge(
                        prefix = "!",
                        label = "Missed",
                        count = snapshot.missedTotal,
                        tint = semantic.missed,
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))

            // Month grid(s)
            Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.lg)) {
                snapshot.months.forEach { monthGrid ->
                    MonthCalendarBlock(
                        monthGrid = monthGrid,
                        showMonthSubHeader = snapshot.months.size > 1,
                        compactTiles = snapshot.mode == CalendarPeriodMode.QUARTER,
                        isWeekMode = snapshot.mode == CalendarPeriodMode.WEEK,
                        maxDailyCalls = snapshot.maxDailyCalls,
                        selectedDate = selectedDate,
                        isDark = isDark,
                        onSelectDay = { day ->
                            if (!day.isFuture) {
                                selectedDate = day.date
                            }
                        },
                    )
                }
            }

            // Intensity & Missed dot key
            CalendarIntensityLegend(isDark = isDark)

            // Interactive Selected Day Detail Card
            if (selectedDaySummary != null) {
                SelectedDayDetailPanel(day = selectedDaySummary)
            }
        }
    }
}

@Composable
private fun PeriodSelectorPill(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    val semantic = LocalSemanticCallColors.current
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(19.dp),
        color = if (selected) semantic.accentLime else Color.Transparent,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            color = if (selected) semantic.onAccentLime else Color.White.copy(alpha = 0.84f),
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
        )
    }
}

@Composable
private fun NavStepPill(
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    contentDesc: String,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 0.85f else 0.30f),
        modifier = Modifier
            .size(width = 36.dp, height = 34.dp)
            .semantics { contentDescription = contentDesc },
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.38f)
                },
            )
        }
    }
}

@Composable
private fun SemanticTotalBadge(
    prefix: String,
    text: String,
    tint: Color,
) {
    Surface(
        shape = MaterialTheme.shapes.extraSmall,
        color = tint.copy(alpha = 0.13f),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 9.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = prefix,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = tint,
            )
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
}

@Composable
private fun SemanticTotalBadge(
    prefix: String,
    label: String,
    count: Int,
    tint: Color,
) {
    SemanticTotalBadge(prefix = prefix, text = "$label $count", tint = tint)
}

@Composable
private fun MonthCalendarBlock(
    monthGrid: CalendarMonthGrid,
    showMonthSubHeader: Boolean,
    compactTiles: Boolean,
    isWeekMode: Boolean,
    maxDailyCalls: Int,
    selectedDate: LocalDate,
    isDark: Boolean,
    onSelectDay: (CalendarDaySummary) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        if (showMonthSubHeader) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = monthGrid.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "${monthGrid.totalCalls} calls",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Weekday header row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            WeekdayColumnLabels.forEach { dayName ->
                Text(
                    text = dayName,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }

        val cells: List<CalendarDaySummary?> = buildList {
            repeat(monthGrid.leadingEmptyCount) { add(null) }
            addAll(monthGrid.days)
            val remainder = (monthGrid.leadingEmptyCount + monthGrid.days.size) % 7
            if (remainder != 0) {
                repeat(7 - remainder) { add(null) }
            }
        }

        val rows = cells.chunked(7)
        val tileHeight = when {
            compactTiles -> 44.dp
            isWeekMode -> 64.dp
            else -> 50.dp
        }

        Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
            rows.forEach { weekRow ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    weekRow.forEach { day ->
                        if (day == null) {
                            Spacer(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(tileHeight),
                            )
                        } else {
                            DailyActivityTile(
                                day = day,
                                selected = day.date == selectedDate,
                                maxDailyCalls = maxDailyCalls,
                                isWeekMode = isWeekMode,
                                isDark = isDark,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(tileHeight),
                                onClick = { onSelectDay(day) },
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DailyActivityTile(
    day: CalendarDaySummary,
    selected: Boolean,
    maxDailyCalls: Int,
    isWeekMode: Boolean,
    isDark: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalSemanticCallColors.current
    val ratio = if (maxDailyCalls > 0) day.totalCalls.toFloat() / maxDailyCalls.toFloat() else 0f

    val tileColors = resolveTilePalette(
        isFuture = day.isFuture,
        totalCalls = day.totalCalls,
        ratio = ratio,
        isDark = isDark,
        surfaceVariant = MaterialTheme.colorScheme.surfaceVariant,
        onSurface = MaterialTheme.colorScheme.onSurface,
        onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    val borderStroke = when {
        selected -> BorderStroke(1.8.dp, MaterialTheme.colorScheme.primary)
        day.isToday && !day.isFuture -> BorderStroke(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.75f))
        !day.isFuture && day.totalCalls == 0 -> BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
        else -> null
    }

    val tileDesc = buildString {
        append(SelectedDayTitleFormatter.format(day.date))
        if (day.isFuture) {
            append(", future date")
        } else {
            append(", ${day.totalCalls} calls")
            if (day.missedCount > 0) append(", ${day.missedCount} missed")
        }
    }

    val shape = RoundedCornerShape(10.dp)
    Box(
        modifier = modifier
            .clip(shape)
            .background(tileColors.container)
            .then(
                if (borderStroke != null) {
                    Modifier.border(borderStroke, shape)
                } else {
                    Modifier
                }
            )
            .then(
                if (!day.isFuture) {
                    Modifier.clickable(onClick = onClick)
                } else {
                    Modifier
                }
            )
            .semantics { contentDescription = tileDesc }
            .padding(horizontal = 5.dp, vertical = 4.dp),
    ) {
        // Top row: Day number + missed-call dot indicator
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopStart),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = day.date.dayOfMonth.toString(),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = if (day.isToday || day.totalCalls > 0) FontWeight.SemiBold else FontWeight.Normal,
                color = tileColors.dayText,
                maxLines = 1,
            )

            if (!day.isFuture && day.missedCount > 0) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .then(
                            if (tileColors.highContrastOverlay) {
                                Modifier.border(1.dp, Color(0xFFFFFFFF).copy(alpha = 0.85f), CircleShape)
                            } else {
                                Modifier
                            }
                        )
                        .background(if (tileColors.highContrastOverlay) Color(0xFFFF7A70) else semantic.missed),
                )
            }
        }

        // Bottom metric: active daily call count (plus duration in Week mode for deeper daily detail)
        if (!day.isFuture && day.totalCalls > 0) {
            Column(
                modifier = Modifier.align(Alignment.BottomStart),
                verticalArrangement = Arrangement.spacedBy(1.dp),
            ) {
                Text(
                    text = "${day.totalCalls}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold,
                    color = tileColors.countText,
                    maxLines = 1,
                )
                if (isWeekMode && day.totalDurationSeconds > 0L) {
                    val compactDur = DurationFormatter.formatSpacedHoursMinutes(day.totalDurationSeconds)
                        .replace(" ", "")
                    Text(
                        text = compactDur,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontSize = androidx.compose.ui.unit.TextUnit(9.5f, androidx.compose.ui.unit.TextUnitType.Sp),
                        ),
                        color = tileColors.dayText.copy(alpha = 0.84f),
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

private data class TilePalette(
    val container: Color,
    val dayText: Color,
    val countText: Color,
    val highContrastOverlay: Boolean,
)

private fun resolveTilePalette(
    isFuture: Boolean,
    totalCalls: Int,
    ratio: Float,
    isDark: Boolean,
    surfaceVariant: Color,
    onSurface: Color,
    onSurfaceVariant: Color,
): TilePalette {
    if (isFuture) {
        return TilePalette(
            container = Color.Transparent,
            dayText = onSurfaceVariant.copy(alpha = 0.34f),
            countText = Color.Transparent,
            highContrastOverlay = false,
        )
    }

    if (totalCalls <= 0) {
        return TilePalette(
            container = surfaceVariant.copy(alpha = 0.28f),
            dayText = onSurfaceVariant.copy(alpha = 0.72f),
            countText = onSurfaceVariant,
            highContrastOverlay = false,
        )
    }

    return if (isDark) {
        when {
            ratio <= 0.25f -> TilePalette(Color(0xFF152820), Color(0xFFE7F0EC), Color(0xFF7AD2A9), false)
            ratio <= 0.50f -> TilePalette(Color(0xFF1D3F30), Color(0xFFF2F6F4), Color(0xFF9BE6C3), false)
            ratio <= 0.75f -> TilePalette(Color(0xFF2A664C), Color(0xFFFFFFFF), Color(0xFFBCE842), false)
            else -> TilePalette(Color(0xFF3E8E69), Color(0xFFFFFFFF), Color(0xFFBCE842), true)
        }
    } else {
        when {
            ratio <= 0.25f -> TilePalette(Color(0xFFEAEFED), Color(0xFF091C14), Color(0xFF0B3B2B), false)
            ratio <= 0.50f -> TilePalette(Color(0xFFC5DFD3), Color(0xFF091C14), Color(0xFF0B3B2B), false)
            ratio <= 0.75f -> TilePalette(Color(0xFF5E9E84), Color(0xFFFFFFFF), Color(0xFFF2F7F5), false)
            else -> TilePalette(Color(0xFF0B3B2B), Color(0xFFFFFFFF), Color(0xFFC5EE4B), true)
        }
    }
}

@Composable
private fun CalendarIntensityLegend(isDark: Boolean) {
    val semantic = LocalSemanticCallColors.current
    val swatches = if (isDark) {
        listOf(Color(0xFF152820), Color(0xFF1D3F30), Color(0xFF2A664C), Color(0xFF3E8E69))
    } else {
        listOf(Color(0xFFEAEFED), Color(0xFFC5DFD3), Color(0xFF5E9E84), Color(0xFF0B3B2B))
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "Volume:",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            swatches.forEach { color ->
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(RoundedCornerShape(2.dp))
                        .background(color),
                )
            }
        }

        Row(
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(semantic.missed),
            )
            Text(
                text = "Has missed calls",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedDayDetailPanel(day: CalendarDaySummary) {
    val semantic = LocalSemanticCallColors.current
    val dateLabel = SelectedDayTitleFormatter.format(day.date)
    val headerText = if (day.isToday) "$dateLabel • Today" else dateLabel

    Surface(
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CallScopeSpacing.md),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = headerText,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = DurationFormatter.formatSeconds(day.totalDurationSeconds),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
            }

            if (day.totalCalls == 0) {
                Text(
                    text = "No cellular calls recorded on this date.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "${day.totalCalls} total (${day.completedCalls} completed)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Avg ${DurationFormatter.formatSeconds(day.averageDurationSeconds)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    SemanticTotalBadge(
                        prefix = "↙",
                        text = "In ${day.incomingCount}",
                        tint = semantic.incoming,
                    )
                    val outText = if (day.outgoingAttemptedCount > 0) {
                        "Out ${day.outgoingCompletedCount} (+${day.outgoingAttemptedCount} unans.)"
                    } else {
                        "Out ${day.outgoingTotalCount}"
                    }
                    SemanticTotalBadge(
                        prefix = "↗",
                        text = outText,
                        tint = semantic.outgoing,
                    )
                    if (day.missedCount > 0) {
                        SemanticTotalBadge(
                            prefix = "!",
                            text = "Missed ${day.missedCount}",
                            tint = semantic.missed,
                        )
                    }
                    if (day.rejectedBlockedCount > 0) {
                        SemanticTotalBadge(
                            prefix = "×",
                            text = "Rej/Blk ${day.rejectedBlockedCount}",
                            tint = semantic.rejected,
                        )
                    }
                }
            }
        }
    }
}
