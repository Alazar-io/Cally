package com.callscope.app.presentation.history

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.callscope.app.core.permissions.CallLogPermissionState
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
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(CallScopeSpacing.lg),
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
                    value = uiState.historyQuery,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search name or phone number") },
                    trailingIcon = {
                        if (uiState.historyQuery.isNotEmpty()) {
                            TextButton(onClick = { onQueryChange("") }) {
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
                        )
                        uiState.simInventory.accounts.forEach { account ->
                            FilterChip(
                                selected = uiState.historySimFilterAccountId == account.accountId,
                                onClick = { onSelectSimFilter(account.accountId) },
                                label = { Text("${account.label} (${account.callCount})") },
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
                        message = "No archived calls are stored yet.",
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
                    Text(
                        text = "Showing ${uiState.filteredHistoryRecords.size} of ${uiState.totalArchivedCount} archived calls",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(
                    items = uiState.filteredHistoryRecords,
                    key = { record -> record.id },
                ) { record ->
                    CallRecordRowCard(
                        record = record,
                        maskNumbers = uiState.maskNumbers,
                        simLabel = record.phoneAccountId?.let { uiState.simInventory.labelsByAccountId[it] },
                        onClick = { onRecordClick(record) },
                    )
                }
            }
        }
    }
}
