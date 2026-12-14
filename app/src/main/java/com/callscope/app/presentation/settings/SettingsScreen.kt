package com.callscope.app.presentation.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.domain.model.ImportStatus
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.PermissionBannerCard
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.ThemeMode
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun SettingsScreen(
    uiState: CallArchiveUiState,
    onThemeModeChange: (ThemeMode) -> Unit,
    onToggleMaskNumbers: (Boolean) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onFullRescan: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(CallScopeSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        if (uiState.permissionState != CallLogPermissionState.GRANTED) {
            item(key = "settings_permission") {
                PermissionBannerCard(
                    permissionState = uiState.permissionState,
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                )
            }
        }

        item(key = "appearance_card") {
            CallScopeCard {
                Text(
                    text = "Appearance",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Choose how CallScope adapts to light and dark themes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = uiState.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.label) },
                        )
                    }
                }
            }
        }

        item(key = "privacy_card") {
            CallScopeCard {
                Text(
                    text = "Privacy",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mask phone numbers",
                            style = MaterialTheme.typography.bodyMedium,
                        )
                        Text(
                            text = "Hide middle digits when displaying uncached numbers.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    Switch(
                        checked = uiState.maskNumbers,
                        onCheckedChange = onToggleMaskNumbers,
                    )
                }
            }
        }

        item(key = "sync_card") {
            val syncStatus = uiState.syncStatus
            CallScopeCard {
                Text(
                    text = "Synchronization",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Archived in Room: ${uiState.totalArchivedCount} record(s)",
                    style = MaterialTheme.typography.bodyMedium,
                )
                val statusLabel = when {
                    uiState.isSyncing -> "Syncing (${uiState.activeTrigger?.label ?: "Active"})…"
                    syncStatus != null -> formatSyncStatus(syncStatus.lastImportStatus, syncStatus.lastSyncTrigger?.label)
                    else -> "Never synced"
                }
                Text(
                    text = "Status: $statusLabel",
                    style = MaterialTheme.typography.bodySmall,
                )
                syncStatus?.lastImportStartedEpochMs?.let { attemptAt ->
                    Text(
                        text = "Last attempt: ${formatEpoch(attemptAt, dateFormatter)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                syncStatus?.lastSuccessfulSyncEpochMs?.let { syncedAt ->
                    Text(
                        text = "Last successful sync: ${formatEpoch(syncedAt, dateFormatter)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (syncStatus != null && syncStatus.consecutiveFailureCount > 0) {
                    Text(
                        text = "Consecutive failures: ${syncStatus.consecutiveFailureCount}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                val countsText = uiState.lastRunSummary ?: syncStatus?.let {
                    "Last run: ${it.lastInsertedCount} inserted, ${it.lastUpdatedCount} updated, ${it.lastUnchangedCount} unchanged (${it.lastImportBatchCount} batch(es))"
                }
                countsText?.let {
                    Text(
                        text = it,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "Background schedule: ${uiState.backgroundSchedule.state.label}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                uiState.backgroundSchedule.nextScheduleTimeMs?.let { nextMs ->
                    Text(
                        text = "Next background window: ${formatEpoch(nextMs, dateFormatter)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = "Android Doze and OEM battery policies can defer periodic background work.",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (uiState.isSyncing) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                Row(horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                    Button(
                        onClick = onSyncNow,
                        enabled = !uiState.isSyncing && uiState.permissionState == CallLogPermissionState.GRANTED,
                    ) {
                        Text("Sync Now")
                    }
                    OutlinedButton(
                        onClick = onFullRescan,
                        enabled = !uiState.isSyncing && uiState.permissionState == CallLogPermissionState.GRANTED,
                    ) {
                        Text("Full Scan")
                    }
                }
            }
        }

        uiState.diagnostics?.let { diagnostics ->
            item(key = "diagnostics_card") {
                CallScopeCard {
                    Text(
                        text = "Device & Install Diagnostics",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Device: ${diagnostics.manufacturer} ${diagnostics.model}",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "Android: ${diagnostics.androidVersion} (API ${diagnostics.sdkInt})",
                        style = MaterialTheme.typography.bodySmall,
                    )
                    Text(
                        text = "Installer: ${diagnostics.installerPackage ?: "None / Direct ADB"}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

private fun formatSyncStatus(status: ImportStatus, triggerLabel: String?): String {
    val base = when (status) {
        ImportStatus.IDLE -> "Idle"
        ImportStatus.IN_PROGRESS -> "In progress"
        ImportStatus.SUCCESS -> "Succeeded"
        ImportStatus.RETRY_SCHEDULED -> "Retry scheduled (backoff)"
        ImportStatus.PERMISSION_MISSING -> "Permission missing"
        ImportStatus.ERROR -> "Error"
    }
    return if (triggerLabel != null) "$base via $triggerLabel" else base
}

private fun formatEpoch(epochMs: Long, formatter: DateTimeFormatter): String {
    if (epochMs <= 0L) return "Unknown"
    return formatter.format(Instant.ofEpochMilli(epochMs))
}
