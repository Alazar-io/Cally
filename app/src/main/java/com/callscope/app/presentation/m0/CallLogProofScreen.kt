package com.callscope.app.presentation.m0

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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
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
import com.callscope.app.data.platform.calllog.CallLogMetadataSummary
import com.callscope.app.data.platform.calllog.CallLogSampleRecord
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallLogProofScreen(
    uiState: CallLogProofUiState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onRefresh: () -> Unit,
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
                            text = "Milestone 0 — Feasibility Proof",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
                actions = {
                    if (uiState.permissionState == CallLogPermissionState.GRANTED) {
                        TextButton(
                            onClick = onRefresh,
                            enabled = !uiState.isLoading,
                        ) {
                            Text("Refresh")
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
                    onRefresh = onRefresh,
                )
            }

            uiState.diagnostics?.let { diagnostics ->
                item(key = "device_diagnostics") {
                    DeviceDiagnosticsCard(diagnostics = diagnostics)
                }
            }

            if (uiState.permissionState == CallLogPermissionState.GRANTED) {
                when {
                    uiState.isLoading -> {
                        item(key = "loading_state") {
                            LoadingCard()
                        }
                    }

                    uiState.errorMessage != null -> {
                        item(key = "error_state") {
                            ErrorCard(
                                message = uiState.errorMessage,
                                onRetry = onRefresh,
                            )
                        }
                    }

                    else -> {
                        uiState.metadataSummary?.let { summary ->
                            item(key = "metadata_summary") {
                                MetadataSummaryCard(summary = summary)
                            }
                        }

                        if (uiState.records.isEmpty()) {
                            item(key = "empty_state") {
                                EmptyCallLogCard(onRefresh = onRefresh)
                            }
                        } else {
                            item(key = "sample_header") {
                                Text(
                                    text = "Sample Call Records (${uiState.records.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.SemiBold,
                                )
                            }

                            items(
                                items = uiState.records,
                                key = { record -> "${record.id}_${record.dateEpochMs}" },
                            ) { record ->
                                CallSampleRecordCard(
                                    record = record,
                                    formattedTimestamp = formatTimestamp(
                                        epochMs = record.dateEpochMs,
                                        formatter = dateFormatter,
                                    ),
                                )
                            }
                        }
                    }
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
    onRefresh: () -> Unit,
) {
    val (statusLabel, description, isWarning) = when (permissionState) {
        CallLogPermissionState.GRANTED -> Triple(
            "Granted",
            "READ_CALL_LOG is active. CallScope can read a bounded sample locally without sending data anywhere.",
            false,
        )

        CallLogPermissionState.NOT_REQUESTED -> Triple(
            "Not Requested",
            "CallScope needs READ_CALL_LOG to read your device's local call history for offline analytics. Your records never leave this device.",
            false,
        )

        CallLogPermissionState.DENIED_CAN_RETRY -> Triple(
            "Denied",
            "Call-log access was denied. Without READ_CALL_LOG, CallScope cannot read call history. You can retry the system permission request below.",
            true,
        )

        CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED -> Triple(
            "Blocked / Permanently Denied",
            "The system permission dialog is unavailable. Either permission was denied permanently, or READ_CALL_LOG was not allowlisted by the package installer (hard-restricted permission). Check App Info settings or install via Android Studio / ADB.",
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
            Spacer(modifier = Modifier.height(4.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                when (permissionState) {
                    CallLogPermissionState.GRANTED -> {
                        OutlinedButton(onClick = onRefresh) {
                            Text("Re-query Sample")
                        }
                    }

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
                text = "Device: ${diagnostics.manufacturer} ${diagnostics.model}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "Android: ${diagnostics.androidVersion} (API ${diagnostics.sdkInt})",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "Installer package: ${diagnostics.installerPackage ?: "None / Direct ADB or Unknown"}",
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

@Composable
private fun MetadataSummaryCard(summary: CallLogMetadataSummary) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            Text(
                text = "Cellular vs. VoIP & SIM Metadata Inspection",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "Sampled: ${summary.totalSampled} | Rows with PHONE_ACCOUNT_ID: ${summary.rowsWithPhoneAccountId}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = "Preliminary classification — Cellular: ${summary.cellularCandidateCount}, Third-party/VoIP: ${summary.thirdPartyCandidateCount}, Unclassified: ${summary.unclassifiedCount}",
                style = MaterialTheme.typography.bodySmall,
            )
            Text(
                text = if (summary.distinctComponentNames.isEmpty()) {
                    "Account components: none reported"
                } else {
                    "Account components: ${summary.distinctComponentNames.joinToString()}"
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            if (summary.observedFeatureFlags.isNotEmpty()) {
                Text(
                    text = "Observed FEATURES flags: ${summary.observedFeatureFlags.joinToString()}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun CallSampleRecordCard(
    record: CallLogSampleRecord,
    formattedTimestamp: String,
) {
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
                    text = record.displayTitle,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    text = record.callType.label,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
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
            Text(
                text = "Origin: ${record.originClassification.label} • Component: ${record.phoneAccountComponentName ?: "null"}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            val extras = buildList {
                add("Account ID: ${record.phoneAccountIdHint ?: "none"}")
                if (record.featureFlags.isNotEmpty()) {
                    add("Features: ${record.featureFlags.joinToString("+")}")
                }
            }
            Text(
                text = extras.joinToString(" • "),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun LoadingCard() {
    Card {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(20.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            CircularProgressIndicator()
            Text(
                text = "Reading call-log sample…",
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun EmptyCallLogCard(onRefresh: () -> Unit) {
    Card {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                text = "No call records found",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
            )
            Text(
                text = "The query succeeded, but CallLog.Calls returned 0 rows on this device.",
                style = MaterialTheme.typography.bodySmall,
            )
            OutlinedButton(onClick = onRefresh) {
                Text("Refresh")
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
                text = "Call-log query failed",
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
                Text("Retry")
            }
        }
    }
}

private fun formatTimestamp(epochMs: Long, formatter: DateTimeFormatter): String {
    if (epochMs <= 0L) return "Unknown time"
    return formatter.format(Instant.ofEpochMilli(epochMs))
}
