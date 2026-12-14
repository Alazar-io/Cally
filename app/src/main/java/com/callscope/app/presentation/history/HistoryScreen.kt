package com.callscope.app.presentation.history

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.callscope.app.core.permissions.CallLogPermissionState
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

            else -> {
                item(key = "history_count_header") {
                    Text(
                        text = "Showing latest ${uiState.archivedRecords.size} of ${uiState.totalArchivedCount} archived calls",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                items(
                    items = uiState.archivedRecords,
                    key = { record -> record.id },
                ) { record ->
                    CallRecordRowCard(
                        record = record,
                        maskNumbers = uiState.maskNumbers,
                    )
                }
            }
        }
    }
}
