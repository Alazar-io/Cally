package com.callscope.app.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.ContributionHeatmapEngine
import com.callscope.app.domain.analytics.HeatmapIntensityMetric
import com.callscope.app.domain.analytics.HeatmapTypeFilter
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import java.time.ZoneId
import java.util.Locale

@Composable
fun ActivityHeatmapCard(
    records: List<ArchivedCallRecord>,
    selectedPeriod: AnalyticsPeriod = AnalyticsPeriod.ALL_TIME,
    modifier: Modifier = Modifier,
) {
    val zoneId = remember { ZoneId.systemDefault() }
    var selectedTypeFilter by rememberSaveable { mutableStateOf(HeatmapTypeFilter.ALL) }
    var selectedMetric by rememberSaveable { mutableStateOf(HeatmapIntensityMetric.CALLS) }
    var heatmapPeriod by rememberSaveable { mutableStateOf(AnalyticsPeriod.ALL_TIME) }

    val snapshot = remember(records, heatmapPeriod, selectedTypeFilter, selectedMetric) {
        ContributionHeatmapEngine.computeWeeklyHourMatrix(
            records = records,
            period = heatmapPeriod,
            typeFilter = selectedTypeFilter,
            intensityMetric = selectedMetric,
            zoneId = zoneId,
        )
    }

    val busiestSlotLabel = remember(snapshot) {
        val bestKey = if (snapshot.intensityMetric == HeatmapIntensityMetric.DURATION) {
            snapshot.durationsBySlot.maxByOrNull { it.value }?.takeIf { it.value > 0L }?.key
        } else {
            snapshot.countsBySlot.maxByOrNull { it.value }?.takeIf { it.value > 0 }?.key
        }
        bestKey?.let { (day, hour) ->
            val shortDay = day.name.take(3).lowercase(Locale.US).replaceFirstChar { it.titlecase(Locale.US) }
            "Peak: $shortDay ${DurationFormatter.formatHourAmPm(hour)}"
        } ?: "No matching activity"
    }

    val semantic = LocalSemanticCallColors.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val missedMode = selectedTypeFilter == HeatmapTypeFilter.MISSED

    CallScopeCard(modifier = modifier) {
        // 1. Summary + Calls / Talk Time metric switcher
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                val headline = if (missedMode) {
                    "${snapshot.totalCalls} missed ${if (snapshot.totalCalls == 1) "call" else "calls"}"
                } else {
                    "${snapshot.totalCalls} calls • ${DurationFormatter.formatSpacedHoursMinutes(snapshot.totalDurationSeconds)}"
                }
                Text(
                    text = headline,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = busiestSlotLabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Surface(
                shape = RoundedCornerShape(18.dp),
                color = semantic.heroContainer,
            ) {
                Row(modifier = Modifier.padding(3.dp)) {
                    HeatmapIntensityMetric.entries.forEach { metric ->
                        val enabled = !(missedMode && metric == HeatmapIntensityMetric.DURATION)
                        val isSelected = snapshot.intensityMetric == metric
                        Surface(
                            onClick = { if (enabled) selectedMetric = metric },
                            enabled = enabled,
                            shape = RoundedCornerShape(15.dp),
                            color = if (isSelected) semantic.accentLime else Color.Transparent,
                        ) {
                            Text(
                                text = metric.label,
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                                color = when {
                                    isSelected -> semantic.onAccentLime
                                    !enabled -> Color.White.copy(alpha = 0.36f)
                                    else -> Color.White.copy(alpha = 0.84f)
                                },
                                modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                            )
                        }
                    }
                }
            }
        }

        // 2. Clean 1-tap Call Direction Segmented Control (zero scrolling or hidden menus)
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(16.dp),
            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
            border = if (isLight) {
                BorderStroke(0.65.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.35f))
            } else {
                null
            },
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(3.dp),
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                HeatmapTypeFilter.entries.forEach { typeFilter ->
                    val isSelected = selectedTypeFilter == typeFilter
                    val pillBg = when {
                        isSelected && isLight -> semantic.heroContainer
                        isSelected -> semantic.accentLime
                        else -> Color.Transparent
                    }
                    val textColor = when {
                        isSelected && isLight -> Color.White
                        isSelected -> semantic.onAccentLime
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .clip(RoundedCornerShape(13.dp))
                            .background(pillBg)
                            .semantics { selected = isSelected }
                            .clickable(role = Role.Tab) { selectedTypeFilter = typeFilter }
                            .padding(vertical = 7.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = typeFilter.label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = textColor,
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 3. Balanced 4-pill Timeframe Bar (7D · 30D · 90D · Full)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.xs),
        ) {
            AnalyticsPeriod.entries.forEach { period ->
                val isSelected = heatmapPeriod == period
                val label = if (period == AnalyticsPeriod.ALL_TIME) "Full" else period.label
                Surface(
                    onClick = { heatmapPeriod = period },
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(12.dp),
                    color = if (isSelected) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        Color.Transparent
                    },
                    border = if (!isSelected) {
                        BorderStroke(
                            0.75.dp,
                            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isLight) 0.45f else 0.25f),
                        )
                    } else {
                        null
                    },
                ) {
                    Box(
                        modifier = Modifier.padding(vertical = 6.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.onPrimaryContainer
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
            }
        }

        // 4. Clean 7×24 AM/PM Heatmap Grid
        WeekdayHourHeatmap(
            heatmapCounts = snapshot.countsBySlot,
            maxCount = snapshot.countsBySlot.values.maxOrNull() ?: 0,
            durationsBySlot = snapshot.durationsBySlot,
            byDuration = snapshot.intensityMetric == HeatmapIntensityMetric.DURATION,
            maxDurationSeconds = snapshot.maxValue,
        )
    }
}
