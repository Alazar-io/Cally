package com.callscope.app.presentation.overview

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.model.ImportStatus
import com.callscope.app.presentation.components.CallRecordRowCard
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.EmptyStateCard
import com.callscope.app.presentation.components.ErrorStateCard
import com.callscope.app.presentation.components.LoadingStateCard
import com.callscope.app.presentation.components.PermissionBannerCard
import com.callscope.app.presentation.components.StatMetricTile
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors

@Composable
fun OverviewScreen(
    uiState: CallArchiveUiState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onOpenHistory: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticCallColors.current
    val recentPreview = uiState.archivedRecords.take(5)
    val recentDurationSeconds = uiState.archivedRecords.sumOf { it.durationSeconds }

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

        item(key = "overview_metrics") {
            CallScopeCard {
                Text(
                    text = "Local Archive Overview",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    StatMetricTile(
                        label = "Archived Calls",
                        value = uiState.totalArchivedCount.toString(),
                        supportingText = "Stored locally in Room",
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricTile(
                        label = "Recent 50 Duration",
                        value = DurationFormatter.formatSeconds(recentDurationSeconds),
                        supportingText = "Detailed analytics in M4",
                        accentColor = semanticColors.incoming,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    val syncStatusText = when {
                        uiState.isSyncing -> "Syncing"
                        uiState.syncStatus?.lastImportStatus == ImportStatus.SUCCESS -> "Up to date"
                        uiState.syncStatus?.lastImportStatus == ImportStatus.PERMISSION_MISSING -> "Paused"
                        uiState.syncStatus?.lastImportStatus == ImportStatus.RETRY_SCHEDULED -> "Retry queued"
                        uiState.syncStatus?.lastImportStatus == ImportStatus.ERROR -> "Error"
                        else -> "Pending"
                    }
                    StatMetricTile(
                        label = "Sync State",
                        value = syncStatusText,
                        supportingText = uiState.syncStatus?.lastSyncTrigger?.label ?: "Not yet synced",
                        accentColor = semanticColors.outgoing,
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricTile(
                        label = "Background Sync",
                        value = if (uiState.permissionState == CallLogPermissionState.GRANTED) "Active" else "Paused",
                        supportingText = uiState.backgroundSchedule.state.label,
                        accentColor = MaterialTheme.colorScheme.secondary,
                        modifier = Modifier.weight(1f),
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

            uiState.archivedRecords.isEmpty() -> {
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
                item(key = "recent_header") {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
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
                    )
                }
            }
        }
    }
}
