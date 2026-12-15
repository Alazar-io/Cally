package com.callscope.app.presentation.calls

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.callscope.app.domain.contacts.ContactSortOption
import com.callscope.app.domain.history.HistoryCallTypeFilter
import com.callscope.app.domain.history.HistoryDateFilter
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.presentation.contacts.ContactsScreen
import com.callscope.app.presentation.history.HistoryScreen
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors

enum class CallsSubTab(val label: String) {
    TIMELINE("Timeline"),
    PEOPLE("People"),
}

@Composable
fun CallsScreen(
    uiState: CallArchiveUiState,
    selectedSubTab: CallsSubTab,
    onSelectSubTab: (CallsSubTab) -> Unit,
    onHistoryQueryChange: (String) -> Unit,
    onSelectHistoryDateFilter: (HistoryDateFilter) -> Unit,
    onSelectHistoryTypeFilter: (HistoryCallTypeFilter) -> Unit,
    onSelectHistorySimFilter: (String?) -> Unit,
    onOpenContactForRecord: (ArchivedCallRecord) -> Unit,
    onRequestPermission: () -> Unit,
    onSyncNow: () -> Unit,
    onContactsQueryChange: (String) -> Unit,
    onSelectContactsSortOption: (ContactSortOption) -> Unit,
    onSelectContactProfile: (String?) -> Unit,
    onRequestContactsPermission: () -> Unit,
    onRefreshContacts: () -> Unit,
    onOpenAppSettings: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val isInContactDetail = selectedSubTab == CallsSubTab.PEOPLE && uiState.selectedContactProfile != null

    Column(modifier = modifier.fillMaxSize()) {
        if (!isInContactDetail) {
            CallsSegmentedSwitcher(
                selectedSubTab = selectedSubTab,
                onSelectSubTab = { target ->
                    if (target == CallsSubTab.PEOPLE && selectedSubTab != CallsSubTab.PEOPLE) {
                        onSelectContactProfile(null)
                    }
                    onSelectSubTab(target)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(
                        start = CallScopeSpacing.lg,
                        end = CallScopeSpacing.lg,
                        top = CallScopeSpacing.xs,
                        bottom = CallScopeSpacing.sm,
                    ),
            )
        }

        AnimatedContent(
            targetState = selectedSubTab,
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
            transitionSpec = {
                fadeIn(animationSpec = tween(150)) togetherWith fadeOut(animationSpec = tween(120))
            },
            label = "CallsSubTabTransition",
        ) { subTab ->
            when (subTab) {
                CallsSubTab.TIMELINE -> HistoryScreen(
                    uiState = uiState,
                    onQueryChange = onHistoryQueryChange,
                    onSelectDateFilter = onSelectHistoryDateFilter,
                    onSelectTypeFilter = onSelectHistoryTypeFilter,
                    onSelectSimFilter = onSelectHistorySimFilter,
                    onRecordClick = { record ->
                        onOpenContactForRecord(record)
                        onSelectSubTab(CallsSubTab.PEOPLE)
                    },
                    onRequestPermission = onRequestPermission,
                    onOpenAppSettings = onOpenAppSettings,
                    onSyncNow = onSyncNow,
                    topPadding = CallScopeSpacing.xs,
                )

                CallsSubTab.PEOPLE -> ContactsScreen(
                    uiState = uiState,
                    onQueryChange = onContactsQueryChange,
                    onSelectSort = onSelectContactsSortOption,
                    onSelectProfile = onSelectContactProfile,
                    onRequestContactsPermission = onRequestContactsPermission,
                    onRefreshContacts = onRefreshContacts,
                    onOpenAppSettings = onOpenAppSettings,
                    topPadding = CallScopeSpacing.xs,
                )
            }
        }
    }
}

@Composable
private fun CallsSegmentedSwitcher(
    selectedSubTab: CallsSubTab,
    onSelectSubTab: (CallsSubTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalSemanticCallColors.current

    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(28.dp),
        color = semantic.heroContainer,
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.08f)),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(5.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            CallsSubTab.entries.forEach { tab ->
                val isSelected = tab == selectedSubTab
                val pillBg = if (isSelected) semantic.accentLime else Color.Transparent
                val labelColor = if (isSelected) {
                    semantic.onAccentLime
                } else {
                    Color.White.copy(alpha = 0.86f)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(23.dp))
                        .background(pillBg)
                        .semantics {
                            selected = isSelected
                        }
                        .clickable(role = Role.Tab) { onSelectSubTab(tab) }
                        .padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        text = tab.label,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium,
                        color = labelColor,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
