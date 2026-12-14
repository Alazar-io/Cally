package com.callscope.app.presentation.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.history.HistoryCallTypeFilter
import com.callscope.app.domain.history.HistoryDateFilter
import com.callscope.app.domain.model.ArchivedCallRecord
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

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = CallScopeSpacing.lg, vertical = CallScopeSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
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
            item(key = "search_box") {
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
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        unfocusedBorderColor = androidx.compose.ui.graphics.Color.Transparent,
                    ),
                    placeholder = { Text("Search name or phone number") },
                    trailingIcon = {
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
                    },
                )
            }

            item(key = "date_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    HistoryDateFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = uiState.historyDateFilter == filter,
                            onClick = { onSelectDateFilter(filter) },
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

            item(key = "type_filters") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    HistoryCallTypeFilter.entries.forEach { filter ->
                        FilterChip(
                            selected = uiState.historyTypeFilter == filter,
                            onClick = { onSelectTypeFilter(filter) },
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

            if (uiState.simInventory.hasReliableMultiSim) {
                item(key = "sim_filters") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                    ) {
                        FilterChip(
                            selected = uiState.historySimFilterAccountId == null,
                            onClick = { onSelectSimFilter(null) },
                            label = { Text("All SIMs") },
                            border = null,
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = MaterialTheme.colorScheme.surface,
                                labelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                                selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            ),
                        )
                        uiState.simInventory.accounts.forEach { account ->
                            FilterChip(
                                selected = uiState.historySimFilterAccountId == account.accountId,
                                onClick = { onSelectSimFilter(account.accountId) },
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
                        message = "No archived calls are stored in CALLY yet.",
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
                            onQueryChange("")
                            onSelectDateFilter(HistoryDateFilter.ALL_TIME)
                            onSelectTypeFilter(HistoryCallTypeFilter.ALL)
                            onSelectSimFilter(null)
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
}
