package com.callscope.app.presentation.overview

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.presentation.components.CallRecordRowCard
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.CallySectionHeader
import com.callscope.app.presentation.components.EmptyStateCard
import com.callscope.app.presentation.components.ErrorStateCard
import com.callscope.app.presentation.components.InitialsAvatar
import com.callscope.app.presentation.components.LoadingStateCard
import com.callscope.app.presentation.components.PermissionBannerCard
import com.callscope.app.presentation.components.StatMetricTile
import com.callscope.app.presentation.components.WeeklyWellbeingSection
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
    onOpenInsights: () -> Unit = {},
    onOpenContact: ((String) -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticCallColors.current
    val analytics = uiState.analytics
    val recentPreview = uiState.archivedRecords.take(5)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = CallScopeSpacing.lg, vertical = CallScopeSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        if (uiState.permissionState != CallLogPermissionState.GRANTED) {
            item(key = "permission_banner") {
                PermissionBannerCard(
                    permissionState = uiState.permissionState,
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    isPotentiallySideloadRestricted = uiState.diagnostics?.isPotentiallySideloadRestricted == true,
                )
            }
        }

        if (uiState.isSyncing) {
            item(key = "sync_progress") {
                CallScopeCard {
                    Text(
                        text = "Syncing with device call log (${uiState.activeTrigger?.label ?: "Active"})…",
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

        item(key = "overview_header_and_periods") {
            Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        text = "Your calls. Your patterns. Your insights.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.weight(1f),
                    )
                    if (uiState.totalArchivedCount > 0) {
                        Text(
                            text = "${uiState.totalArchivedCount} archived",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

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
                            border = null,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }
        }

        when {
            uiState.isSyncing && uiState.archivedRecords.isEmpty() -> {
                item(key = "loading_initial") {
                    LoadingStateCard(message = "Importing call history into CALLY's local archive…")
                }
            }

            analytics == null || uiState.archivedRecords.isEmpty() -> {
                item(key = "empty_overview") {
                    EmptyStateCard(
                        title = "No archived calls yet",
                        message = if (uiState.permissionState == CallLogPermissionState.GRANTED) {
                            "Run a sync to copy your device call history into CALLY's local archive."
                        } else {
                            "Once call log access is enabled, CALLY imports and analyzes your cellular call history locally."
                        },
                        actionLabel = if (uiState.permissionState == CallLogPermissionState.GRANTED) "Sync Now" else null,
                        onAction = if (uiState.permissionState == CallLogPermissionState.GRANTED) onSyncNow else null,
                    )
                }
            }

            else -> {
                val breakdown = analytics.breakdown
                val comparison = analytics.comparison

                // Hero anchor card: layered architectural Teal surface + Outfit tabular readout
                item(key = "overview_hero") {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.extraLarge,
                        color = semanticColors.heroContainer,
                    ) {
                        Box(modifier = Modifier.fillMaxWidth()) {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                val w = size.width
                                val h = size.height
                                val sweep = androidx.compose.ui.graphics.Path().apply {
                                    moveTo(w * 0.48f, 0f)
                                    lineTo(w, 0f)
                                    lineTo(w, h * 0.88f)
                                    cubicTo(w * 0.72f, h * 0.62f, w * 0.56f, h * 0.28f, w * 0.48f, 0f)
                                    close()
                                }
                                drawPath(
                                    path = sweep,
                                    color = semanticColors.heroOnContainer.copy(alpha = 0.055f),
                                )
                            }
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(CallScopeSpacing.xl),
                                verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
                            ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "TALK TIME • ${analytics.period.label.uppercase()}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = semanticColors.heroOnContainer.copy(alpha = 0.78f),
                                )
                                comparison?.durationDeltaPercent?.let { delta ->
                                    val sign = if (delta >= 0) "+" else ""
                                    Surface(
                                        shape = MaterialTheme.shapes.extraSmall,
                                        color = semanticColors.heroOnContainer.copy(alpha = 0.14f),
                                    ) {
                                        Text(
                                            text = "$sign$delta% vs prev",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = semanticColors.heroOnContainer,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                        )
                                    }
                                }
                            }

                            Text(
                                text = DurationFormatter.formatSeconds(breakdown.totalDurationSeconds),
                                style = MaterialTheme.typography.displayLarge,
                                color = semanticColors.heroOnContainer,
                            )

                            HorizontalDivider(
                                color = semanticColors.heroOnContainer.copy(alpha = 0.16f),
                            )

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Total Calls",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semanticColors.heroOnContainer.copy(alpha = 0.72f),
                                    )
                                    val callDeltaSuffix = comparison?.callCountDeltaPercent?.let { d ->
                                        val s = if (d >= 0) "+" else ""
                                        " ($s$d%)"
                                    }.orEmpty()
                                    Text(
                                        text = "${breakdown.totalCalls}$callDeltaSuffix",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = semanticColors.heroOnContainer,
                                    )
                                }
                                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(
                                        text = "Avg Call",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semanticColors.heroOnContainer.copy(alpha = 0.72f),
                                    )
                                    Text(
                                        text = DurationFormatter.formatSeconds(breakdown.averageCompletedDurationSeconds),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = semanticColors.heroOnContainer,
                                    )
                                }
                                Column(
                                    horizontalAlignment = Alignment.End,
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = "Longest",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = semanticColors.heroOnContainer.copy(alpha = 0.72f),
                                    )
                                    Text(
                                        text = DurationFormatter.formatSeconds(breakdown.longestCallSeconds),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = semanticColors.heroOnContainer,
                                    )
                                }
                            }
                        }
                        }
                    }
                }

                // Compact 3-way direction strip
                item(key = "overview_direction_strip") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                    ) {
                        StatMetricTile(
                            label = "Incoming",
                            value = breakdown.incomingTotalCount.toString(),
                            supportingText = "${breakdown.incomingCompletedCount} answered",
                            accentColor = semanticColors.incoming,
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f),
                        )
                        StatMetricTile(
                            label = "Outgoing",
                            value = breakdown.outgoingCompletedCount.toString(),
                            supportingText = "${breakdown.outgoingAttemptedCount} unans.",
                            accentColor = semanticColors.outgoing,
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f),
                        )
                        StatMetricTile(
                            label = "Missed",
                            value = breakdown.missedCount.toString(),
                            supportingText = if (breakdown.rejectedCount + breakdown.blockedCount > 0) {
                                "${breakdown.rejectedCount + breakdown.blockedCount} rej/blk"
                            } else {
                                "Not answered"
                            },
                            accentColor = semanticColors.missed,
                            containerColor = MaterialTheme.colorScheme.surface,
                            modifier = Modifier.weight(1f),
                        )
                    }
                }

                // Samsung Digital Wellbeing-inspired Weekly Report + Incoming/Outgoing capsule
                if (uiState.weeklyReports.isNotEmpty()) {
                    item(key = "overview_weekly_header") {
                        CallySectionHeader(
                            title = "Weekly Report",
                            actionLabel = "Deep Insights",
                            onAction = onOpenInsights,
                        )
                    }
                    item(key = "overview_weekly_report") {
                        WeeklyWellbeingSection(
                            reports = uiState.weeklyReports,
                            maskNumbers = uiState.maskNumbers,
                            simLabelsByAccountId = uiState.simInventory.labelsByAccountId,
                            onOpenContact = onOpenContact,
                        )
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

                if (analytics.topContactsByCount.isNotEmpty()) {
                    item(key = "overview_top_contacts") {
                        CallScopeCard {
                            Text(
                                text = "Most Active (${analytics.period.label})",
                                style = MaterialTheme.typography.titleMedium,
                            )
                            analytics.topContactsByCount.take(5).forEachIndexed { idx, metric ->
                                if (idx > 0) {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))
                                }
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 2.dp),
                                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    InitialsAvatar(
                                        displayName = metric.displayName,
                                        isResolvedContact = metric.hasContactName,
                                        size = 36.dp,
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = metric.displayName,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                        Text(
                                            text = "${metric.callCount} call(s) • ${metric.completedCount} completed",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Text(
                                        text = DurationFormatter.formatSeconds(metric.totalDurationSeconds),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                            }
                        }
                    }
                }

                item(key = "recent_header") {
                    CallySectionHeader(
                        title = "Recent Activity",
                        actionLabel = "View All",
                        onAction = onOpenHistory,
                    )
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
