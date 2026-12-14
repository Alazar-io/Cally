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
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.domain.analytics.CallBreakdown
import com.callscope.app.domain.analytics.HourBucket
import com.callscope.app.domain.analytics.TrendBucket
import com.callscope.app.domain.analytics.WeekdayBucket
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import java.time.DayOfWeek
import java.util.Locale

@Composable
fun CallBreakdownBar(
    breakdown: CallBreakdown,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticCallColors.current
    val total = breakdown.totalCalls.coerceAtLeast(1)
    val segments = listOf(
        Triple("Incoming", breakdown.incomingTotalCount, semanticColors.incoming),
        Triple("Outgoing", breakdown.outgoingCompletedCount, semanticColors.outgoing),
        Triple("Unanswered Out", breakdown.outgoingAttemptedCount, semanticColors.outgoing.copy(alpha = 0.42f)),
        Triple("Missed", breakdown.missedCount, semanticColors.missed),
        Triple("Rejected/Blocked", breakdown.rejectedCount + breakdown.blockedCount, semanticColors.rejected),
    ).filter { it.second > 0 }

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

        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            segments.forEach { (label, count, color) ->
                val pct = ((count.toFloat() / total.toFloat()) * 100f).toInt()
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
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
}

@Composable
fun TrendBarChart(
    buckets: List<TrendBucket>,
    barColor: Color = MaterialTheme.colorScheme.primary,
    modifier: Modifier = Modifier,
) {
    if (buckets.isEmpty()) return
    val maxCount = buckets.maxOf { it.callCount }.coerceAtLeast(1)
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val trendSummary = buckets.joinToString(separator = ", ") { "${it.label}: ${it.callCount}" }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Call volume trend: $trendSummary"
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(116.dp),
        ) {
            val slotWidth = size.width / buckets.size.toFloat()
            val barWidth = (slotWidth * 0.50f).coerceAtLeast(6f)
            val radius = CornerRadius(8f, 8f)

            buckets.forEachIndexed { index, bucket ->
                val left = index * slotWidth + (slotWidth - barWidth) / 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = radius,
                )
                if (bucket.callCount > 0) {
                    val barHeight = (bucket.callCount.toFloat() / maxCount.toFloat()) * size.height
                    val highlightColor = if (index == buckets.lastIndex) {
                        barColor
                    } else {
                        barColor.copy(alpha = 0.72f)
                    }
                    drawRoundRect(
                        color = highlightColor,
                        topLeft = Offset(left, size.height - barHeight),
                        size = Size(barWidth, barHeight),
                        cornerRadius = radius,
                    )
                }
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            buckets.forEachIndexed { index, bucket ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = bucket.callCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = if (index == buckets.lastIndex) FontWeight.Bold else FontWeight.Medium,
                        color = if (index == buckets.lastIndex) barColor else MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                    )
                    Text(
                        text = bucket.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Clip,
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
    }
}

@Composable
fun WeekdayBarChart(
    weekdays: List<WeekdayBucket>,
    modifier: Modifier = Modifier,
) {
    if (weekdays.isEmpty()) return
    val maxCount = weekdays.maxOf { it.callCount }.coerceAtLeast(1)
    val barColor = MaterialTheme.colorScheme.secondary
    val weekdaySummary = weekdays.joinToString(separator = ", ") { "${it.shortLabel}: ${it.callCount}" }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Calls by weekday: $weekdaySummary"
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        weekdays.forEach { bucket ->
            val isPeak = bucket.callCount == maxCount && maxCount > 0
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    text = bucket.shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Medium,
                    color = if (isPeak) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(36.dp),
                )
                val fraction = (bucket.callCount.toFloat() / maxCount.toFloat()).coerceIn(0f, 1f)
                val trackColor = MaterialTheme.colorScheme.surfaceVariant
                Canvas(
                    modifier = Modifier
                        .weight(1f)
                        .height(10.dp)
                        .clip(RoundedCornerShape(5.dp)),
                ) {
                    drawRect(color = trackColor)
                    if (fraction > 0f) {
                        drawRoundRect(
                            color = if (isPeak) barColor else barColor.copy(alpha = 0.68f),
                            size = Size(size.width * fraction, size.height),
                            cornerRadius = CornerRadius(5.dp.toPx(), 5.dp.toPx()),
                        )
                    }
                }
                Text(
                    text = bucket.callCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = if (isPeak) FontWeight.Bold else FontWeight.Medium,
                    color = if (isPeak) barColor else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(38.dp),
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

@Composable
fun HourlyActivityChart(
    hours: List<HourBucket>,
    modifier: Modifier = Modifier,
) {
    if (hours.isEmpty()) return
    val maxCount = hours.maxOf { it.callCount }.coerceAtLeast(1)
    val barColor = MaterialTheme.colorScheme.primary
    val secondaryColor = MaterialTheme.colorScheme.secondary
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val peakHour = hours.maxByOrNull { it.callCount }
    val hourSummary = if (peakHour != null && peakHour.callCount > 0) {
        "24-hour call distribution, peak hour ${"%02d".format(peakHour.hour)}:00 with ${peakHour.callCount} calls"
    } else {
        "24-hour call distribution with no calls"
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics { contentDescription = hourSummary },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(92.dp),
        ) {
            val slotWidth = size.width / 24f
            val barWidth = (slotWidth * 0.64f).coerceAtLeast(3f)
            hours.forEach { bucket ->
                val left = bucket.hour * slotWidth + (slotWidth - barWidth) / 2f
                drawRoundRect(
                    color = trackColor,
                    topLeft = Offset(left, 0f),
                    size = Size(barWidth, size.height),
                    cornerRadius = CornerRadius(3f, 3f),
                )
                if (bucket.callCount > 0) {
                    val h = (bucket.callCount.toFloat() / maxCount.toFloat()) * size.height
                    val color = if (bucket.hour == peakHour?.hour) secondaryColor else barColor.copy(alpha = 0.85f)
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(left, size.height - h),
                        size = Size(barWidth, h),
                        cornerRadius = CornerRadius(3f, 3f),
                    )
                }
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("00h", "06h", "12h", "18h", "23h").forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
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
    modifier: Modifier = Modifier,
) {
    val activeColor = MaterialTheme.colorScheme.primary
    val peakColor = MaterialTheme.colorScheme.secondary
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f)
    val selectedOutline = MaterialTheme.colorScheme.onSurface
    val safeMax = maxCount.coerceAtLeast(1)
    val totalHeatmapCalls = heatmapCounts.values.sum()

    val peakSlot = remember(heatmapCounts) {
        heatmapCounts.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key
    }
    var selectedCell by remember(heatmapCounts) { mutableStateOf(peakSlot) }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Weekday by hour activity heatmap across $totalHeatmapCalls calls, busiest slot has $maxCount calls"
            },
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        // Restrained inspection tooltip strip for the tapped (or peak) weekday × hour cell
        val activeSelection = selectedCell
        if (activeSelection != null) {
            val (day, hour) = activeSelection
            val count = heatmapCounts[day to hour] ?: 0
            val dayName = day.name.lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
            val nextHour = (hour + 1) % 24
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
                        text = "$dayName • ${"%02d".format(hour)}:00–${"%02d".format(nextHour)}:00",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Text(
                        text = "$count ${if (count == 1) "call" else "calls"}",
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
                            val ratio = count.toFloat() / safeMax.toFloat()
                            val cellColor = when {
                                count == 0 -> emptyColor
                                ratio >= 0.78f -> peakColor
                                else -> {
                                    val intensity = (0.28f + 0.64f * ratio).coerceIn(0.28f, 0.92f)
                                    activeColor.copy(alpha = intensity)
                                }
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
            listOf("00", "06", "12", "18", "23").forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        // Intensity scale legend + quick jump back to peak slot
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
                    activeColor.copy(alpha = 0.34f),
                    activeColor.copy(alpha = 0.62f),
                    activeColor.copy(alpha = 0.88f),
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
