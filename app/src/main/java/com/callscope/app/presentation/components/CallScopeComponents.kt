package com.callscope.app.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.core.util.PhoneNumberMasker
import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

@Composable
fun CallScopeCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surface,
    content: @Composable ColumnScope.() -> Unit,
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CallScopeSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
            content = content,
        )
    }
}

@Composable
fun StatMetricTile(
    label: String,
    value: String,
    supportingText: String? = null,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier.padding(CallScopeSpacing.md),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                style = MaterialTheme.typography.headlineSmall,
                color = accentColor,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (supportingText != null) {
                Text(
                    text = supportingText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
fun PermissionBannerCard(
    permissionState: CallLogPermissionState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (permissionState == CallLogPermissionState.GRANTED) return

    val (title, body) = when (permissionState) {
        CallLogPermissionState.NOT_REQUESTED ->
            "Call log access needed" to
                "CallScope reads your device call log locally to build offline analytics. Your data stays on-device."
        CallLogPermissionState.DENIED_CAN_RETRY ->
            "Call log permission denied" to
                "New calls cannot be synced without READ_CALL_LOG. Previously archived records remain safe on-device."
        CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED ->
            "Permission unavailable in prompt" to
                "Open App Settings to enable Call logs permission, or verify installer allowlisting."
        CallLogPermissionState.GRANTED -> "" to ""
    }

    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CallScopeSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = body,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Spacer(modifier = Modifier.height(2.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                when (permissionState) {
                    CallLogPermissionState.NOT_REQUESTED -> {
                        Button(onClick = onRequestPermission) {
                            Text("Grant Access")
                        }
                    }

                    CallLogPermissionState.DENIED_CAN_RETRY -> {
                        Button(onClick = onRequestPermission) {
                            Text("Retry")
                        }
                        OutlinedButton(onClick = onOpenAppSettings) {
                            Text("App Settings")
                        }
                    }

                    CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED -> {
                        Button(onClick = onOpenAppSettings) {
                            Text("Open Settings")
                        }
                        OutlinedButton(onClick = onRequestPermission) {
                            Text("Retry")
                        }
                    }

                    CallLogPermissionState.GRANTED -> Unit
                }
            }
        }
    }
}

@Composable
fun LoadingStateCard(
    message: String = "Loading call archive…",
    modifier: Modifier = Modifier,
) {
    CallScopeCard(modifier = modifier) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.lg),
        ) {
            CircularProgressIndicator()
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun EmptyStateCard(
    title: String,
    message: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    CallScopeCard(modifier = modifier) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
        )
        Text(
            text = message,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (actionLabel != null && onAction != null) {
            OutlinedButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun ErrorStateCard(
    title: String = "Something went wrong",
    message: String,
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Card(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.errorContainer,
        ),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CallScopeSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer,
            )
            if (onRetry != null) {
                OutlinedButton(onClick = onRetry) {
                    Text("Retry")
                }
            }
        }
    }
}

@Composable
fun CallRecordRowCard(
    record: ArchivedCallRecord,
    maskNumbers: Boolean,
    dateFormatter: DateTimeFormatter = DefaultCallDateFormatter,
    simLabel: String? = null,
    onClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticCallColors.current
    val badgeColor = when (record.callType) {
        CallTypeKind.Incoming -> semanticColors.incoming
        CallTypeKind.Outgoing -> semanticColors.outgoing
        CallTypeKind.Missed -> semanticColors.missed
        CallTypeKind.Rejected -> semanticColors.rejected
        CallTypeKind.Blocked -> semanticColors.blocked
        else -> MaterialTheme.colorScheme.secondary
    }

    val displayNumber = if (maskNumbers) {
        PhoneNumberMasker.mask(record.rawNumber)
    } else {
        record.rawNumber.ifBlank { "Unknown / Withheld" }
    }
    val title = record.cachedName ?: displayNumber
    val timestampText = if (record.dateEpochMs > 0L) {
        dateFormatter.format(Instant.ofEpochMilli(record.dateEpochMs))
    } else {
        "Unknown time"
    }

    val cardContent: @Composable () -> Unit = {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CallScopeSpacing.lg, vertical = CallScopeSpacing.md),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = badgeColor.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = record.callType.label,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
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
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val subtitle = buildList {
                    add(timestampText)
                    if (!simLabel.isNullOrBlank()) add(simLabel)
                    if (record.featureFlags.isNotEmpty()) add(record.featureFlags.joinToString("+"))
                }.joinToString(" • ")

                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = DurationFormatter.formatSeconds(record.durationSeconds),
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }

    if (onClick != null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            onClick = onClick,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            content = cardContent,
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            content = cardContent,
        )
    }
}

private val DefaultCallDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault())
