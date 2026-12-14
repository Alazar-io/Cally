package com.callscope.app.presentation.m1

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.DeviceInstallDiagnostics
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.core.util.PhoneNumberMasker
import com.callscope.app.data.platform.calllog.CallClassificationInspector
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.model.ImportStatus
import com.callscope.app.domain.model.SyncStatusSnapshot
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallArchiveScreen(
    uiState: CallArchiveUiState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onFullRescan: () -> Unit,
    onToggleMaskNumbers: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    val dateFormatter = remember {
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
            .withZone(ZoneId.systemDefault())
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "CallScope",
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = "Milestone 2 — Automatic Sync & Local Archive",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (uiState.permissionState == CallLogPermissionState.GRANTED) {
                        TextButton(
                            onClick = onSyncNow,
                            enabled = !uiState.isSyncing,
                        ) {
                            Text("Sync")
                        }
                    }
                },
            )
        },
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item(key = "permission_card") {
                PermissionStatusCard(
                    permissionState = uiState.permissionState,
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                )
            }

            item(key = "archive_status_card") {
                ArchiveStatusCard(
                    uiState = uiState,
                    formatter = dateFormatter,
                    onSyncNow = onSyncNow,
                    onFullRescan = onFullRescan,
                    onToggleMaskNumbers = onToggleMaskNumbers,
                )
            }

            uiState.errorMessage?.let { message ->
                item(key = "error_card") {
                    ErrorCard(message = message, onRetry = onSyncNow)
                }
            }

            uiState.diagnostics?.let { diagnostics ->
                item(key = "device_diagnostics") {
                    DeviceDiagnosticsCard(diagnostics = diagnostics)
                }
            }

            if (uiState.archivedRecords.isEmpty()) {
                item(key = "empty_archive") {
                    EmptyArchiveCard(
                        permissionGranted = uiState.permissionState == CallLogPermissionState.GRANTED,
                        onSyncNow = onSyncNow,
                    )
                }
            } else {
                item(key = "archive_header") {
                    Text(
                        text = "Archived Records (showing ${uiState.archivedRecords.size} of ${uiState.totalArchivedCount})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold,
                    )
                }

                items(
                    items = uiState.archivedRecords,
                    key = { record -> record.id },
                ) { record ->
                    ArchivedCallRecordCard(
                        record = record,
                        maskNumbers = uiState.maskNumbers,
                        formattedTimestamp = formatTimestamp(record.dateEpochMs, dateFormatter),
                    )
                }
            }
        }
    }
}

@Composable
private fun PermissionStatusCard(
    permissionState: CallLogPermissionState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
) {
    val (statusLabel, description, isWarning) = when (permissionState) {
        CallLogPermissionState.GRANTED -> Triple(
            "Granted",
            "READ_CALL_LOG is active. Foreground refresh and deferred WorkManager synchronization keep your local Room archive updated.",
            false,
        )

        CallLogPermissionState.NOT_REQUESTED -> Triple(
            "Not Requested",
            "CallScope needs READ_CALL_LOG to archive your call history locally. Existing archived records remain intact on-device.",
            false,
        )

        CallLogPermissionState.DENIED_CAN_RETRY -> Triple(
            "Denied",
            "READ_CALL_LOG was denied. Background sync is paused and new calls cannot be imported, while previously archived records remain preserved.",
            true,
        )

        CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED -> Triple(
            "Blocked / Permanently Denied",
            "Permission prompt is unavailable. Background sync is paused. Open App Settings to restore READ_CALL_LOG, or verify installer allowlisting.",
            true,
        )
    }

    Card(
        colors = CardDefaults.cardColors(
            containerColor = if (isWarning) {
                MaterialTheme.colorScheme.errorContainer
            } else {
                MaterialTheme.colorScheme.surfaceVariant
            },
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "READ_CALL_LOG Permission: $statusLabel",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (isWarning) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = if (isWarning) {
                    MaterialTheme.colorScheme.onErrorContainer
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
            )
            if (permissionState != CallLogPermissionState.GRANTED) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    when (permissionState) {
                        CallLogPermissionState.NOT_REQUESTED -> {
                            Button(onClick = onRequestPermission) {
                                Text("Grant Call Log Access")
                            }
                        }

                        CallLogPermissionState.DENIED_CAN_RETRY -> {
                            Button(onClick = onRequestPermission) {
                                Text("Retry Permission")
                            }
                            OutlinedButton(onClick = onOpenAppSettings) {
                                Text("App Settings")
                            }
                        }

                        CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED -> {
                            Button(onClick = onOpenAppSettings) {
                                Text("Open App Settings")
                            }
                            OutlinedButton(onClick = onRequestPermission) {
                                Text("Retry Prompt")
                            }
                        }

                        CallLogPermissionState.GRANTED -> Unit
                    }
                }
            }
        }
    }
}

@Composable
private fun ArchiveStatusCard(
    uiState: CallArchiveUiState,
    formatter: DateTimeFormatter,
    onSyncNow: () -> Unit,
    onFullRescan: () -> Unit,
    onToggleMaskNumbers: (Boolean) -> Unit,
) {
    val syncStatus: SyncStatusSnapshot? = uiState.syncStatus
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Synchronization & Local Archive",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Total archived in Room: ${uiState.totalArchivedCount}",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
            )
            val statusText = when {
                uiState.isSyncing -> "Syncing (${uiState.activeTrigger?.label ?: "Active"})…"
                syncStatus != null -> formatStatus(syncStatus.lastImportStatus, syncStatus.lastSyncTrigger?.label)
                else -> "Never synced"
            }
            Text(
                text = "Sync status: $statusText",
                style = MaterialTheme.typography.bodySmall,
            )
            syncStatus?.lastImportStartedEpochMs?.let { attemptAt ->
                Text(
                    text = "Last attempt: ${formatTimestamp(attemptAt, formatter)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            syncStatus?.lastSuccessfulSyncEpochMs?.let { syncedAt ->
                Text(
                    text = "Last successful sync: ${formatTimestamp(syncedAt, formatter)}",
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
            val runSummary = uiState.lastRunSummary ?: syncStatus?.let {
                "Counts: ${it.lastInsertedCount} inserted, ${it.lastUpdatedCount} updated, ${it.lastUnchangedCount} unchanged (${it.lastImportBatchCount} batch(es))"
            }
            runSummary?.let { summary ->
                Text(
                    text = summary,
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
                    text = "Next background window: ${formatTimestamp(nextMs, formatter)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Text(
                text = "Note: Android Doze and manufacturer battery policies can defer background sync.",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )

            if (uiState.isSyncing) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            Spacer(modifier = Modifier.height(2.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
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
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = "Mask",
                        style = MaterialTheme.typography.labelMedium,
                    )
                    Switch(
                        checked = uiState.maskNumbers,
                        onCheckedChange = onToggleMaskNumbers,
                    )
                }
            }
        }
    }
}

@Composable
private fun DeviceDiagnosticsCard(diagnostics: DeviceInstallDiagnostics) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = "Device & Install Diagnostics",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Device: ${diagnostics.manufacturer} ${diagnostics.model} • Android ${diagnostics.androidVersion} (API ${diagnostics.sdkInt})",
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

@Composable
private fun ArchivedCallRecordCard(
    record: ArchivedCallRecord,
    maskNumbers: Boolean,
    formattedTimestamp: String,
) {
    val displayNumber = if (maskNumbers) {
        PhoneNumberMasker.mask(record.rawNumber)
    } else {
        record.rawNumber.ifBlank { "Unknown / Withheld" }
    }
    val displayTitle = record.cachedName ?: displayNumber

    Surface(
        shape = MaterialTheme.shapes.medium,
        tonalElevation = 1.dp,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = record.callType.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            if (record.cachedName != null) {
                Text(
                    text = displayNumber,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = formattedTimestamp,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = DurationFormatter.formatSeconds(record.durationSeconds),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                )
            }
            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
            val accountHint = CallClassificationInspector.redactAccountIdHint(record.phoneAccountId) ?: "none"
            val details = buildList {
                add("Local ID #${record.id}")
                add("Provider ID #${record.providerCallId ?: "?"}")
                add(record.originClassification.label)
                add("Account: $accountHint")
                if (record.featureFlags.isNotEmpty()) {
                    add(record.featureFlags.joinToString("+"))
                }
            }
            Text(
                text = details.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun EmptyArchiveCard(
    permissionGranted: Boolean,
    onSyncNow: () -> Unit,
) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Local archive is empty",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = if (permissionGranted) {
                    "Tap Sync Now to copy available call records into Room."
                } else {
                    "Grant READ_CALL_LOG permission above to import existing call records."
                },
                style = MaterialTheme.typography.bodySmall,
            )
            if (permissionGranted) {
                OutlinedButton(onClick = onSyncNow) {
                    Text("Sync Now")
                }
            }
        }
    }
}

@Composable
private fun ErrorCard(
    message: String,
    onRetry: () -> Unit,
) {
    Card(
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "Synchronization issue",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            OutlinedButton(onClick = onRetry) {
                Text("Retry Sync")
            }
        }
    }
}

private fun formatStatus(status: ImportStatus, triggerLabel: String?): String {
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

private fun formatTimestamp(epochMs: Long, formatter: DateTimeFormatter): String {
    if (epochMs <= 0L) return "Unknown time"
    return formatter.format(Instant.ofEpochMilli(epochMs))
}
