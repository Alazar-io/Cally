package com.callscope.app.presentation.insights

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
fun InsightsScreen(
    uiState: CallArchiveUiState,
    modifier: Modifier = Modifier,
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(CallScopeSpacing.lg),
        verticalArrangement = Arrangement.spacedBy(CallScopeSpacing.md),
    ) {
        item(key = "insights_intro") {
            CallScopeCard {
                Text(
                    text = "Calling Insights",
                    style = MaterialTheme.typography.titleMedium,
                )
                Text(
                    text = "Weekday/hour activity patterns, weekly and monthly trends, and period comparisons will be powered by Milestone 4's analytics engine over your ${uiState.totalArchivedCount} archived call(s).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        if (uiState.totalArchivedCount == 0) {
            item(key = "insights_empty") {
                EmptyStateCard(
                    title = "Waiting for archived records",
                    message = "Import your call history first so trends and activity distributions can be computed locally.",
                )
            }
        }
    }
}
