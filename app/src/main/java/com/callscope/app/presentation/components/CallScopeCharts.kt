package com.callscope.app.presentation.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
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
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
    ) {
        val trackColor = MaterialTheme.colorScheme.surfaceVariant
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(12.dp)
                .clip(RoundedCornerShape(6.dp)),
        ) {
            if (segments.isEmpty()) {
                drawRect(color = trackColor)
                return@Canvas
            }
            var x = 0f
            segments.forEachIndexed { index, (_, count, color) ->
                val width = if (index == segments.lastIndex) {
                    (size.width - x).coerceAtLeast(0f)
                } else {
                    (count.toFloat() / total.toFloat()) * size.width
                }
                if (width > 0f) {
                    drawRect(
                        color = color,
                        topLeft = Offset(x, 0f),
                        size = Size(width, size.height),
                    )
                    x += width
                }
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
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
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f)
    val trendSummary = buckets.joinToString(separator = ", ") { "${it.label}: ${it.callCount}" }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Call volume trend: $trendSummary"
            },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(110.dp),
        ) {
            val slotWidth = size.width / buckets.size.toFloat()
            val barWidth = (slotWidth * 0.56f).coerceAtLeast(6f)
            val radius = CornerRadius(6f, 6f)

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
                    drawRoundRect(
                        color = barColor,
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
            buckets.forEach { bucket ->
                Column(
                    modifier = Modifier.weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = bucket.callCount.toString(),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurface,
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
    val barColor = MaterialTheme.colorScheme.tertiary
    val weekdaySummary = weekdays.joinToString(separator = ", ") { "${it.shortLabel}: ${it.callCount}" }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics(mergeDescendants = true) {
                contentDescription = "Calls by weekday: $weekdaySummary"
            },
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        weekdays.forEach { bucket ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = bucket.shortLabel,
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.width(34.dp),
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
                        drawRect(
                            color = barColor,
                            size = Size(size.width * fraction, size.height),
                        )
                    }
                }
                Text(
                    text = bucket.callCount.toString(),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(36.dp),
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
    val trackColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f)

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
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(84.dp),
        ) {
            val slotWidth = size.width / 24f
            val barWidth = (slotWidth * 0.65f).coerceAtLeast(3f)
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
                    drawRoundRect(
                        color = barColor,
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
    val emptyColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
    val safeMax = maxCount.coerceAtLeast(1)

    val totalHeatmapCalls = heatmapCounts.values.sum()

    Column(
        modifier = modifier
            .fillMaxWidth()
            .semantics {
                contentDescription = "Weekday by hour activity heatmap across $totalHeatmapCalls calls, busiest slot has $maxCount calls"
            },
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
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
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(30.dp),
                )
                Row(
                    modifier = Modifier.weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    for (hour in 0..23) {
                        val count = heatmapCounts[day to hour] ?: 0
                        val cellColor = if (count == 0) {
                            emptyColor
                        } else {
                            val intensity = (0.22f + 0.78f * (count.toFloat() / safeMax.toFloat())).coerceIn(0.22f, 1f)
                            activeColor.copy(alpha = intensity)
                        }
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .height(13.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(cellColor),
                        )
                    }
                }
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 36.dp, top = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            listOf("00", "06", "12", "18", "23").forEach { label ->
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
