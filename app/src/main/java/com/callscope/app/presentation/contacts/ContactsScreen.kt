package com.callscope.app.presentation.contacts

import androidx.activity.compose.BackHandler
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
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.callscope.app.core.util.DurationFormatter
import com.callscope.app.domain.contacts.ContactProfileSummary
import com.callscope.app.domain.contacts.ContactSortOption
import com.callscope.app.presentation.components.CallRecordRowCard
import com.callscope.app.presentation.components.CallScopeCard
import com.callscope.app.presentation.components.CallySectionHeader
import com.callscope.app.presentation.components.EmptyStateCard
import com.callscope.app.presentation.components.ErrorStateCard
import com.callscope.app.presentation.components.InitialsAvatar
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

    // Local synchronous IME buffer so typing never lags/reverses during background list filtering
    var localSearchQuery by rememberSaveable { mutableStateOf(uiState.contactsQuery) }
    LaunchedEffect(uiState.contactsQuery) {
        if (uiState.contactsQuery.isEmpty() && localSearchQuery.isNotEmpty()) {
            localSearchQuery = ""
        }
    }

    BackHandler(enabled = selected != null) {
        onSelectProfile(null)
    }

    if (selected != null) {
        ContactDetailView(
            profile = selected,
            maskNumbers = uiState.maskNumbers,
            simLabelsByAccountId = uiState.simInventory.labelsByAccountId,
            onBack = { onSelectProfile(null) },
            modifier = modifier,
        )
        return
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = CallScopeSpacing.lg, vertical = CallScopeSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
    ) {
        if (!uiState.contactsPermissionGranted) {
            item(key = "contacts_permission_card") {
                CallScopeCard(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.65f)) {
                    Text(
                        text = "Unify multi-number contacts",
                        style = MaterialTheme.typography.titleMedium,
                    )
                    Text(
                        text = "Grant READ_CONTACTS so CALLY can combine mobile, work, and home numbers under one person. Call history remains fully usable without it.",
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
                                fontWeight = FontWeight.SemiBold,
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
                    message = "Once call records are archived, CALLY will show per-person statistics and grouped call timelines here.",
                )
            }
        } else {
            item(key = "contacts_search") {
                OutlinedTextField(
                    value = localSearchQuery,
                    onValueChange = { updated ->
                        localSearchQuery = updated
                        onQueryChange(updated)
                    },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true,
                    shape = MaterialTheme.shapes.large,
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedContainerColor = MaterialTheme.colorScheme.surface,
                        unfocusedContainerColor = MaterialTheme.colorScheme.surface,
                        focusedBorderColor = MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        unfocusedBorderColor = Color.Transparent,
                    ),
                    placeholder = { Text("Search contacts or numbers") },
                    trailingIcon = {
                        if (localSearchQuery.isNotEmpty()) {
                            TextButton(
                                onClick = {
                                    localSearchQuery = ""
                                    onQueryChange("")
                                },
                            ) {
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
                item(key = "contacts_count") {
                    Text(
                        text = "${uiState.contactProfiles.size} contact(s) & callers",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
        shape = MaterialTheme.shapes.large,
        color = MaterialTheme.colorScheme.surface,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = CallScopeSpacing.md, vertical = CallScopeSpacing.md),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
        ) {
            InitialsAvatar(
                displayName = profile.displayName,
                isResolvedContact = profile.isResolvedContact,
                size = 42.dp,
            )

            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = profile.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                val numbersSummary = if (profile.associatedNumbersDisplay.size > 1) {
                    "${profile.associatedNumbersDisplay.size} numbers • ${profile.associatedNumbersDisplay.first()}"
                } else {
                    profile.associatedNumbersDisplay.firstOrNull() ?: "Unknown / Withheld"
                }
                Text(
                    text = numbersSummary,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            Column(
                horizontalAlignment = Alignment.End,
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = DurationFormatter.formatSeconds(profile.totalDurationSeconds),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.primary,
                )
                Text(
                    text = "${profile.totalCalls} ${if (profile.totalCalls == 1) "call" else "calls"}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ContactDetailView(
    profile: ContactProfileSummary,
    maskNumbers: Boolean,
    simLabelsByAccountId: Map<String, String>,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val semanticColors = LocalSemanticCallColors.current

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = CallScopeSpacing.lg, vertical = CallScopeSpacing.md),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        item(key = "detail_header") {
            CallScopeCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    InitialsAvatar(
                        displayName = profile.displayName,
                        isResolvedContact = profile.isResolvedContact,
                        size = 52.dp,
                    )
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Text(
                            text = profile.displayName,
                            style = MaterialTheme.typography.headlineSmall,
                        )
                        Row(
                            modifier = Modifier.horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            profile.associatedNumbersDisplay.forEach { number ->
                                Surface(
                                    shape = MaterialTheme.shapes.extraSmall,
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                ) {
                                    Text(
                                        text = number,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                                    )
                                }
                            }
                        }
                    }
                    TextButton(onClick = onBack) {
                        Text("Back")
                    }
                }
            }
        }

        item(key = "detail_stats") {
            Column(verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(CallScopeSpacing.sm),
                ) {
                    StatMetricTile(
                        label = "Total Calls",
                        value = profile.totalCalls.toString(),
                        supportingText = "${profile.completedCalls} completed",
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricTile(
                        label = "Talk Time",
                        value = DurationFormatter.formatSeconds(profile.totalDurationSeconds),
                        supportingText = "Avg ${DurationFormatter.formatSeconds(profile.averageCompletedDurationSeconds)}",
                        accentColor = semanticColors.incoming,
                        containerColor = MaterialTheme.colorScheme.surface,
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
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.weight(1f),
                    )
                    StatMetricTile(
                        label = "In / Out / Missed",
                        value = "${profile.incomingCount} / ${profile.outgoingCompletedCount} / ${profile.missedCount}",
                        supportingText = if (profile.outgoingAttemptedCount > 0) "${profile.outgoingAttemptedCount} unans. out" else null,
                        accentColor = semanticColors.missed,
                        containerColor = MaterialTheme.colorScheme.surface,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
        }

        item(key = "detail_calls_header") {
            CallySectionHeader(
                title = "Call Timeline",
                subtitle = "${profile.calls.size} recorded interaction(s)",
            )
        }

        items(
            items = profile.calls,
            key = { call -> call.id },
        ) { call ->
            CallRecordRowCard(
                record = call,
                maskNumbers = maskNumbers,
                simLabel = call.phoneAccountId?.let { simLabelsByAccountId[it] },
            )
        }
    }
}
