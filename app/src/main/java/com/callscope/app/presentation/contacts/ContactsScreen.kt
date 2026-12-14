package com.callscope.app.presentation.contacts

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.contacts.ContactProfileSummary
import com.callscope.app.domain.contacts.ContactSortOption
import com.callscope.app.presentation.components.CallRecordRowCard
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.EmptyStateCard
import com.callscope.app.presentation.components.ErrorStateCard
import com.callscope.app.presentation.components.StatMetricTile
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors

@Composable
fun ContactsScreen(
    uiState: CallArchiveUiState,
    onQueryChange: (String) -> Unit,
    onSelectSort: (ContactSortOption) -> Unit,
    onSelectProfile: (String?) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onRefreshContacts: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val selected = uiState.selectedContactProfile

    BackHandler(enabled = selected != null) {
        onSelectProfile(null)
    }

    if (selected != null) {
        ContactDetailView(
            profile = selected,
            maskNumbers = uiState.maskNumbers,
            onBack = { onSelectProfile(null) },
            modifier = modifier,
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(CallScopeSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
    ) {
        if (!uiState.contactsPermissionGranted) {
            item(key = "contacts_permission_card") {
                CallScopeCard {
                    Text(
                        text = "Associate multiple phone numbers per contact",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Grant READ_CONTACTS so CallScope can resolve current contact names and combine mobile, work, and home numbers under one profile. Denied access never breaks call history.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    Button(onClick = onRequestContactsPermission) {
                        Text("Grant Contacts Access")
                    }
                }
            }
        } else {
            item(key = "contacts_directory_bar") {
                CallScopeCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Contacts Linked",
                                style = MaterialTheme.typography.titleSmall,
                            )
                            Text(
                                text = "${uiState.contactDirectory.namesByLookupKey.size} contacts across ${uiState.contactDirectory.lookupKeyByNumberKey.size} phone numbers",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        OutlinedButton(
                            onClick = onRefreshContacts,
                            enabled = !uiState.isRefreshingContacts,
                        ) {
                            Text("Refresh")
                        }
                    }
                    if (uiState.isRefreshingContacts) {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }

        uiState.contactsErrorMessage?.let { msg ->
            item(key = "contacts_error") {
                ErrorStateCard(
                    title = "Contacts lookup error",
                    message = msg,
                    onRetry = onRefreshContacts,
                )
            }
        }

        if (uiState.totalArchivedCount == 0) {
            item(key = "contacts_empty") {
                EmptyStateCard(
                    title = "No archived calls yet",
                    message = "Once call records are archived, contacts and per-person statistics will appear here.",
                )
            }
        } else {
            item(key = "contacts_search") {
                OutlinedTextField(
                    value = uiState.contactsQuery,
                    onValueChange = onQueryChange,
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    placeholder = { Text("Search contacts or numbers") },
                    trailingIcon = {
                        if (uiState.contactsQuery.isNotEmpty()) {
                            TextButton(onClick = { onQueryChange("") }) {
                                Text("Clear")
                            }
                        }
                    },
                )
            }

            item(key = "contacts_sort") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    ContactSortOption.entries.forEach { option ->
                        FilterChip(
                            selected = uiState.contactsSortOption == option,
                            onClick = { onSelectSort(option) },
                            label = { Text(option.label) },
                        )
                    }
                }
            }

            if (uiState.contactProfiles.isEmpty()) {
                item(key = "contacts_no_match") {
                    EmptyStateCard(
                        title = "No matching contacts",
                        message = "Try a different contact name or phone number.",
                        actionLabel = "Clear Search",
                        onAction = { onQueryChange("") },
                    )
                }
            } else {
                items(
                    items = uiState.contactProfiles,
                    key = { profile -> profile.contactKey },
                ) { profile ->
                    ContactSummaryRow(
                        profile = profile,
                        onClick = { onSelectProfile(profile.contactKey) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ContactSummaryRow(
    profile: ContactProfileSummary,
    onClick: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        onClick = onClick,
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(CallScopeSpacing.lg),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = profile.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    modifier = Modifier.weight(1f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    text = DurationFormatter.formatSeconds(profile.totalDurationSeconds),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                )
            }
            val numbersSummary = if (profile.associatedNumbersDisplay.size > 1) {
                "${profile.associatedNumbersDisplay.size} numbers (${profile.associatedNumbersDisplay.first()})"
            } else {
                profile.associatedNumbersDisplay.firstOrNull() ?: "Unknown / Withheld"
            }
            Text(
                text = "$numbersSummary • ${profile.totalCalls} call(s) (${profile.completedCalls} completed)",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun ContactDetailView(
    profile: ContactProfileSummary,
    maskNumbers: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticCallColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(CallScopeSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        item(key = "detail_header") {
            CallScopeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Text(
                            text = profile.associatedNumbersDisplay.joinToString(", "),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    TextButton(onClick = onBack) {
                        Text("All Contacts")
                    }
                }
            }
        }

        item(key = "detail_stats") {
            CallScopeCard {
                Text(
                    text = "Contact Statistics",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    StatMetricTile(
                        label = "Total Calls",
                        value = profile.totalCalls.toString(),
                        supportingText = "${profile.completedCalls} completed",
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricTile(
                        label = "Talk Time",
                        value = DurationFormatter.formatSeconds(profile.totalDurationSeconds),
                        supportingText = "Avg ${DurationFormatter.formatSeconds(profile.averageCompletedDurationSeconds)}",
                        accentColor = semanticColors.incoming,
                        modifier = Modifier.weight(1f),
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    StatMetricTile(
                        label = "Longest Call",
                        value = DurationFormatter.formatSeconds(profile.longestCallSeconds),
                        accentColor = semanticColors.outgoing,
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricTile(
                        label = "In / Out / Missed",
                        value = "${profile.incomingCount} / ${profile.outgoingCompletedCount} / ${profile.missedCount}",
                        supportingText = if (profile.outgoingAttemptedCount > 0) "${profile.outgoingAttemptedCount} unanswered out" else null,
                        accentColor = semanticColors.missed,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item(key = "detail_calls_header") {
            Text(
                text = "Call Timeline (${profile.calls.size})",
                style = MaterialTheme.typography.titleMedium,
            )
        }

        items(
            items = profile.calls,
            key = { call -> call.id },
        ) { call ->
            CallRecordRowCard(
                record = call,
                maskNumbers = maskNumbers,
            )
        }
    }
}
