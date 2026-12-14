package com.callscope.app.presentation.overview

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.presentation.components.CallBreakdownBar
import com.callscope.app.presentation.components.CallRecordRowCard
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.EmptyStateCard
import com.callscope.app.presentation.components.ErrorStateCard
import com.callscope.app.presentation.components.LoadingStateCard
import com.callscope.app.presentation.components.PermissionBannerCard
import com.callscope.app.presentation.components.StatMetricTile
import com.callscope.app.presentation.components.TrendBarChart
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors

@Composable
fun OverviewScreen(
    uiState: CallArchiveUiState,
    onSelectPeriod: (AnalyticsPeriod) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticCallColors.current
    val analytics = uiState.analytics
    val recentPreview = uiState.archivedRecords.take(5)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(CallScopeSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        if (uiState.permissionState != CallLogPermissionState.GRANTED) {
            item(key = "permission_banner") {
                PermissionBannerCard(
                    permissionState = uiState.permissionState,
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                )
            }
        }

        if (uiState.isSyncing) {
            item(key = "sync_progress") {
                CallScopeCard {
                    Text(
                        text = "Synchronizing (${uiState.activeTrigger?.label ?: "Active"})…",
                        style = MaterialTheme.typography.titleSmall,
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        uiState.errorMessage?.let { message ->
            item(key = "error_banner") {
                ErrorStateCard(
                    title = "Synchronization issue",
                    message = message,
                    onRetry = onSyncNow,
                )
            }
        }

        item(key = "period_selector") {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
            ) {
                AnalyticsPeriod.entries.forEach { period ->
                    FilterChip(
                        selected = uiState.selectedPeriod == period,
                        onClick = { onSelectPeriod(period) },
                        label = { Text(period.label) },
                    )
                }
            }
        }

        when {
            uiState.isSyncing && uiState.archivedRecords.isEmpty() -> {
                item(key = "loading_initial") {
                    LoadingStateCard(message = "Importing call history into local archive…")
                }
            }

            analytics == null || uiState.archivedRecords.isEmpty() -> {
                item(key = "empty_overview") {
                    EmptyStateCard(
                        title = "No archived calls yet",
                        message = if (uiState.permissionState == CallLogPermissionState.GRANTED) {
                            "Run a sync to copy your device call history into CallScope's local archive."
                        } else {
                            "Grant READ_CALL_LOG access above to begin archiving cellular call history."
                        },
                        actionLabel = if (uiState.permissionState == CallLogPermissionState.GRANTED) "Sync Now" else null,
                        onAction = if (uiState.permissionState == CallLogPermissionState.GRANTED) onSyncNow else null,
                    )
                }
            }

            else -> {
                val breakdown = analytics.breakdown
                val comparison = analytics.comparison

                item(key = "overview_kpis") {
                    CallScopeCard {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = "Period Summary (${analytics.period.label})",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            Text(
                                text = "${uiState.totalArchivedCount} archived",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                        ) {
                            val callsDelta = comparison?.callCountDeltaPercent?.let { delta ->
                                val sign = if (delta >= 0) "+" else ""
                                "$sign$delta% vs prev"
                            } ?: "${breakdown.completedCalls} completed"
                            StatMetricTile(
                                label = "Total Calls",
                                value = breakdown.totalCalls.toString(),
                                supportingText = callsDelta,
                                modifier = Modifier.weight(1f),
                            )

                            val durationDelta = comparison?.durationDeltaPercent?.let { delta ->
                                val sign = if (delta >= 0) "+" else ""
                                "$sign$delta% vs prev"
                            } ?: "Completed calls only"
                            StatMetricTile(
                                label = "Talk Time",
                                value = DurationFormatter.formatSeconds(breakdown.totalDurationSeconds),
                                supportingText = durationDelta,
                                accentColor = semanticColors.incoming,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                        ) {
                            StatMetricTile(
                                label = "Avg Completed",
                                value = DurationFormatter.formatSeconds(breakdown.averageCompletedDurationSeconds),
                                supportingText = "Longest ${DurationFormatter.formatSeconds(breakdown.longestCallSeconds)}",
                                accentColor = semanticColors.outgoing,
                                modifier = Modifier.weight(1f),
                            )
                            StatMetricTile(
                                label = "Missed / Unans. Out",
                                value = "${breakdown.missedCount} / ${breakdown.outgoingAttemptedCount}",
                                supportingText = "${breakdown.outgoingCompletedCount} connected out",
                                accentColor = semanticColors.missed,
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }
                }

                item(key = "overview_breakdown") {
                    CallScopeCard {
                        Text(
                            text = "Call Direction & Outcome",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        CallBreakdownBar(breakdown = breakdown)
                    }
                }

                item(key = "overview_weekly_trend") {
                    CallScopeCard {
                        Text(
                            text = "Weekly Call Volume",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        TrendBarChart(buckets = analytics.weeklyTrends)
                    }
                }

                if (analytics.topContactsByDuration.isNotEmpty() || analytics.topContactsByCount.isNotEmpty()) {
                    item(key = "overview_top_contacts") {
                        CallScopeCard {
                            Text(
                                text = "Most Active (${analytics.period.label})",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            val topItems = analytics.topContactsByCount.take(5)
                            topItems.forEach { metric ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = metric.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                        )
                                        Text(
                                            text = "${metric.callCount} call(s) • ${metric.completedCount} completed",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = DurationFormatter.formatSeconds(metric.totalDurationSeconds),
                                        style = MaterialTheme.typography.labelMedium,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }

                if (uiState.simInventory.hasReliableMultiSim) {
                    item(key = "overview_dual_sim") {
                        CallScopeCard {
                            Text(
                                text = "SIM Activity",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            uiState.simInventory.accounts.forEach { account ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        text = account.label,
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = "${account.callCount} calls • ${DurationFormatter.formatSeconds(account.totalDurationSeconds)}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                            if (uiState.simInventory.recordsMissingSimMetadata > 0) {
                                Text(
                                    text = "${uiState.simInventory.recordsMissingSimMetadata} record(s) have no SIM metadata and remain preserved.",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }

                item(key = "recent_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Recent Calls",
                            style = MaterialTheme.typography.titleMedium,
                        )
                        OutlinedButton(onClick = onOpenHistory) {
                            Text("View All")
                        }
                    }
                }

                items(
                    items = recentPreview,
                    key = { record -> record.id },
                ) { record ->
                    CallRecordRowCard(
                        record = record,
                        maskNumbers = uiState.maskNumbers,
                        simLabel = record.phoneAccountId?.let { uiState.simInventory.labelsByAccountId[it] },
                    )
                }
            }
        }
    }
}
