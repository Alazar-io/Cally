package com.callscope.app.presentation.overview

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.R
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
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    val analytics = uiState.analytics
    val recentPreview = uiState.archivedRecords.take(5)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = CallScopeSpacing.lg,
            end = CallScopeSpacing.lg,
            top = CallScopeSpacing.sm,
            bottom = 104.dp,
        ),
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
                        val selected = uiState.selectedPeriod == period
                        FilterChip(
                            selected = selected,
                            onClick = { onSelectPeriod(period) },
                            label = { Text(period.label) },
                            border = if (!selected && isLight) {
                                BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
                            } else {
                                null
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = if (isLight) {
                                    semanticColors.heroContainer
                                } else {
                                    MaterialTheme.colorScheme.primaryContainer
                                },
                                selectedLabelColor = if (isLight) {
                                    semanticColors.accentLime
                                } else {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                },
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

                // Dribbble-inspired Deep Forest-Teal Hero Card with Lime delta badge + 4 Frosted Inner Tiles
                item(key = "overview_hero") {
                    val heroBrush = Brush.linearGradient(
                        colors = listOf(
                            semanticColors.heroGradientStart,
                            semanticColors.heroGradientEnd,
                        ),
                    )
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(28.dp),
                        color = Color.Transparent,
                        shadowElevation = if (isLight) 6.dp else 0.dp,
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .background(heroBrush),
                        ) {
                            Canvas(modifier = Modifier.matchParentSize()) {
                                val w = size.width
                                val h = size.height
                                val sweep = Path().apply {
                                    moveTo(w * 0.44f, 0f)
                                    lineTo(w, 0f)
                                    lineTo(w, h * 0.85f)
                                    cubicTo(w * 0.68f, h * 0.56f, w * 0.54f, h * 0.25f, w * 0.44f, 0f)
                                    close()
                                }
                                drawPath(
                                    path = sweep,
                                    color = Color.White.copy(alpha = 0.06f),
                                )
                            }

                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp, vertical = 22.dp),
                                horizontalAlignment = Alignment.CenterHorizontally,
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Text(
                                        text = "Talk Time • ${analytics.period.label}",
                                        style = MaterialTheme.typography.labelLarge,
                                        color = semanticColors.heroOnContainer.copy(alpha = 0.84f),
                                    )
                                    comparison?.durationDeltaPercent?.let { delta ->
                                        val sign = if (delta >= 0) "+" else ""
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = semanticColors.accentLime,
                                        ) {
                                            Text(
                                                text = "$sign$delta%",
                                                style = MaterialTheme.typography.labelSmall,
                                                fontWeight = FontWeight.Bold,
                                                color = semanticColors.onAccentLime,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                            )
                                        }
                                    }
                                }

                                Text(
                                    text = DurationFormatter.formatSeconds(breakdown.totalDurationSeconds),
                                    style = MaterialTheme.typography.displayLarge,
                                    color = semanticColors.heroOnContainer,
                                    textAlign = TextAlign.Center,
                                )

                                Text(
                                    text = "Avg ${DurationFormatter.formatSeconds(breakdown.averageCompletedDurationSeconds)}  •  Longest ${DurationFormatter.formatSeconds(breakdown.longestCallSeconds)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = semanticColors.heroOnContainer.copy(alpha = 0.76f),
                                )

                                // 4 Translucent Frosted Inner Stat Tiles (Calls, Incoming, Outgoing, Missed)
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    HeroFrostedTile(
                                        label = "Calls",
                                        value = breakdown.totalCalls.toString(),
                                        dotColor = semanticColors.accentLime,
                                        modifier = Modifier.weight(1f),
                                        onClick = onOpenHistory,
                                    )
                                    HeroFrostedTile(
                                        label = "Incoming",
                                        value = breakdown.incomingTotalCount.toString(),
                                        dotColor = if (isLight) Color(0xFF7BE0AD) else semanticColors.incoming,
                                        modifier = Modifier.weight(1f),
                                        onClick = onOpenHistory,
                                    )
                                    HeroFrostedTile(
                                        label = "Outgoing",
                                        value = breakdown.outgoingCompletedCount.toString(),
                                        dotColor = if (isLight) Color(0xFF78BFFF) else semanticColors.outgoing,
                                        modifier = Modifier.weight(1f),
                                        onClick = onOpenHistory,
                                    )
                                    HeroFrostedTile(
                                        label = "Missed",
                                        value = breakdown.missedCount.toString(),
                                        dotColor = if (isLight) Color(0xFFFFB07A) else semanticColors.missed,
                                        modifier = Modifier.weight(1f),
                                        onClick = onOpenHistory,
                                    )
                                }
                            }
                        }
                    }
                }

                // Dribbble "Quick Transfer"-inspired Frequent Contacts Strip + Insights Shortcut
                if (analytics.topContactsByCount.isNotEmpty()) {
                    item(key = "overview_frequent_contacts") {
                        CallScopeCard {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = "Frequent Contacts",
                                    style = MaterialTheme.typography.titleMedium,
                                )
                                Text(
                                    text = "${analytics.period.label} top people",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }

                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState())
                                    .padding(top = 4.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                // Left quick-action tile to Insights
                                Column(
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(6.dp),
                                    modifier = Modifier
                                        .clip(MaterialTheme.shapes.small)
                                        .clickable(onClick = onOpenInsights)
                                        .padding(horizontal = 4.dp, vertical = 2.dp),
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(46.dp)
                                            .clip(CircleShape)
                                            .background(
                                                if (isLight) semanticColors.accentLime else MaterialTheme.colorScheme.primaryContainer,
                                            ),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            painter = painterResource(R.drawable.ic_insights),
                                            contentDescription = "Open Insights",
                                            tint = if (isLight) semanticColors.onAccentLime else MaterialTheme.colorScheme.onPrimaryContainer,
                                            modifier = Modifier.size(20.dp),
                                        )
                                    }
                                    Text(
                                        text = "Insights",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface,
                                    )
                                }

                                analytics.topContactsByCount.take(6).forEach { metric ->
                                    val firstWord = metric.displayName.trim().substringBefore(" ")
                                    Column(
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                        verticalArrangement = Arrangement.spacedBy(6.dp),
                                        modifier = Modifier
                                            .width(56.dp)
                                            .clip(MaterialTheme.shapes.small)
                                            .clickable(enabled = onOpenContact != null) {
                                                onOpenContact?.invoke(metric.key)
                                            }
                                            .padding(vertical = 2.dp),
                                    ) {
                                        InitialsAvatar(
                                            displayName = metric.displayName,
                                            isResolvedContact = metric.hasContactName,
                                            size = 46.dp,
                                        )
                                        Text(
                                            text = firstWord,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurface,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Weekly Report with Dribbble Dark-Teal Chart Card & Lime Active Highlights
                if (uiState.weeklyReports.isNotEmpty()) {
                    item(key = "overview_weekly_header") {
                        CallySectionHeader(
                            title = "Weekly Analytics",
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

                item(key = "recent_header") {
                    CallySectionHeader(
                        title = "Recent Activity",
                        actionLabel = "See All",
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

@Composable
private fun HeroFrostedTile(
    label: String,
    value: String,
    dotColor: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Surface(
        onClick = onClick,
        modifier = modifier,
        shape = RoundedCornerShape(16.dp),
        color = Color.White.copy(alpha = 0.12f),
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.16f)),
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(3.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Box(
                    modifier = Modifier
                        .size(5.dp)
                        .clip(CircleShape)
                        .background(dotColor),
                )
                Text(
                    text = label,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontSize = androidx.compose.ui.unit.TextUnit(10.2f, androidx.compose.ui.unit.TextUnitType.Sp),
                        letterSpacing = androidx.compose.ui.unit.TextUnit(-0.2f, androidx.compose.ui.unit.TextUnitType.Sp),
                    ),
                    color = Color.White.copy(alpha = 0.86f),
                    maxLines = 1,
                    softWrap = false,
                )
            }
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = Color.White,
                maxLines = 1,
            )
        }
    }
}
