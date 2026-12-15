package com.callscope.app.presentation.history

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.callscope.app.R
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.history.HistoryCallTypeFilter
import com.callscope.app.domain.history.HistoryDateFilter
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.domain.sim.SimInventory
import com.callscope.app.presentation.components.CallRecordRowCard
import com.callscope.app.presentation.components.EmptyStateCard
import com.callscope.app.presentation.components.ErrorStateCard
import com.callscope.app.presentation.components.LoadingStateCard
import com.callscope.app.presentation.components.PermissionBannerCard
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

private val TimeOnlyFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("HH:mm", Locale.US).withZone(ZoneId.systemDefault())
private val SameYearDateHeaderFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d", Locale.US)
private val OtherYearDateHeaderFormatter: DateTimeFormatter =
    DateTimeFormatter.ofPattern("EEE, MMM d, yyyy", Locale.US)

private data class HistoryDayGroup(
    val date: LocalDate,
    val label: String,
    val records: List<ArchivedCallRecord>,
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HistoryScreen(
    uiState: CallArchiveUiState,
    onQueryChange: (String) -> Unit,
    onSelectDateFilter: (HistoryDateFilter) -> Unit,
    onSelectTypeFilter: (HistoryCallTypeFilter) -> Unit,
    onSelectSimFilter: (String?) -> Unit,
    onRecordClick: (ArchivedCallRecord) -> Unit,
    onRequestPermission: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSyncNow: () -> Unit,
    initialFilterSheetOpen: Boolean = false,
    topPadding: Dp = CallScopeSpacing.md,
    modifier: Modifier = Modifier,
) {
    val zoneId = remember { ZoneId.systemDefault() }
    val groupedByDay = remember(uiState.filteredHistoryRecords) {
        val today = LocalDate.now(zoneId)
        val yesterday = today.minusDays(1)
        uiState.filteredHistoryRecords
            .groupBy { record ->
                Instant.ofEpochMilli(record.dateEpochMs).atZone(zoneId).toLocalDate()
            }
            .entries
            .sortedByDescending { it.key }
            .map { (date, list) ->
                val label = when (date) {
                    today -> "Today"
                    yesterday -> "Yesterday"
                    else -> if (date.year == today.year) {
                        SameYearDateHeaderFormatter.format(date)
                    } else {
                        OtherYearDateHeaderFormatter.format(date)
                    }
                }
                HistoryDayGroup(date = date, label = label, records = list)
            }
    }

    val filteredTotalDuration = remember(uiState.filteredHistoryRecords) {
        uiState.filteredHistoryRecords.sumOf { it.durationSeconds }
    }

    var localHistoryQuery by rememberSaveable { mutableStateOf(uiState.historyQuery) }
    LaunchedEffect(uiState.historyQuery) {
        if (uiState.historyQuery.isEmpty() && localHistoryQuery.isNotEmpty()) {
            localHistoryQuery = ""
        }
    }

    var filterSheetOpen by remember { mutableStateOf(initialFilterSheetOpen) }

    val activeFilterCount = remember(
        uiState.historyDateFilter,
        uiState.historyTypeFilter,
        uiState.historySimFilterAccountId,
    ) {
        var count = 0
        if (uiState.historyDateFilter != HistoryDateFilter.ALL_TIME) count++
        if (uiState.historyTypeFilter != HistoryCallTypeFilter.ALL) count++
        if (uiState.historySimFilterAccountId != null) count++
        count
    }

    val clearAllFilters: () -> Unit = {
        onSelectDateFilter(HistoryDateFilter.ALL_TIME)
        onSelectTypeFilter(HistoryCallTypeFilter.ALL)
        onSelectSimFilter(null)
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = CallScopeSpacing.lg,
            end = CallScopeSpacing.lg,
            top = topPadding,
            bottom = 104.dp,
        ),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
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

        uiState.errorMessage?.let { message ->
            item(key = "error_banner") {
                ErrorStateCard(
                    title = "Synchronization issue",
                    message = message,
                    onRetry = onSyncNow,
                )
            }
        }

        if (uiState.archivedRecords.isNotEmpty()) {
            item(key = "search_and_compact_filters") {
                val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
                Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                    OutlinedTextField(
                        value = localHistoryQuery,
                        onValueChange = { updated ->
                            localHistoryQuery = updated
                            onQueryChange(updated)
                        },
                        modifier = Modifier.fillMaxWidth(),
                        singleLine = true,
                        shape = MaterialTheme.shapes.large,
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedContainerColor = MaterialTheme.colorScheme.surface,
                            unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                            focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.50f),
                            unfocusedBorderColor = MaterialTheme.colorScheme.outlineVariant.copy(
                                alpha = if (isLight) 0.55f else 0.15f,
                            ),
                        ),
                        placeholder = { Text("Search name or phone number") },
                        trailingIcon = {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                if (localHistoryQuery.isNotEmpty()) {
                                    TextButton(
                                        onClick = {
                                            localHistoryQuery = ""
                                            onQueryChange("")
                                        },
                                    ) {
                                        Text("Clear")
                                    }
                                }
                                IconButton(onClick = { filterSheetOpen = true }) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_filter),
                                        contentDescription = "Open history filters",
                                        tint = if (activeFilterCount > 0) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                    )
                                }
                            }
                        },
                    )

                    // Single compact horizontal filter strip prioritizing the call timeline below
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Surface(
                            onClick = { filterSheetOpen = true },
                            shape = MaterialTheme.shapes.small,
                            color = if (activeFilterCount > 0) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surface
                            },
                            border = if (activeFilterCount == 0 && isLight) {
                                BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.65f))
                            } else {
                                null
                            },
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_filter),
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp),
                                    tint = if (activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                )
                                Text(
                                    text = if (activeFilterCount > 0) "Filters • $activeFilterCount" else "Filters",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (activeFilterCount > 0) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurface
                                    },
                                )
                            }
                        }

                        if (uiState.historyDateFilter != HistoryDateFilter.ALL_TIME) {
                            ActiveFilterChip(
                                label = "${uiState.historyDateFilter.label} ×",
                                onClick = { onSelectDateFilter(HistoryDateFilter.ALL_TIME) },
                            )
                        }

                        if (uiState.historyTypeFilter != HistoryCallTypeFilter.ALL) {
                            ActiveFilterChip(
                                label = "${uiState.historyTypeFilter.label} ×",
                                onClick = { onSelectTypeFilter(HistoryCallTypeFilter.ALL) },
                            )
                        }

                        if (uiState.historySimFilterAccountId != null) {
                            val simName = uiState.simInventory.labelsByAccountId[uiState.historySimFilterAccountId]
                                ?: "SIM"
                            ActiveFilterChip(
                                label = "$simName ×",
                                onClick = { onSelectSimFilter(null) },
                            )
                        }

                        if (activeFilterCount > 0) {
                            Surface(
                                onClick = clearAllFilters,
                                shape = MaterialTheme.shapes.small,
                                color = Color.Transparent,
                            ) {
                                Text(
                                    text = "Clear all",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 7.dp),
                                )
                            }
                        }

                        // Compact 1-tap quick pills on the same single row when inactive
                        if (uiState.historyDateFilter == HistoryDateFilter.ALL_TIME) {
                            QuickPresetChip(
                                label = HistoryDateFilter.TODAY.label,
                                onClick = { onSelectDateFilter(HistoryDateFilter.TODAY) },
                            )
                            QuickPresetChip(
                                label = HistoryDateFilter.LAST_7_DAYS.label,
                                onClick = { onSelectDateFilter(HistoryDateFilter.LAST_7_DAYS) },
                            )
                        }

                        if (uiState.historyTypeFilter == HistoryCallTypeFilter.ALL) {
                            QuickPresetChip(
                                label = HistoryCallTypeFilter.INCOMING.label,
                                onClick = { onSelectTypeFilter(HistoryCallTypeFilter.INCOMING) },
                            )
                            QuickPresetChip(
                                label = HistoryCallTypeFilter.MISSED.label,
                                onClick = { onSelectTypeFilter(HistoryCallTypeFilter.MISSED) },
                            )
                        }
                    }
                }
            }
        }

        when {
            uiState.isSyncing && uiState.archivedRecords.isEmpty() -> {
                item(key = "loading_history") {
                    LoadingStateCard(message = "Loading call timeline…")
                }
            }

            uiState.archivedRecords.isEmpty() -> {
                item(key = "empty_history") {
                    EmptyStateCard(
                        title = "Call history is empty",
                        message = if (uiState.permissionState == CallLogPermissionState.GRANTED) {
                            "No archived calls are stored in CALLY yet."
                        } else {
                            "Enable call log access above to populate your local call timeline."
                        },
                        actionLabel = if (uiState.permissionState == CallLogPermissionState.GRANTED) "Sync Now" else null,
                        onAction = if (uiState.permissionState == CallLogPermissionState.GRANTED) onSyncNow else null,
                    )
                }
            }

            uiState.filteredHistoryRecords.isEmpty() -> {
                item(key = "empty_filtered") {
                    EmptyStateCard(
                        title = "No matching calls",
                        message = "No archived calls match your current search or filters.",
                        actionLabel = "Clear Filters",
                        onAction = {
                            localHistoryQuery = ""
                            onQueryChange("")
                            clearAllFilters()
                        },
                    )
                }
            }

            else -> {
                item(key = "history_count_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 2.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = "Showing ${uiState.filteredHistoryRecords.size} of ${uiState.totalArchivedCount} calls",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Text(
                            text = DurationFormatter.formatSeconds(filteredTotalDuration),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                    }
                }

                groupedByDay.forEach { dayGroup ->
                    item(key = "day_header_${dayGroup.date}") {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = CallScopeSpacing.sm, bottom = 2.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = dayGroup.label,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onBackground,
                            )
                            Text(
                                text = "${dayGroup.records.size} ${if (dayGroup.records.size == 1) "call" else "calls"}",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }

                    items(
                        items = dayGroup.records,
                        key = { record -> record.id },
                    ) { record ->
                        CallRecordRowCard(
                            record = record,
                            maskNumbers = uiState.maskNumbers,
                            dateFormatter = TimeOnlyFormatter,
                            simLabel = record.phoneAccountId?.let { uiState.simInventory.labelsByAccountId[it] },
                            onClick = { onRecordClick(record) },
                        )
                    }
                }
            }
        }
    }

    if (filterSheetOpen) {
        val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
        ModalBottomSheet(
            onDismissRequest = { filterSheetOpen = false },
            sheetState = sheetState,
            containerColor = MaterialTheme.colorScheme.background,
        ) {
            HistoryFilterSheetContent(
                initialDateFilter = uiState.historyDateFilter,
                initialTypeFilter = uiState.historyTypeFilter,
                initialSimAccountId = uiState.historySimFilterAccountId,
                simInventory = uiState.simInventory,
                onApply = { date, type, sim ->
                    onSelectDateFilter(date)
                    onSelectTypeFilter(type)
                    onSelectSimFilter(sim)
                    filterSheetOpen = false
                },
                onClearAll = {
                    clearAllFilters()
                    filterSheetOpen = false
                },
            )
        }
    }
}

@Composable
private fun ActiveFilterChip(
    label: String,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.primary,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimary,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
        )
    }
}

@Composable
private fun QuickPresetChip(
    label: String,
    onClick: () -> Unit,
) {
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f
    Surface(
        onClick = onClick,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surface,
        border = if (isLight) {
            BorderStroke(0.75.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.55f))
        } else {
            null
        },
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 11.dp, vertical = 7.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun HistoryFilterSheetContent(
    initialDateFilter: HistoryDateFilter,
    initialTypeFilter: HistoryCallTypeFilter,
    initialSimAccountId: String?,
    simInventory: SimInventory,
    onApply: (HistoryDateFilter, HistoryCallTypeFilter, String?) -> Unit,
    onClearAll: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var draftDate by remember(initialDateFilter) { mutableStateOf(initialDateFilter) }
    var draftType by remember(initialTypeFilter) { mutableStateOf(initialTypeFilter) }
    var draftSim by remember(initialSimAccountId) { mutableStateOf(initialSimAccountId) }

    val draftActiveCount = remember(draftDate, draftType, draftSim) {
        var c = 0
        if (draftDate != HistoryDateFilter.ALL_TIME) c++
        if (draftType != HistoryCallTypeFilter.ALL) c++
        if (draftSim != null) c++
        c
    }

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(
                start = CallScopeSpacing.lg,
                end = CallScopeSpacing.lg,
                top = CallScopeSpacing.xs,
                bottom = CallScopeSpacing.xl,
            ),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.lg),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column {
                Text(
                    text = "Filter Call History",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                )
                Text(
                    text = if (draftActiveCount == 0) "Showing all archived calls" else "$draftActiveCount filter(s) selected",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            TextButton(
                onClick = {
                    draftDate = HistoryDateFilter.ALL_TIME
                    draftType = HistoryCallTypeFilter.ALL
                    draftSim = null
                },
            ) {
                Text("Reset")
            }
        }

        Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
            Text(
                text = "Date Range",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.xs),
            ) {
                HistoryDateFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = draftDate == filter,
                        onClick = { draftDate = filter },
                        label = { Text(filter.label) },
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

        Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
            Text(
                text = "Call Type",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.xs),
            ) {
                HistoryCallTypeFilter.entries.forEach { filter ->
                    FilterChip(
                        selected = draftType == filter,
                        onClick = { draftType = filter },
                        label = { Text(filter.label) },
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

        if (simInventory.hasReliableMultiSim) {
            Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                Text(
                    text = "SIM Card",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                    verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.xs),
                ) {
                    FilterChip(
                        selected = draftSim == null,
                        onClick = { draftSim = null },
                        label = { Text("All SIMs") },
                        border = null,
                        colors = FilterChipDefaults.filterChipColors(
                            containerColor = MaterialTheme.colorScheme.surface,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                        ),
                    )
                    simInventory.accounts.forEach { account ->
                        FilterChip(
                            selected = draftSim == account.accountId,
                            onClick = { draftSim = account.accountId },
                            label = { Text("${account.label} (${account.callCount})") },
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

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
        ) {
            OutlinedButton(
                onClick = onClearAll,
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text("Clear All")
            }
            Button(
                onClick = { onApply(draftDate, draftType, draftSim) },
                modifier = Modifier.weight(1f),
                shape = MaterialTheme.shapes.medium,
            ) {
                Text("Apply Filters")
            }
        }
    }
}
