package com.callscope.app.presentation.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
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
import kotlin.math.abs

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
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.72f)),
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
fun CallySectionHeader(
    title: String,
    subtitle: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = CallScopeSpacing.xs),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onBackground,
            )
            if (subtitle != null) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        if (actionLabel != null && onAction != null) {
            TextButton(onClick = onAction) {
                Text(actionLabel)
            }
        }
    }
}

@Composable
fun StatMetricTile(
    label: String,
    value: String,
    supportingText: String? = null,
    modifier: Modifier = Modifier,
    accentColor: Color = MaterialTheme.colorScheme.primary,
    containerColor: Color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.72f),
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.medium,
        color = containerColor,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = CallScopeSpacing.md, vertical = CallScopeSpacing.md),
            verticalArrangement = Arrangement.spacedBy(3.dp),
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
fun InitialsAvatar(
    displayName: String,
    isResolvedContact: Boolean,
    modifier: Modifier = Modifier,
    size: Dp = 42.dp,
) {
    val semantic = LocalSemanticCallColors.current
    val palette = listOf(
        MaterialTheme.colorScheme.primary,
        semantic.incoming,
        MaterialTheme.colorScheme.tertiary,
        semantic.outgoing,
    )
    val accent = if (isResolvedContact) {
        palette[abs(displayName.hashCode()) % palette.size]
    } else {
        semantic.subtleText
    }
    val initials = computeInitials(displayName, isResolvedContact)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(accent.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = accent,
            maxLines = 1,
        )
    }
}

private fun computeInitials(displayName: String, isResolvedContact: Boolean): String {
    if (!isResolvedContact) return "#"
    val words = displayName.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    return when {
        words.isEmpty() -> "?"
        words.size == 1 -> words[0].take(2).uppercase()
        else -> "${words.first().first()}${words.last().first()}".uppercase()
    }
}

@Composable
fun CallDirectionGlyph(
    callType: CallTypeKind,
    tint: Color,
    modifier: Modifier = Modifier,
    containerSize: Dp = 36.dp,
) {
    Box(
        modifier = modifier
            .size(containerSize)
            .clip(CircleShape)
            .background(tint.copy(alpha = 0.14f)),
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.size(containerSize * 0.46f)) {
            val w = size.width
            val h = size.height
            val stroke = Stroke(
                width = w * 0.145f,
                cap = StrokeCap.Round,
                join = StrokeJoin.Round,
            )

            when (callType) {
                CallTypeKind.Incoming -> {
                    // Down-left incoming arrow
                    drawLine(tint, Offset(w * 0.82f, h * 0.18f), Offset(w * 0.20f, h * 0.80f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    val head = Path().apply {
                        moveTo(w * 0.20f, h * 0.42f)
                        lineTo(w * 0.20f, h * 0.80f)
                        lineTo(w * 0.58f, h * 0.80f)
                    }
                    drawPath(head, tint, style = stroke)
                }

                CallTypeKind.Outgoing -> {
                    // Up-right outgoing arrow
                    drawLine(tint, Offset(w * 0.20f, h * 0.80f), Offset(w * 0.82f, h * 0.18f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                    val head = Path().apply {
                        moveTo(w * 0.44f, h * 0.18f)
                        lineTo(w * 0.82f, h * 0.18f)
                        lineTo(w * 0.82f, h * 0.56f)
                    }
                    drawPath(head, tint, style = stroke)
                }

                CallTypeKind.Missed -> {
                    // Bounce/V missed-call path
                    val bounce = Path().apply {
                        moveTo(w * 0.14f, h * 0.30f)
                        lineTo(w * 0.50f, h * 0.72f)
                        lineTo(w * 0.84f, h * 0.26f)
                    }
                    drawPath(bounce, tint, style = stroke)
                    val head = Path().apply {
                        moveTo(w * 0.58f, h * 0.26f)
                        lineTo(w * 0.84f, h * 0.26f)
                        lineTo(w * 0.84f, h * 0.52f)
                    }
                    drawPath(head, tint, style = stroke)
                }

                CallTypeKind.Rejected, CallTypeKind.Blocked -> {
                    // Diagonal slash circle
                    drawCircle(tint, radius = w * 0.40f, style = stroke)
                    drawLine(tint, Offset(w * 0.24f, h * 0.24f), Offset(w * 0.76f, h * 0.76f), strokeWidth = stroke.width, cap = StrokeCap.Round)
                }

                else -> {
                    drawCircle(tint, radius = w * 0.26f)
                }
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
                "CALLY reads your device call log locally to build offline analytics. Your data never leaves your phone."
        CallLogPermissionState.DENIED_CAN_RETRY ->
            "Call log permission denied" to
                "New calls cannot be synced without READ_CALL_LOG. Previously archived records remain safe on-device."
        CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED ->
            "Permission unavailable in prompt" to
                "Open App Settings to enable Call logs permission, or allow restricted settings for sideloaded installs."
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
            CircularProgressIndicator(modifier = Modifier.size(28.dp), strokeWidth = 3.dp)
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
    val outcomeLabel = when {
        record.callType == CallTypeKind.Outgoing && record.durationSeconds == 0L -> "Unanswered"
        else -> record.callType.label
    }

    val cardContent: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CallScopeSpacing.md, vertical = CallScopeSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
        ) {
            CallDirectionGlyph(
                callType = record.callType,
                tint = badgeColor,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (record.cachedName != null) {
                    Text(
                        text = displayNumber,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                val metaParts = buildList {
                    add(timestampText)
                    if (!simLabel.isNullOrBlank()) add(simLabel)
                    if (record.featureFlags.isNotEmpty()) add(record.featureFlags.joinToString("+"))
                }
                Text(
                    text = metaParts.joinToString(" • "),
                    style = MaterialTheme.typography.bodySmall,
                    color = semanticColors.subtleText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = if (record.durationSeconds > 0L) {
                        DurationFormatter.formatSeconds(record.durationSeconds)
                    } else {
                        "—"
                    },
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Surface(
                    shape = MaterialTheme.shapes.extraSmall,
                    color = badgeColor.copy(alpha = 0.14f),
                ) {
                    Text(
                        text = outcomeLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = badgeColor,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp),
                    )
                }
            }
        }
    }

    if (onClick != null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            onClick = onClick,
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            content = cardContent,
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.medium,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f)),
            content = cardContent,
        )
    }
}

private val DefaultCallDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault())
