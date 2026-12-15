package com.callscope.app.presentation.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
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
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        shadowElevation = if (isLight) 1.dp else 0.dp,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isLight) 0.55f else 0.25f)),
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
    containerColor: Color = MaterialTheme.colorScheme.surface,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.large,
        color = containerColor,
        shadowElevation = if (isLight) 1.dp else 0.dp,
        border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isLight) 0.55f else 0.22f)),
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
    val bgColor = if (isResolvedContact) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceVariant
    }
    val fgColor = if (isResolvedContact) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    val initials = computeInitials(displayName, isResolvedContact)

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = initials,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
            color = fgColor,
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
fun CallyLaunchSplash(
    modifier: Modifier = Modifier,
    settledForPreview: Boolean = false,
) {
    val semantic = LocalSemanticCallColors.current
    val badgeScale = remember(settledForPreview) { Animatable(if (settledForPreview) 1f else 0.78f) }
    val pulseProgress = remember(settledForPreview) { Animatable(if (settledForPreview) 1f else 0f) }
    val arcProgress = remember(settledForPreview) { Animatable(if (settledForPreview) 1f else 0f) }
    val bar1Scale = remember(settledForPreview) { Animatable(if (settledForPreview) 1f else 0f) }
    val bar2Scale = remember(settledForPreview) { Animatable(if (settledForPreview) 1f else 0f) }
    val bar3Scale = remember(settledForPreview) { Animatable(if (settledForPreview) 1f else 0f) }
    val wordmarkAlpha = remember(settledForPreview) { Animatable(if (settledForPreview) 1f else 0f) }
    val wordmarkOffsetY = remember(settledForPreview) { Animatable(if (settledForPreview) 0f else 18f) }
    val taglineAlpha = remember(settledForPreview) { Animatable(if (settledForPreview) 1f else 0f) }

    LaunchedEffect(settledForPreview) {
        if (settledForPreview) return@LaunchedEffect
        coroutineScope {
            launch {
                badgeScale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                )
            }
            launch {
                pulseProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 720, easing = FastOutSlowInEasing),
                )
            }
            launch {
                delay(70L)
                arcProgress.animateTo(
                    targetValue = 1f,
                    animationSpec = tween(durationMillis = 440, easing = FastOutSlowInEasing),
                )
            }
            launch {
                delay(150L)
                bar1Scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
            launch {
                delay(240L)
                bar2Scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
            launch {
                delay(330L)
                bar3Scale.animateTo(
                    targetValue = 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                )
            }
            launch {
                delay(260L)
                wordmarkAlpha.animateTo(1f, animationSpec = tween(durationMillis = 320))
            }
            launch {
                delay(260L)
                wordmarkOffsetY.animateTo(
                    targetValue = 0f,
                    animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing),
                )
            }
            launch {
                delay(400L)
                taglineAlpha.animateTo(1f, animationSpec = tween(durationMillis = 320))
            }
        }
    }

    val splashBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to semantic.mintBackdropTop,
            0.48f to MaterialTheme.colorScheme.background,
            1.0f to MaterialTheme.colorScheme.background,
        ),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(splashBrush),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier.size(136.dp),
                contentAlignment = Alignment.Center,
            ) {
                val pulse = pulseProgress.value
                if (!settledForPreview && pulse < 0.99f) {
                    val ringAlpha = ((1f - pulse) * 0.42f).coerceIn(0f, 1f)
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val radius = size.minDimension * (0.30f + 0.19f * pulse)
                        drawCircle(
                            color = semantic.accentLime.copy(alpha = ringAlpha),
                            radius = radius,
                            style = Stroke(width = 2.5.dp.toPx()),
                        )
                    }
                }
                CallyLauncherPreviewBadge(
                    size = 82.dp,
                    arcSweepFraction = arcProgress.value,
                    bar1Scale = bar1Scale.value,
                    bar2Scale = bar2Scale.value,
                    bar3Scale = bar3Scale.value,
                    modifier = Modifier.graphicsLayer {
                        scaleX = badgeScale.value
                        scaleY = badgeScale.value
                    },
                )
            }

            Text(
                text = "CALLY",
                style = MaterialTheme.typography.headlineMedium.copy(
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 2.6.sp,
                ),
                color = MaterialTheme.colorScheme.onBackground,
                modifier = Modifier.graphicsLayer {
                    alpha = wordmarkAlpha.value
                    translationY = wordmarkOffsetY.value
                },
            )
            Text(
                text = "Your calls. Your patterns. Your insights.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.graphicsLayer {
                    alpha = taglineAlpha.value
                },
            )
        }
    }
}

@Composable
fun PermissionBannerCard(
    permissionState: CallLogPermissionState,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    isPotentiallySideloadRestricted: Boolean = false,
    modifier: Modifier = Modifier,
) {
    if (permissionState == CallLogPermissionState.GRANTED) return

    val semantic = LocalSemanticCallColors.current
    val (title, body, primaryActionLabel, primaryAction) = when (permissionState) {
        CallLogPermissionState.NOT_REQUESTED ->
            Quad(
                "Call log sync is ready",
                "Allow Call logs access so CALLY can analyze your cellular call history locally.",
                "Allow",
                onRequestPermission,
            )

        CallLogPermissionState.DENIED_CAN_RETRY ->
            Quad(
                "Call log access paused",
                "Call history sync requires READ_CALL_LOG. Archived records remain safe on-device.",
                "Enable",
                onRequestPermission,
            )

        CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED ->
            Quad(
                "Enable call log in Settings",
                if (isPotentiallySideloadRestricted) {
                    "For sideloaded Android 13+ installs, open App Settings → ⋮ → Allow restricted settings, then allow Call logs."
                } else {
                    "Open App Settings → Permissions → Call logs to resume local call-log synchronization."
                },
                "Settings",
                onOpenAppSettings,
            )

        CallLogPermissionState.GRANTED -> Quad("", "", "", {})
    }

    CompactNoticeStrip(
        title = title,
        body = body,
        dotColor = semantic.rejected,
        primaryLabel = primaryActionLabel,
        onPrimaryAction = primaryAction,
        secondaryLabel = if (permissionState == CallLogPermissionState.DENIED_CAN_RETRY) "Settings" else null,
        onSecondaryAction = if (permissionState == CallLogPermissionState.DENIED_CAN_RETRY) onOpenAppSettings else null,
        modifier = modifier,
    )
}

@Composable
fun CompactContactsPermissionNotice(
    contactsPermissionState: CallLogPermissionState,
    onRequestContactsPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (contactsPermissionState == CallLogPermissionState.GRANTED) return

    val isBlocked = contactsPermissionState == CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED
    CompactNoticeStrip(
        title = if (isBlocked) "Contacts access disabled" else "Unify multi-number contacts",
        body = if (isBlocked) {
            "Enable Contacts in App Settings to resolve names across mobile, work, and home numbers."
        } else {
            "Allow Contacts permission to combine multiple numbers under one person. Call history stays active either way."
        },
        dotColor = MaterialTheme.colorScheme.primary,
        primaryLabel = if (isBlocked) "Settings" else "Allow",
        onPrimaryAction = if (isBlocked) onOpenAppSettings else onRequestContactsPermission,
        secondaryLabel = if (contactsPermissionState == CallLogPermissionState.DENIED_CAN_RETRY) "Settings" else null,
        onSecondaryAction = if (contactsPermissionState == CallLogPermissionState.DENIED_CAN_RETRY) onOpenAppSettings else null,
        modifier = modifier,
    )
}

@Composable
private fun CompactNoticeStrip(
    title: String,
    body: String,
    dotColor: Color,
    primaryLabel: String,
    onPrimaryAction: () -> Unit,
    secondaryLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        shadowElevation = if (isLight) 0.75.dp else 0.dp,
        border = BorderStroke(
            0.75.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isLight) 0.65f else 0.30f),
        ),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CallScopeSpacing.md, vertical = CallScopeSpacing.md),
            horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(dotColor),
            )
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                )
                Text(
                    text = body,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Surface(
                    onClick = onPrimaryAction,
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.primaryContainer,
                ) {
                    Text(
                        text = primaryLabel,
                        style = MaterialTheme.typography.labelLarge,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                    )
                }
                if (secondaryLabel != null && onSecondaryAction != null) {
                    TextButton(
                        onClick = onSecondaryAction,
                        modifier = Modifier.height(28.dp),
                    ) {
                        Text(
                            text = secondaryLabel,
                            style = MaterialTheme.typography.labelSmall,
                        )
                    }
                }
            }
        }
    }
}

private data class Quad<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D,
)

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

    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    if (onClick != null) {
        Surface(
            modifier = modifier.fillMaxWidth(),
            onClick = onClick,
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = if (isLight) 0.75.dp else 0.dp,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isLight) 0.50f else 0.22f)),
            content = cardContent,
        )
    } else {
        Surface(
            modifier = modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.large,
            color = MaterialTheme.colorScheme.surface,
            shadowElevation = if (isLight) 0.75.dp else 0.dp,
            border = BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isLight) 0.50f else 0.22f)),
            content = cardContent,
        )
    }
}

private val DefaultCallDateFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("MMM d, HH:mm").withZone(ZoneId.systemDefault())
