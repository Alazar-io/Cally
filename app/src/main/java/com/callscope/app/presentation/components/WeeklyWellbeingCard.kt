package com.callscope.app.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.WeeklyReportSnapshot
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val WeeklyDayInspectionFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)

/**
 * Samsung Digital Wellbeing-inspired Weekly Report section featuring:
 * - Week switcher pills (e.g. W47..W50) & full date range label
 * - Daily average talk time headline + Bars/Line visualization toggle
 * - Explicit Y-axis unit scale (hours / minutes / seconds) + dashed daily average line
 * - Interactive M..S day inspection + Incoming vs Outgoing dual-pill capsule comparison
 */
@Composable
fun WeeklyWellbeingSection(
    reports: List<WeeklyReportSnapshot>,
    modifier: Modifier = Modifier,
) {
    if (reports.isEmpty()) return

    var selectedWeekIndex by remember(reports.size) { mutableIntStateOf(reports.lastIndex) }
    val safeIndex = selectedWeekIndex.coerceIn(0, reports.lastIndex)
    val week = reports[safeIndex]

    var chartStyle by remember { mutableStateOf(ChartDisplayStyle.BARS) }
    var selectedDayIdx by remember(safeIndex, reports) { mutableStateOf<Int?>(null) }

    val semantic = LocalSemanticCallColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val avgLineColor = semantic.missed.copy(alpha = 0.72f)

    val maxDayDuration = week.dailyBuckets.maxOfOrNull { it.totalDurationSeconds } ?: 0L
    val axisScale = remember(maxDayDuration, week.dailyAverageDurationSeconds) {
        val peak = maxOf(maxDayDuration, week.dailyAverageDurationSeconds)
        DurationFormatter.computeDurationAxisScale(peak)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        // Week range header + W47..W50 pills
        Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
            Text(
                text = week.dateRangeLabel,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
            ) {
                reports.forEachIndexed { idx, item ->
                    val isSelected = idx == safeIndex
                    Surface(
                        onClick = { selectedWeekIndex = idx },
                        shape = MaterialTheme.shapes.extraLarge,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.surfaceVariant
                        } else {
                            Color.Transparent
                        },
                    ) {
                        Text(
                            text = item.weekPillLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onSurface
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }

        // Main Weekly Chart Card
        CallScopeCard {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top,
            ) {
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = DurationFormatter.formatSpacedHoursMinutes(week.dailyAverageDurationSeconds),
                        style = MaterialTheme.typography.displaySmall,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "Daily average talk time • ${DurationFormatter.formatSpacedHoursMinutes(week.totalDurationSeconds)} total",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                ChartStyleTogglePill(
                    style = chartStyle,
                    onSelectStyle = { chartStyle = it },
                )
            }

            Spacer(modifier = Modifier.height(4.dp))

            // Chart body with right-aligned Y-axis unit labels + dashed daily avg line
            val chartHeight = 148.dp
            val maxSec = axisScale.maxValueSeconds.coerceAtLeast(1L).toFloat()
            val avgFraction = (week.dailyAverageDurationSeconds.toFloat() / maxSec).coerceIn(0f, 1f)

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Canvas(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(chartHeight)
                            .semantics {
                                contentDescription = "Weekly daily talk time chart for ${week.weekPillLabel}"
                            },
                    ) {
                        // 3 horizontal reference gridlines (top, 2/3, 1/3, baseline)
                        listOf(0f, 0.333f, 0.666f, 1f).forEach { frac ->
                            val y = size.height * frac
                            drawLine(
                                color = gridColor,
                                start = Offset(0f, y),
                                end = Offset(size.width, y),
                                strokeWidth = 1.dp.toPx(),
                            )
                        }

                        val slotWidth = size.width / 7f

                        if (chartStyle == ChartDisplayStyle.BARS) {
                            val barWidth = (slotWidth * 0.44f).coerceIn(10.dp.toPx(), 24.dp.toPx())
                            week.dailyBuckets.forEachIndexed { idx, bucket ->
                                val valueFrac = (bucket.totalDurationSeconds.toFloat() / maxSec).coerceIn(0f, 1f)
                                if (valueFrac > 0f) {
                                    val barHeight = (valueFrac * size.height).coerceAtLeast(barWidth * 0.6f)
                                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                                    val color = if (selectedDayIdx == null || selectedDayIdx == idx) {
                                        primaryColor
                                    } else {
                                        primaryColor.copy(alpha = 0.42f)
                                    }
                                    drawRoundRect(
                                        color = color,
                                        topLeft = Offset(left, size.height - barHeight),
                                        size = Size(barWidth, barHeight),
                                        cornerRadius = CornerRadius(barWidth / 2f, barWidth / 2f),
                                    )
                                }
                            }
                        } else {
                            // Line + subtle area + points
                            val pts = week.dailyBuckets.mapIndexed { idx, bucket ->
                                val x = idx * slotWidth + slotWidth / 2f
                                val frac = (bucket.totalDurationSeconds.toFloat() / maxSec).coerceIn(0f, 1f)
                                val y = size.height - frac * size.height
                                Offset(x, y)
                            }
                            if (pts.isNotEmpty()) {
                                val linePath = Path().apply {
                                    moveTo(pts.first().x, pts.first().y)
                                    for (i in 1 until pts.size) {
                                        val prev = pts[i - 1]
                                        val curr = pts[i]
                                        val midX = (prev.x + curr.x) / 2f
                                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                                    }
                                }
                                val fillPath = Path().apply {
                                    addPath(linePath)
                                    lineTo(pts.last().x, size.height)
                                    lineTo(pts.first().x, size.height)
                                    close()
                                }
                                drawPath(path = fillPath, color = primaryColor.copy(alpha = 0.14f))
                                drawPath(
                                    path = linePath,
                                    color = primaryColor,
                                    style = Stroke(width = 3.dp.toPx(), cap = StrokeCap.Round),
                                )
                                pts.forEachIndexed { idx, pt ->
                                    val radius = if (selectedDayIdx == idx) 5.5.dp.toPx() else 3.8.dp.toPx()
                                    drawCircle(color = primaryColor, radius = radius, center = pt)
                                }
                            }
                        }

                        // Dashed daily average reference line
                        if (week.dailyAverageDurationSeconds > 0L) {
                            val avgY = size.height * (1f - avgFraction)
                            drawLine(
                                color = avgLineColor,
                                start = Offset(0f, avgY),
                                end = Offset(size.width, avgY),
                                strokeWidth = 1.4.dp.toPx(),
                                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 9f)),
                            )
                        }
                    }

                    Spacer(modifier = Modifier.height(6.dp))

                    // Interactive M T W T F S S day selector row
                    Row(modifier = Modifier.fillMaxWidth()) {
                        week.dailyBuckets.forEachIndexed { idx, bucket ->
                            val isDaySelected = selectedDayIdx == idx
                            Text(
                                text = bucket.letterLabel,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isDaySelected) FontWeight.Bold else FontWeight.Medium,
                                color = if (isDaySelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(MaterialTheme.shapes.extraSmall)
                                    .clickable {
                                        selectedDayIdx = if (selectedDayIdx == idx) null else idx
                                    }
                                    .padding(vertical = 4.dp),
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(8.dp))

                // Right-aligned explicit Y-axis unit labels (e.g. 15 h, 10 h, 5 h or 60 m, 40 m, 20 m)
                Column(
                    modifier = Modifier
                        .height(chartHeight)
                        .width(42.dp),
                    verticalArrangement = Arrangement.SpaceBetween,
                    horizontalAlignment = Alignment.End,
                ) {
                    Text(
                        text = axisScale.upperLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = axisScale.midLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = axisScale.lowerLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Text(
                        text = "0",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.7f),
                    )
                }
            }

            // Optional tapped day readout or prior 3-week comparison footer
            val inspectedDay = selectedDayIdx?.let { week.dailyBuckets.getOrNull(it) }
            if (inspectedDay != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = WeeklyDayInspectionFormatter.format(inspectedDay.date),
                            style = MaterialTheme.typography.labelMedium,
                        )
                        Text(
                            text = "${DurationFormatter.formatSpacedHoursMinutes(inspectedDay.totalDurationSeconds)} • ${inspectedDay.callCount} calls",
                            style = MaterialTheme.typography.labelLarge,
                            color = primaryColor,
                        )
                    }
                }
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = if (week.previousWeeksAverageDurationSeconds > 0L) {
                            "${DurationFormatter.formatSpacedHoursMinutes(week.previousWeeksAverageDurationSeconds)} weekly avg in previous 3 weeks"
                        } else {
                            "Dashed line marks daily average • Tap M–S to inspect day"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }

        // Samsung Wellbeing-style Dual-Capsule Balance Card (Incoming vs Outgoing talk time)
        val totalTalk = (week.incomingDurationSeconds + week.outgoingDurationSeconds).coerceAtLeast(1L)
        val diff = week.outgoingDurationSeconds - week.incomingDurationSeconds
        val balanceNarrative = when {
            week.incomingDurationSeconds == 0L && week.outgoingDurationSeconds == 0L ->
                "No completed incoming or outgoing talk time recorded during ${week.weekPillLabel}."
            abs(diff) < 60L ->
                "Your incoming and outgoing talk time were nearly balanced during ${week.weekPillLabel}."
            diff > 0L ->
                "You spent ${DurationFormatter.formatSpacedHoursMinutes(diff)} more on outgoing calls than incoming calls."
            else ->
                "You spent ${DurationFormatter.formatSpacedHoursMinutes(abs(diff))} more on incoming calls than outgoing calls."
        }

        CallScopeCard {
            Text(
                text = balanceNarrative,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )

            // Dual rounded capsule bar (Samsung Screen-On / Screen-Off visual cue adapted to Incoming/Outgoing)
            val inFrac = (week.incomingDurationSeconds.toFloat() / totalTalk.toFloat()).coerceIn(0.08f, 0.92f)
            val hasBoth = week.incomingDurationSeconds > 0L && week.outgoingDurationSeconds > 0L

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(22.dp),
            ) {
                Canvas(modifier = Modifier.matchParentSize()) {
                    val corner = CornerRadius(size.height / 2f, size.height / 2f)
                    if (week.incomingDurationSeconds == 0L && week.outgoingDurationSeconds == 0L) {
                        drawRoundRect(
                            color = gridColor,
                            size = size,
                            cornerRadius = corner,
                        )
                    } else if (!hasBoth) {
                        val color = if (week.incomingDurationSeconds > 0L) semantic.incoming else semantic.outgoing
                        drawRoundRect(color = color, size = size, cornerRadius = corner)
                    } else {
                        val gap = 3.dp.toPx()
                        val leftW = ((size.width - gap) * inFrac).coerceAtLeast(size.height)
                        val rightW = (size.width - gap - leftW).coerceAtLeast(size.height)
                        drawRoundRect(
                            color = semantic.incoming,
                            topLeft = Offset.Zero,
                            size = Size(leftW, size.height),
                            cornerRadius = corner,
                        )
                        drawRoundRect(
                            color = semantic.outgoing,
                            topLeft = Offset(leftW + gap, 0f),
                            size = Size(rightW, size.height),
                            cornerRadius = corner,
                        )
                    }
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(
                        text = "Incoming (${week.incomingCount})",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.incoming,
                    )
                    Text(
                        text = DurationFormatter.formatSpacedHoursMinutes(week.incomingDurationSeconds),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
                Column(
                    horizontalAlignment = Alignment.End,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(
                        text = "Outgoing (${week.outgoingCount})",
                        style = MaterialTheme.typography.bodySmall,
                        color = semantic.outgoing,
                    )
                    Text(
                        text = DurationFormatter.formatSpacedHoursMinutes(week.outgoingDurationSeconds),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
