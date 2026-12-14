package com.callscope.app.presentation.settings

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.callscope.app.BuildConfig
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.domain.backup.RestoreMode
import com.callscope.app.domain.model.ImportStatus
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.CallyLauncherPreviewBadge
import com.callscope.app.presentation.components.CallySectionHeader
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
    onRequestPhoneStatePermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onFullRescan: () -> Unit,
    onLaunchExportBackup: () -> Unit,
    onLaunchRestorePicker: () -> Unit,
    onConfirmRestore: (RestoreMode) -> Unit,
    onDismissPendingBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").withZone(ZoneId.systemDefault())
    }
    var showExportWarningDialog by rememberSaveable { mutableStateOf(false) }
    var confirmDestructiveReplace by rememberSaveable { mutableStateOf(false) }

    if (showExportWarningDialog) {
        AlertDialog(
            onDismissRequest = { showExportWarningDialog = false },
            title = { Text("Sensitive Data Warning") },
            text = {
                Text(
                    "Exported CALLY backup files contain unencrypted private call history " +
                        "(phone numbers, timestamps, durations, and cached names). " +
                        "Never upload or share backups publicly, and delete copies when no longer needed."
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportWarningDialog = false
                        onLaunchExportBackup()
                    }
                ) {
                    Text("Choose Save Location")
                }
            },
            dismissButton = {
                TextButton(onClick = { showExportWarningDialog = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    val pendingDoc = uiState.pendingBackupDocument
    if (pendingDoc != null) {
        AlertDialog(
            onDismissRequest = {
                confirmDestructiveReplace = false
                onDismissPendingBackup()
            },
            title = { Text(if (confirmDestructiveReplace) "Confirm Full Archive Replace" else "Restore Local Backup") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                    if (!confirmDestructiveReplace) {
                        Text(
                            text = "Backup v${pendingDoc.formatVersion} • ${pendingDoc.recordCount} record(s)",
                            style = MaterialTheme.typography.titleSmall,
                        )
                        Text(
                            text = "Exported: ${formatEpoch(pendingDoc.exportedAtEpochMs, dateFormatter)}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Current archive: ${uiState.totalArchivedCount} record(s). Merge keeps existing calls and skips duplicates; Replace permanently overwrites the current archive.",
                            style = MaterialTheme.typography.bodySmall,
                        )
                    } else {
                        Text(
                            text = "This will permanently delete all ${uiState.totalArchivedCount} existing record(s) in Room and replace them with ${pendingDoc.recordCount} record(s) from this backup.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.error,
                        )
                    }
                }
            },
            confirmButton = {
                if (!confirmDestructiveReplace) {
                    Button(
                        onClick = {
                            confirmDestructiveReplace = false
                            onConfirmRestore(RestoreMode.MERGE)
                        }
                    ) {
                        Text("Merge Safely")
                    }
                } else {
                    Button(
                        onClick = {
                            confirmDestructiveReplace = false
                            onConfirmRestore(RestoreMode.REPLACE)
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.error,
                            contentColor = MaterialTheme.colorScheme.onError,
                        ),
                    ) {
                        Text("Confirm Replace")
                    }
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                    if (!confirmDestructiveReplace && uiState.totalArchivedCount > 0) {
                        OutlinedButton(onClick = { confirmDestructiveReplace = true }) {
                            Text("Replace Instead", color = MaterialTheme.colorScheme.error)
                        }
                    } else if (!confirmDestructiveReplace) {
                        OutlinedButton(
                            onClick = { onConfirmRestore(RestoreMode.REPLACE) }
                        ) {
                            Text("Restore")
                        }
                    }
                    TextButton(
                        onClick = {
                            confirmDestructiveReplace = false
                            onDismissPendingBackup()
                        }
                    ) {
                        Text("Cancel")
                    }
                }
            },
        )
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = CallScopeSpacing.lg, vertical = CallScopeSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        item(key = "brand_about_card") {
            CallScopeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    CallyLauncherPreviewBadge(size = 54.dp)
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = "CALLY",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.6.sp,
                            ),
                        )
                        Text(
                            text = "Your calls. Your patterns. Your insights.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = "Version ${BuildConfig.VERSION_NAME} • Private & Offline-First",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }
            }
        }

        if (uiState.permissionState != CallLogPermissionState.GRANTED) {
            item(key = "settings_permission") {
                PermissionBannerCard(
                    permissionState = uiState.permissionState,
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                )
            }
        }

        item(key = "section_appearance") {
            CallySectionHeader(title = "Appearance & Privacy")
        }

        item(key = "appearance_card") {
            CallScopeCard {
                Text(
                    text = "Theme Mode",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Choose how CALLY adapts to Light, Deep Midnight Navy Dark, or your system theme.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    ThemeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = uiState.themeMode == mode,
                            onClick = { onThemeModeChange(mode) },
                            label = { Text(mode.label) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                    }
                }
            }
        }

        item(key = "privacy_card") {
            CallScopeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Mask phone numbers",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold,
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

        item(key = "section_sync") {
            CallySectionHeader(title = "Call Log Synchronization")
        }

        item(key = "sync_card") {
            val syncStatus = uiState.syncStatus
            CallScopeCard {
                Text(
                    text = "Archived locally: ${uiState.totalArchivedCount} record(s)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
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

        item(key = "section_data_sim") {
            CallySectionHeader(title = "Dual-SIM & Data Management")
        }

        item(key = "dual_sim_card") {
            CallScopeCard {
                Text(
                    text = "Dual-SIM Identification",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                val simInv = uiState.simInventory
                Text(
                    text = "Observed account IDs: ${simInv.distinctObservedAccountCount} • Identified labels: ${simInv.accounts.size}",
                    style = MaterialTheme.typography.bodySmall,
                )
                if (simInv.recordsMissingSimMetadata > 0) {
                    Text(
                        text = "${simInv.recordsMissingSimMetadata} record(s) have missing SIM metadata and remain preserved.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Text(
                    text = if (uiState.phoneStatePermissionGranted) {
                        "OS SIM metadata access (READ_PHONE_STATE): Granted"
                    } else {
                        "SIM slot labels only appear when reliably identifiable. Optional READ_PHONE_STATE allows reading carrier slot names."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!uiState.phoneStatePermissionGranted) {
                    OutlinedButton(onClick = onRequestPhoneStatePermission) {
                        Text("Identify Physical SIMs")
                    }
                }
            }
        }

        item(key = "backup_restore_card") {
            CallScopeCard {
                Text(
                    text = "Local Backup & Restore",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                )
                Text(
                    text = "Export or restore a versioned JSON archive locally on this device. Backups include SHA-256 integrity checks and never leave your phone automatically.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (uiState.isBackupBusy) {
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
                uiState.backupStatusMessage?.let { status ->
                    Text(
                        text = status,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                uiState.backupErrorMessage?.let { err ->
                    Text(
                        text = err,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                    Button(
                        onClick = { showExportWarningDialog = true },
                        enabled = !uiState.isBackupBusy && !uiState.isSyncing && uiState.totalArchivedCount > 0,
                    ) {
                        Text("Export Backup")
                    }
                    OutlinedButton(
                        onClick = onLaunchRestorePicker,
                        enabled = !uiState.isBackupBusy && !uiState.isSyncing,
                    ) {
                        Text("Restore Backup")
                    }
                }
            }
        }

        uiState.diagnostics?.let { diagnostics ->
            item(key = "section_diagnostics") {
                CallySectionHeader(title = "Device & Permissions")
            }

            item(key = "diagnostics_card") {
                CallScopeCard {
                    Text(
                        text = "Device & Install Diagnostics",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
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
                    OutlinedButton(onClick = onOpenAppSettings) {
                        Text("Manage System Permissions")
                    }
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
