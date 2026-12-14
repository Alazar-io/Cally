package com.callscope.app.presentation.contacts

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.EmptyStateCard
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing

@Composable
fun ContactsScreen(
    uiState: CallArchiveUiState,
    modifier: Modifier = Modifier,
) {
    val cachedNamesCount = uiState.archivedRecords
        .mapNotNull { it.cachedName?.trim()?.takeIf(String::isNotEmpty) }
        .distinct()
        .size

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(CallScopeSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        item(key = "contacts_intro") {
            CallScopeCard {
                Text(
                    text = "Contacts Explorer",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Contact aggregation across multiple phone numbers (with explicit READ_CONTACTS permission) is scheduled for Milestone 5.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = "Distinct cached contact names in recent 50 calls: $cachedNamesCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
        }

        if (uiState.totalArchivedCount == 0) {
            item(key = "contacts_empty") {
                EmptyStateCard(
                    title = "No archived calls yet",
                    message = "Once call records are archived, contacts and per-person breakdowns will appear here.",
                )
            }
        }
    }
}
