package com.callscope.app.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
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
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.TopContactMetric
import com.callscope.app.domain.analytics.WeeklyDayBucket
import com.callscope.app.domain.analytics.WeeklyReportSnapshot
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val WeeklyDayInspectionFormatter = DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val WeeklyDayFullFormatter = DateTimeFormatter.ofPattern("EEEE, d MMM", Locale.US)

/**
 * Samsung Digital Wellbeing-inspired Weekly Report section featuring:
 * - Week switcher pills (e.g. W48..W51) & full date range label + Week Details launcher
 * - Daily average talk time headline + Bars/Line visualization toggle
 * - Explicit Y-axis unit scale (hours / minutes / seconds) + dashed daily average line
 * - Direct bar/column tap to inspect exact hours/min/sec & top person talked with that day
 * - Detailed Weekly & Daily Breakdown modal sheet (daily progress, top contacts, exact day call log)
 * - Incoming vs Outgoing dual-pill capsule comparison
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WeeklyWellbeingSection(
    reports: List<WeeklyReportSnapshot>,
    maskNumbers: Boolean = true,
    simLabelsByAccountId: Map<String, String> = emptyMap(),
    onOpenContact: ((String) -> Unit)? = null,
    initialSelectedDayIndex: Int? = null,
    initialShowDetailSheet: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (reports.isEmpty()) return

    var selectedWeekIndex by remember(reports.size) { mutableIntStateOf(reports.lastIndex) }
    val safeIndex = selectedWeekIndex.coerceIn(0, reports.lastIndex)
    val week = reports[safeIndex]

    var chartStyle by remember { mutableStateOf(ChartDisplayStyle.BARS) }
    var selectedDayIdx by remember(safeIndex, reports) {
        mutableStateOf(initialSelectedDayIndex?.coerceIn(0, 6))
    }
    var detailSheetOpen by remember { mutableStateOf(initialShowDetailSheet) }
    var sheetDayIdx by remember { mutableStateOf<Int?>(initialSelectedDayIndex?.coerceIn(0, 6)) }

    val openDetailFor = { dayIdx: Int? ->
        sheetDayIdx = dayIdx
        detailSheetOpen = true
    }

    val semantic = LocalSemanticCallColors.current
    val primaryColor = MaterialTheme.colorScheme.primary
    val gridColor = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)
    val avgLineColor = semantic.missed.copy(alpha = 0.72f)
    val selectedTrackColor = primaryColor.copy(alpha = 0.12f)

    val maxDayDuration = week.dailyBuckets.maxOfOrNull { it.totalDurationSeconds } ?: 0L
    val axisScale = remember(maxDayDuration, week.dailyAverageDurationSeconds) {
        val peak = maxOf(maxDayDuration, week.dailyAverageDurationSeconds)
        DurationFormatter.computeDurationAxisScale(peak)
    }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        // Week range header + Week Details CTA + W48..W51 pills
        Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = week.dateRangeLabel,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f),
                )
                Surface(
                    onClick = { openDetailFor(selectedDayIdx) },
                    shape = MaterialTheme.shapes.extraLarge,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f),
                ) {
                    Text(
                        text = "Details →",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    )
                }
            }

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
                        text = "Daily average • ${DurationFormatter.formatSeconds(week.totalDurationSeconds)} total (${week.totalCalls} calls)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }

                ChartStyleTogglePill(
                    style = chartStyle,
                    onSelectStyle = { chartStyle = it },
                )
            }

            // Crisp live callout pill above the chart when a day bar is tapped
            val inspectedDay = selectedDayIdx?.let { week.dailyBuckets.getOrNull(it) }
            if (inspectedDay != null) {
                Surface(
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.65f),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "${WeeklyDayInspectionFormatter.format(inspectedDay.date)} • ${DurationFormatter.formatSeconds(inspectedDay.totalDurationSeconds)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "${inspectedDay.callCount} calls",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.85f),
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(4.dp))
            }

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
                            .pointerInput(week.isoWeekNumber, selectedDayIdx) {
                                detectTapGestures { offset ->
                                    val slotWidth = size.width / 7f
                                    if (slotWidth > 0f) {
                                        val tappedIdx = (offset.x / slotWidth).toInt().coerceIn(0, 6)
                                        if (selectedDayIdx == tappedIdx) {
                                            // Second tap on active bar opens the detailed day & week view
                                            openDetailFor(tappedIdx)
                                        } else {
                                            selectedDayIdx = tappedIdx
                                        }
                                    }
                                }
                            }
                            .semantics {
                                contentDescription = "Interactive weekly talk time chart for ${week.weekPillLabel}. Tap any bar to inspect exact hours and open details."
                            },
                    ) {
                        val slotWidth = size.width / 7f

                        // Highlight selected day column track
                        selectedDayIdx?.let { activeIdx ->
                            val trackPad = slotWidth * 0.14f
                            drawRoundRect(
                                color = selectedTrackColor,
                                topLeft = Offset(activeIdx * slotWidth + trackPad, 0f),
                                size = Size((slotWidth - trackPad * 2f).coerceAtLeast(4f), size.height),
                                cornerRadius = CornerRadius(10.dp.toPx(), 10.dp.toPx()),
                            )
                        }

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

                        if (chartStyle == ChartDisplayStyle.BARS) {
                            val barWidth = (slotWidth * 0.44f).coerceIn(10.dp.toPx(), 24.dp.toPx())
                            week.dailyBuckets.forEachIndexed { idx, bucket ->
                                val valueFrac = (bucket.totalDurationSeconds.toFloat() / maxSec).coerceIn(0f, 1f)
                                if (valueFrac > 0f) {
                                    val barHeight = (valueFrac * size.height).coerceAtLeast(barWidth * 0.6f)
                                    val left = idx * slotWidth + (slotWidth - barWidth) / 2f
                                    val isSel = selectedDayIdx == idx
                                    val color = if (selectedDayIdx == null || isSel) {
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
                                    val isSel = selectedDayIdx == idx
                                    if (isSel) {
                                        drawCircle(
                                            color = primaryColor.copy(alpha = 0.25f),
                                            radius = 9.dp.toPx(),
                                            center = pt,
                                        )
                                    }
                                    drawCircle(
                                        color = primaryColor,
                                        radius = if (isSel) 5.5.dp.toPx() else 3.8.dp.toPx(),
                                        center = pt,
                                    )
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
                            Surface(
                                onClick = {
                                    selectedDayIdx = if (selectedDayIdx == idx) null else idx
                                },
                                shape = MaterialTheme.shapes.extraSmall,
                                color = if (isDaySelected) selectedTrackColor else Color.Transparent,
                                modifier = Modifier.weight(1f),
                            ) {
                                Text(
                                    text = bucket.letterLabel,
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isDaySelected) FontWeight.Bold else FontWeight.Medium,
                                    color = if (isDaySelected) primaryColor else MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(vertical = 4.dp),
                                )
                            }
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

            // Detailed selected-day panel OR weekly highlight + top person footer
            if (inspectedDay != null) {
                Surface(
                    shape = MaterialTheme.shapes.medium,
                    color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
                    border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(CallScopeSpacing.md),
                        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = WeeklyDayFullFormatter.format(inspectedDay.date),
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "Incoming ${DurationFormatter.formatSeconds(inspectedDay.incomingDurationSeconds)} (${inspectedDay.incomingCount}) • Outgoing ${DurationFormatter.formatSeconds(inspectedDay.outgoingDurationSeconds)} (${inspectedDay.outgoingCount}) • Missed ${inspectedDay.missedCount}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            TextButton(
                                onClick = { selectedDayIdx = null },
                                contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                            ) {
                                Text("Clear", style = MaterialTheme.typography.labelMedium)
                            }
                        }

                        val dayTop = inspectedDay.topContacts.firstOrNull()
                        if (dayTop != null) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                InitialsAvatar(
                                    displayName = dayTop.displayName,
                                    isResolvedContact = dayTop.hasContactName,
                                    size = 32.dp,
                                )
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = "Most talked on ${inspectedDay.shortDayName}: ${dayTop.displayName}",
                                        style = MaterialTheme.typography.bodySmall,
                                        fontWeight = FontWeight.Medium,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        text = "${DurationFormatter.formatSeconds(dayTop.totalDurationSeconds)} • ${dayTop.callCount} call(s)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = primaryColor,
                                    )
                                }
                            }
                        }

                        Surface(
                            onClick = { openDetailFor(selectedDayIdx) },
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.primary.copy(alpha = 0.14f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = "View All People & Calls for ${inspectedDay.shortDayName} / ${week.weekPillLabel} →",
                                style = MaterialTheme.typography.labelLarge,
                                color = primaryColor,
                                fontWeight = FontWeight.SemiBold,
                                textAlign = TextAlign.Center,
                                modifier = Modifier.padding(vertical = 8.dp),
                            )
                        }
                    }
                }
            } else {
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                val weekTop = week.topContacts.firstOrNull()
                if (weekTop != null) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.small)
                            .clickable { openDetailFor(null) }
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        InitialsAvatar(
                            displayName = weekTop.displayName,
                            isResolvedContact = weekTop.hasContactName,
                            size = 30.dp,
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Top in ${week.weekPillLabel}: ${weekTop.displayName}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "${DurationFormatter.formatSeconds(weekTop.totalDurationSeconds)} • ${weekTop.callCount} call(s)",
                                style = MaterialTheme.typography.labelSmall,
                                color = primaryColor,
                            )
                        }
                        Text(
                            text = "Details →",
                            style = MaterialTheme.typography.labelMedium,
                            color = primaryColor,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }

                Text(
                    text = if (week.previousWeeksAverageDurationSeconds > 0L) {
                        "${DurationFormatter.formatSpacedHoursMinutes(week.previousWeeksAverageDurationSeconds)} weekly avg in previous 3 weeks • Tap any bar for exact hours"
                    } else {
                        "Dashed line marks daily average • Tap any bar for exact hours & details"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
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

            // Dual rounded capsule bar (Incoming / Outgoing proportion)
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
                        text = DurationFormatter.formatSeconds(week.incomingDurationSeconds),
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
                        text = DurationFormatter.formatSeconds(week.outgoingDurationSeconds),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }

    if (detailSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { detailSheetOpen = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            WeeklyDetailSheetContent(
                reports = reports,
                selectedWeekIndex = safeIndex,
                selectedDayIndex = sheetDayIdx,
                maskNumbers = maskNumbers,
                simLabelsByAccountId = simLabelsByAccountId,
                onSelectWeek = { idx ->
                    selectedWeekIndex = idx
                    sheetDayIdx = null
                },
                onSelectDay = { dayIdx -> sheetDayIdx = dayIdx },
                onOpenContact = { key ->
                    detailSheetOpen = false
                    onOpenContact?.invoke(key)
                },
                onClose = { detailSheetOpen = false },
            )
        }
    }
}

/**
 * Full interactive Weekly & Daily Breakdown view:
 * - Switch between W48..W51 and between "All Week" vs any day (Mon..Sun)
 * - Exact total talk time, incoming/outgoing exact durations, missed calls
 * - Daily breakdown bars (tap any day to inspect)
 * - Ranked "Most Talked With" people for that week or selected day with exact talk hours
 * - Chronological calls for a selected day
 */
@Composable
fun WeeklyDetailSheetContent(
    reports: List<WeeklyReportSnapshot>,
    selectedWeekIndex: Int,
    selectedDayIndex: Int?,
    maskNumbers: Boolean,
    simLabelsByAccountId: Map<String, String>,
    onSelectWeek: (Int) -> Unit,
    onSelectDay: (Int?) -> Unit,
    onOpenContact: ((String) -> Unit)?,
    onClose: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val safeWeekIdx = selectedWeekIndex.coerceIn(0, reports.lastIndex)
    val week = reports[safeWeekIdx]
    val activeDay: WeeklyDayBucket? = selectedDayIndex?.let { week.dailyBuckets.getOrNull(it) }
    val semantic = LocalSemanticCallColors.current

    val activeContacts = activeDay?.topContacts ?: week.topContacts
    val topDurationAnchor = activeContacts.maxOfOrNull { it.totalDurationSeconds }?.coerceAtLeast(1L) ?: 1L
    val maxDaySec = week.dailyBuckets.maxOfOrNull { it.totalDurationSeconds }?.coerceAtLeast(1L) ?: 1L

    LazyColumn(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(max = 680.dp),
        contentPadding = PaddingValues(
            start = CallScopeSpacing.lg,
            end = CallScopeSpacing.lg,
            top = CallScopeSpacing.xs,
            bottom = CallScopeSpacing.xl,
        ),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        item(key = "sheet_header") {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Week ${week.isoWeekNumber} Breakdown",
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.Bold,
                    )
                    Text(
                        text = week.dateRangeLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                TextButton(onClick = onClose) {
                    Text("Done")
                }
            }
        }

        // Week switcher row (W48..W51)
        item(key = "sheet_week_tabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
            ) {
                reports.forEachIndexed { idx, item ->
                    val isSel = idx == safeWeekIdx
                    Surface(
                        onClick = { onSelectWeek(idx) },
                        shape = MaterialTheme.shapes.extraLarge,
                        color = if (isSel) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)
                        },
                    ) {
                        Text(
                            text = item.weekPillLabel,
                            style = MaterialTheme.typography.labelLarge,
                            color = if (isSel) {
                                MaterialTheme.colorScheme.onPrimary
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        )
                    }
                }
            }
        }

        // Scope filter row: All Week + Mon..Sun
        item(key = "sheet_day_tabs") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.xs),
            ) {
                Surface(
                    onClick = { onSelectDay(null) },
                    shape = MaterialTheme.shapes.small,
                    color = if (activeDay == null) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surface
                    },
                    border = BorderStroke(
                        1.dp,
                        if (activeDay == null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                    ),
                ) {
                    Text(
                        text = "All Week",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (activeDay == null) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        },
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                    )
                }

                week.dailyBuckets.forEachIndexed { idx, bucket ->
                    val isSel = selectedDayIndex == idx
                    Surface(
                        onClick = { onSelectDay(idx) },
                        shape = MaterialTheme.shapes.small,
                        color = if (isSel) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surface
                        },
                        border = BorderStroke(
                            1.dp,
                            if (isSel) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                        ),
                    ) {
                        val badgeSuffix = if (bucket.callCount > 0) " (${bucket.callCount})" else ""
                        Text(
                            text = "${bucket.shortDayName}$badgeSuffix",
                            style = MaterialTheme.typography.labelMedium,
                            color = when {
                                isSel -> MaterialTheme.colorScheme.onPrimaryContainer
                                bucket.callCount > 0 -> MaterialTheme.colorScheme.onSurface
                                else -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.6f)
                            },
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                        )
                    }
                }
            }
        }

        // Exact Summary Card for Whole Week or Selected Day
        item(key = "sheet_summary_hero") {
            val totalDuration = activeDay?.totalDurationSeconds ?: week.totalDurationSeconds
            val totalCalls = activeDay?.callCount ?: week.totalCalls
            val inDur = activeDay?.incomingDurationSeconds ?: week.incomingDurationSeconds
            val outDur = activeDay?.outgoingDurationSeconds ?: week.outgoingDurationSeconds
            val inCnt = activeDay?.incomingCount ?: week.incomingCount
            val outCnt = activeDay?.outgoingCount ?: week.outgoingCount
            val missedCnt = activeDay?.missedCount ?: week.missedCount
            val scopeTitle = if (activeDay != null) {
                WeeklyDayFullFormatter.format(activeDay.date).uppercase(Locale.US)
            } else {
                "WEEK ${week.isoWeekNumber} EXACT SUMMARY"
            }

            Surface(
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.large,
                color = semantic.heroContainer,
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(CallScopeSpacing.lg),
                    verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = scopeTitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.heroOnContainer.copy(alpha = 0.78f),
                        )
                        Text(
                            text = "$totalCalls call(s)",
                            style = MaterialTheme.typography.labelMedium,
                            color = semantic.heroOnContainer,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    Text(
                        text = DurationFormatter.formatSeconds(totalDuration),
                        style = MaterialTheme.typography.displaySmall,
                        color = semantic.heroOnContainer,
                    )
                    HorizontalDivider(color = semantic.heroOnContainer.copy(alpha = 0.16f))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Incoming ($inCnt)",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.heroOnContainer.copy(alpha = 0.74f),
                            )
                            Text(
                                text = DurationFormatter.formatSeconds(inDur),
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.heroOnContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Outgoing ($outCnt)",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.heroOnContainer.copy(alpha = 0.74f),
                            )
                            Text(
                                text = DurationFormatter.formatSeconds(outDur),
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.heroOnContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Missed",
                                style = MaterialTheme.typography.labelSmall,
                                color = semantic.heroOnContainer.copy(alpha = 0.74f),
                            )
                            Text(
                                text = missedCnt.toString(),
                                style = MaterialTheme.typography.titleSmall,
                                color = semantic.heroOnContainer,
                                fontWeight = FontWeight.SemiBold,
                            )
                        }
                    }
                }
            }
        }

        // If "All Week" is selected, show the 7-day breakdown rows (tap any day to inspect!)
        if (activeDay == null) {
            item(key = "sheet_daily_breakdown") {
                CallScopeCard {
                    Text(
                        text = "Daily Breakdown (${week.weekPillLabel})",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    week.dailyBuckets.forEachIndexed { idx, bucket ->
                        if (idx > 0) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.4f))
                        }
                        val topPerson = bucket.topContacts.firstOrNull()
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.small)
                                .clickable { onSelectDay(idx) }
                                .padding(vertical = 6.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = WeeklyDayInspectionFormatter.format(bucket.date),
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                                Text(
                                    text = "${DurationFormatter.formatSeconds(bucket.totalDurationSeconds)} • ${bucket.callCount} calls",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (bucket.totalDurationSeconds > 0L) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                            }
                            CleanProportionBar(
                                fraction = bucket.totalDurationSeconds.toFloat() / maxDaySec.toFloat(),
                                modifier = Modifier.fillMaxWidth(),
                            )
                            if (topPerson != null) {
                                Text(
                                    text = "Most talked: ${topPerson.displayName} (${DurationFormatter.formatSeconds(topPerson.totalDurationSeconds)})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                    }
                }
            }
        }

        // Top contacts talked with (in this Week or on this Day)
        item(key = "sheet_top_contacts_header") {
            val sectionLabel = if (activeDay != null) {
                "Most Talked With • ${activeDay.shortDayName}"
            } else {
                "Most Talked With • ${week.weekPillLabel}"
            }
            Text(
                text = sectionLabel,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
        }

        if (activeContacts.isEmpty()) {
            item(key = "sheet_empty_contacts") {
                EmptyStateCard(
                    title = "No activity recorded",
                    message = "No calls were recorded during this period.",
                )
            }
        } else {
            itemsIndexed(
                items = activeContacts,
                key = { _, item -> "contact_${item.key}" },
            ) { index, contact ->
                WeeklyContactBreakdownRow(
                    rank = index + 1,
                    contact = contact,
                    maxDurationSeconds = topDurationAnchor,
                    onClick = onOpenContact?.let { open -> { open(contact.key) } },
                )
            }
        }

        // If viewing a specific day, also show exact calls on that day
        if (activeDay != null && activeDay.records.isNotEmpty()) {
            item(key = "sheet_day_calls_header") {
                Text(
                    text = "Calls on ${WeeklyDayInspectionFormatter.format(activeDay.date)} (${activeDay.records.size})",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            items(
                items = activeDay.records,
                key = { rec -> "day_rec_${rec.id}" },
            ) { record ->
                CallRecordRowCard(
                    record = record,
                    maskNumbers = maskNumbers,
                    simLabel = record.phoneAccountId?.let { simLabelsByAccountId[it] },
                )
            }
        }
    }
}

@Composable
private fun WeeklyContactBreakdownRow(
    rank: Int,
    contact: TopContactMetric,
    maxDurationSeconds: Long,
    onClick: (() -> Unit)?,
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(0.6.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.25f)),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CallScopeSpacing.md, vertical = CallScopeSpacing.sm),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "#$rank",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.width(24.dp),
                )
                InitialsAvatar(
                    displayName = contact.displayName,
                    isResolvedContact = contact.hasContactName,
                    size = 34.dp,
                )
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = contact.displayName,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = "${contact.callCount} call(s) • ${contact.completedCount} answered/talked",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = DurationFormatter.formatSeconds(contact.totalDurationSeconds),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold,
                )
            }
            if (contact.totalDurationSeconds > 0L) {
                CleanProportionBar(
                    fraction = contact.totalDurationSeconds.toFloat() / maxDurationSeconds.toFloat(),
                    height = 4.dp,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun CleanProportionBar(
    fraction: Float,
    modifier: Modifier = Modifier,
    height: androidx.compose.ui.unit.Dp = 6.dp,
) {
    val clamped = fraction.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .height(height)
            .clip(RoundedCornerShape(height / 2f))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)),
    ) {
        if (clamped > 0f) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(clamped.coerceAtLeast(0.03f))
                    .height(height)
                    .clip(RoundedCornerShape(height / 2f))
                    .background(MaterialTheme.colorScheme.primary),
            )
        }
    }
}
