package com.callscope.app.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.CallBreakdown
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import java.time.DayOfWeek
import java.util.Locale
import kotlin.math.ceil

enum class ChartDisplayStyle(val label: String) {
    BARS("Bars"),
    LINE("Line"),
}

enum class OutcomeChartStyle(val label: String) {
    BAR("Stacked"),
    DONUT("Donut"),
}

@Composable
fun ChartStyleTogglePill(
    style: ChartDisplayStyle,
    onSelectStyle: (ChartDisplayStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedOptionPill(
        options = ChartDisplayStyle.entries,
        selected = style,
        labelSelector = { it.label },
        onSelect = onSelectStyle,
        modifier = modifier,
    )
}

@Composable
fun OutcomeStyleTogglePill(
    style: OutcomeChartStyle,
    onSelectStyle: (OutcomeChartStyle) -> Unit,
    modifier: Modifier = Modifier,
) {
    SegmentedOptionPill(
        options = OutcomeChartStyle.entries,
        selected = style,
        labelSelector = { it.label },
        onSelect = onSelectStyle,
        modifier = modifier,
    )
}

@Composable
private fun <T> SegmentedOptionPill(
    options: List<T>,
    selected: T,
    labelSelector: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalSemanticCallColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(18.dp),
        color = semantic.heroContainer,
    ) {
        Row(modifier = Modifier.padding(3.dp)) {
            options.forEach { entry ->
                val isSelected = entry == selected
                Surface(
                    onClick = { onSelect(entry) },
                    shape = RoundedCornerShape(15.dp),
                    color = if (isSelected) semantic.accentLime else Color.Transparent,
                ) {
                    Text(
                        text = labelSelector(entry),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = if (isSelected) semantic.onAccentLime else Color.White.copy(alpha = 0.84f),
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    )
                }
            }
        }
    }
}

/**
 * Flexible single-series chart supporting both pill-shaped vertical Bars and smooth Line/Area
 * visualizations, with unambiguous right-aligned Y-axis labels (duration units or call counts)
 * and a dashed average line.
 */
@Composable
fun PatternTrendChart(
    xLabels: List<String>,
    values: List<Long>,
    isDurationSeconds: Boolean,
    style: ChartDisplayStyle,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    showSparseXAxisLabels: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (values.isEmpty()) return

    val semantic = LocalSemanticCallColors.current
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.50f)
    val avgLineColor = semantic.missed.copy(alpha = 0.68f)

    val rawMax = values.maxOrNull() ?: 0L
    val averageVal = if (values.isNotEmpty()) values.average().toLong() else 0L

    val axisLabels = remember(rawMax, isDurationSeconds) {
        if (isDurationSeconds) {
            val scale = DurationFormatter.computeDurationAxisScale(rawMax)
            Triple(scale.maxValueSeconds.coerceAtLeast(1L), listOf(scale.upperLabel, scale.midLabel, scale.lowerLabel, "0"), true)
        } else {
            val step = ceil(rawMax.coerceAtLeast(3L) / 3.0).toLong().coerceAtLeast(1L)
            val top = step * 3L
            Triple(top, listOf("$top calls", "${step * 2}", "$step", "0"), false)
        }
    }

    val axisMax = axisLabels.first.toFloat()
    val yTicks = axisLabels.second
    val chartHeight = 136.dp
    val avgFrac = (averageVal.toFloat() / axisMax).coerceIn(0f, 1f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                val unitLabel = if (isDurationSeconds) "talk time" else "call count"
                contentDescription = "Pattern chart ($unitLabel, ${style.label} style) with ${values.size} intervals"
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(chartHeight),
                ) {
                    listOf(0f, 0.333f, 0.666f, 1f).forEach { frac ->
                        val y = size.height * frac
                        drawLine(
                            color = gridColor,
                            start = Offset(0f, y),
                            end = Offset(size.width, y),
                            strokeWidth = 1.dp.toPx(),
                        )
                    }

                    val slotWidth = size.width / values.size.toFloat()

                    if (style == ChartDisplayStyle.BARS) {
                        val barWidth = (slotWidth * 0.54f).coerceIn(3.dp.toPx(), 20.dp.toPx())
                        val peakVal = rawMax
                        values.forEachIndexed { idx, value ->
                            val frac = (value.toFloat() / axisMax).coerceIn(0f, 1f)
                            if (frac > 0f) {
                                val barHeight = (frac * size.height).coerceAtLeast(barWidth * 0.55f)
                                val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                                val color = if (value == peakVal && peakVal > 0L) {
                                    accentColor
                                } else {
                                    accentColor.copy(alpha = 0.72f)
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
                        val pts = values.mapIndexed { idx, value ->
                            val x = idx * slotWidth + slotWidth / 2f
                            val frac = (value.toFloat() / axisMax).coerceIn(0f, 1f)
                            Offset(x, size.height - frac * size.height)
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
                            drawPath(path = fillPath, color = accentColor.copy(alpha = 0.14f))
                            drawPath(
                                path = linePath,
                                color = accentColor,
                                style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round),
                            )
                            val dotRadius = if (values.size > 12) 2.6.dp.toPx() else 3.8.dp.toPx()
                            pts.forEach { pt ->
                                drawCircle(color = accentColor, radius = dotRadius, center = pt)
                            }
                        }
                    }

                    if (averageVal > 0L) {
                        val avgY = size.height * (1f - avgFrac)
                        drawLine(
                            color = avgLineColor,
                            start = Offset(0f, avgY),
                            end = Offset(size.width, avgY),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)),
                        )
                    }
                }

                Spacer(modifier = Modifier.height(6.dp))

                if (showSparseXAxisLabels) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        listOf("12 AM", "6 AM", "12 PM", "6 PM", "11 PM").forEach { lbl ->
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                } else {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        xLabels.forEach { lbl ->
                            Text(
                                text = lbl,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                textAlign = TextAlign.Center,
                                maxLines = 1,
                                overflow = TextOverflow.Clip,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.width(8.dp))

            Column(
                modifier = Modifier
                    .height(chartHeight)
                    .width(50.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End,
            ) {
                yTicks.forEach { tick ->
                    Text(
                        text = tick,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
            }
        }

        if (averageVal > 0L) {
            val avgText = if (isDurationSeconds) {
                DurationFormatter.formatSpacedHoursMinutes(averageVal)
            } else {
                "$averageVal calls"
            }
            Text(
                text = "Dashed line marks period average ($avgText)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun CallBreakdownBar(
    breakdown: CallBreakdown,
    modifier: Modifier = Modifier,
) {
    val segments = buildBreakdownSegments(breakdown)
    val total = breakdown.totalCalls.coerceAtLeast(1)

    val summaryDescription = if (segments.isEmpty()) {
        "No calls recorded for breakdown."
    } else {
        segments.joinToString(separator = ", ") { (label, count, _) -> "$label: $count" }
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Call type breakdown: $summaryDescription"
            },
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(14.dp)
                .clip(RoundedCornerShape(7.dp)),
        ) {
            if (segments.isEmpty()) {
                drawRect(color = trackColor)
                return@Canvas
            }
            var x = 0f
            val gapPx = if (segments.size > 1) 2.dp.toPx() else 0f
            val usableWidth = (size.width - gapPx * (segments.size - 1)).coerceAtLeast(1f)
            segments.forEachIndexed { index, (_, count, color) ->
                val width = if (index == segments.lastIndex) {
                    (size.width - x).coerceAtLeast(0f)
                } else {
                    (count.toFloat() / total.toFloat()) * usableWidth
                }
                if (width > 0f) {
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(x, 0f),
                        size = Size(width, size.height),
                        cornerRadius = CornerRadius(4f, 4f),
                    )
                    x += width + gapPx
                }
            }
        }

        BreakdownLegend(segments = segments, total = total)
    }
}

@Composable
fun CallOutcomeDonutChart(
    breakdown: CallBreakdown,
    modifier: Modifier = Modifier,
) {
    val segments = buildBreakdownSegments(breakdown)
    val total = breakdown.totalCalls.coerceAtLeast(1)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant

    Row(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Call outcomes ring chart for ${breakdown.totalCalls} calls"
            },
        horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.lg),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier.size(124.dp),
            contentAlignment = Alignment.Center,
        ) {
            Canvas(modifier = Modifier.size(116.dp)) {
                val strokeWidth = 18.dp.toPx()
                val arcSize = Size(size.width - strokeWidth, size.height - strokeWidth)
                val topLeft = Offset(strokeWidth / 2f, strokeWidth / 2f)
                if (segments.isEmpty()) {
                    drawArc(
                        color = trackColor,
                        startAngle = 0f,
                        sweepAngle = 360f,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokeWidth),
                    )
                } else {
                    var startAngle = -90f
                    val gapDegrees = if (segments.size > 1) 3.5f else 0f
                    val availableDegrees = 360f - gapDegrees * segments.size
                    segments.forEach { (_, count, color) ->
                        val sweep = ((count.toFloat() / total.toFloat()) * availableDegrees).coerceAtLeast(2f)
                        drawArc(
                            color = color,
                            startAngle = startAngle,
                            sweepAngle = sweep,
                            useCenter = false,
                            topLeft = topLeft,
                            size = arcSize,
                            style = Stroke(width = strokeWidth, cap = StrokeCap.Round),
                        )
                        startAngle += sweep + gapDegrees
                    }
                }
            }

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = breakdown.totalCalls.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = "calls",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        BreakdownLegend(
            segments = segments,
            total = total,
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun buildBreakdownSegments(breakdown: CallBreakdown): List<Triple<String, Int, Color>> {
    val semanticColors = LocalSemanticCallColors.current
    return listOf(
        Triple("Incoming", breakdown.incomingTotalCount, semanticColors.incoming),
        Triple("Outgoing", breakdown.outgoingCompletedCount, semanticColors.outgoing),
        Triple("Unanswered", breakdown.outgoingAttemptedCount, semanticColors.outgoing.copy(alpha = 0.42f)),
        Triple("Missed", breakdown.missedCount, semanticColors.missed),
        Triple("Rejected/Blk", breakdown.rejectedCount + breakdown.blockedCount, semanticColors.rejected),
    ).filter { it.second > 0 }
}

@Composable
private fun BreakdownLegend(
    segments: List<Triple<String, Int, Color>>,
    total: Int,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier,
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        segments.forEach { (label, count, color) ->
            val pct = ((count.toFloat() / total.toFloat()) * 100f).toInt()
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f),
                ) {
                    Box(
                        modifier = Modifier
                            .size(9.dp)
                            .clip(CircleShape)
                            .background(color),
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    text = "$count ($pct%)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
fun WeekdayHourHeatmap(
    heatmapCounts: Map<Pair<DayOfWeek, Int>, Int>,
    maxCount: Int,
    durationsBySlot: Map<Pair<DayOfWeek, Int>, Long> = emptyMap(),
    byDuration: Boolean = false,
    maxDurationSeconds: Long = 0L,
    modifier: Modifier = Modifier,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val semantic = LocalSemanticCallColors.current
    val emptyColor = if (isLight) Color(0xFFEAEFED) else Color(0xFF15241E)
    val level1 = if (isLight) Color(0xFFCDE1D8) else Color(0xFF1A3A2C)
    val level2 = if (isLight) Color(0xFF8DBEAA) else Color(0xFF255B44)
    val level3 = if (isLight) Color(0xFF2E7C5E) else Color(0xFF358663)
    val peakColor = if (isLight) Color(0xFF0B3B2B) else semantic.accentLime
    val selectedOutline = MaterialTheme.colorScheme.onSurface
    val safeMax = if (byDuration) maxDurationSeconds.coerceAtLeast(1L) else maxCount.coerceAtLeast(1).toLong()
    val totalHeatmapCalls = heatmapCounts.values.sum()

    val peakSlot = remember(heatmapCounts, durationsBySlot, byDuration) {
        if (byDuration && durationsBySlot.isNotEmpty()) {
            durationsBySlot.maxByOrNull { it.value }?.takeIf { it.value > 0L }?.key
        } else {
            heatmapCounts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key
        }
    }
    var selectedCell by remember(heatmapCounts, byDuration) { mutableStateOf(peakSlot) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Weekday by hour activity heatmap across $totalHeatmapCalls calls, busiest slot has $maxCount calls"
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val activeSelection = selectedCell
        if (activeSelection != null) {
            val (day, hour) = activeSelection
            val count = heatmapCounts[day to hour] ?: 0
            val dur = durationsBySlot[day to hour] ?: 0L
            val dayName = day.name.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
            val windowLabel = DurationFormatter.formatHourWindowAmPm(hour)
            val rightText = if (dur > 0L) {
                "$count ${if (count == 1) "call" else "calls"} • ${DurationFormatter.formatSpacedHoursMinutes(dur)}"
            } else {
                "$count ${if (count == 1) "call" else "calls"}"
            }
            Surface(
                shape = MaterialTheme.shapes.small,
                color = MaterialTheme.colorScheme.surfaceVariant,
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "$dayName • $windowLabel",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = rightText,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            DayOfWeek.entries.forEach { day ->
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = day.name.take(3).lowercase(Locale.US)
                            .replaceFirstChar { it.titlecase(Locale.US) },
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selectedCell?.first == day) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        fontWeight = if (selectedCell?.first == day) FontWeight.Bold else FontWeight.Medium,
                        modifier = Modifier.width(30.dp),
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        for (hour in 0..23) {
                            val cellKey = day to hour
                            val count = heatmapCounts[cellKey] ?: 0
                            val metricValue = if (byDuration) (durationsBySlot[cellKey] ?: 0L) else count.toLong()
                            val ratio = metricValue.toFloat() / safeMax.toFloat()
                            val cellColor = when {
                                metricValue <= 0L -> emptyColor
                                ratio >= 0.78f -> peakColor
                                ratio >= 0.52f -> level3
                                ratio >= 0.25f -> level2
                                else -> level1
                            }
                            val isSelected = selectedCell == cellKey
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .height(16.dp)
                                    .clip(RoundedCornerShape(3.dp))
                                    .background(cellColor)
                                    .then(
                                        if (isSelected) {
                                            Modifier.border(1.5.dp, selectedOutline, RoundedCornerShape(3.dp))
                                        } else {
                                            Modifier
                                        }
                                    )
                                    .clickable { selectedCell = cellKey },
                            )
                        }
                    }
                }
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 36.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            listOf("12 AM", "6 AM", "12 PM", "6 PM", "11 PM").forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = "Less",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                listOf(
                    emptyColor,
                    level1,
                    level2,
                    level3,
                    peakColor,
                ).forEach { swatch ->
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
            if (peakSlot != null && selectedCell != peakSlot) {
                TextButton(onClick = { selectedCell = peakSlot }) {
                    Text("Jump to Peak")
                }
            }
        }
    }
}
