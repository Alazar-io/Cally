package com.callscope.app.presentation.navigation

import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.unit.dp
import com.callscope.app.R
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.domain.analytics.AnalyticsPeriod
import com.callscope.app.domain.analytics.CalendarPeriodMode
import com.callscope.app.domain.backup.RestoreMode
import com.callscope.app.domain.contacts.ContactSortOption
import com.callscope.app.domain.history.HistoryCallTypeFilter
import com.callscope.app.domain.history.HistoryDateFilter
import com.callscope.app.domain.model.ArchivedCallRecord
import com.callscope.app.presentation.components.CallyWordmarkHeader
import com.callscope.app.presentation.contacts.ContactsScreen
import com.callscope.app.presentation.history.HistoryScreen
import com.callscope.app.presentation.insights.InsightsScreen
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.overview.OverviewScreen
import com.callscope.app.presentation.settings.SettingsScreen
import com.callscope.app.presentation.theme.ThemeMode

enum class MainTab(
    val label: String,
    @param:DrawableRes val iconRes: Int,
) {
    OVERVIEW("Overview", R.drawable.ic_overview),
    HISTORY("History", R.drawable.ic_history),
    CONTACTS("Contacts", R.drawable.ic_contacts),
    INSIGHTS("Insights", R.drawable.ic_insights),
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CallScopeAppShell(
    uiState: CallArchiveUiState,
    onRequestPermission: () -> Unit,
    onRequestContactsPermission: () -> Unit,
    onRequestPhoneStatePermission: () -> Unit,
    onRefreshContacts: () -> Unit,
    onOpenAppSettings: () -> Unit,
    onSyncNow: () -> Unit,
    onFullRescan: () -> Unit,
    onToggleMaskNumbers: (Boolean) -> Unit,
    onThemeModeChange: (ThemeMode) -> Unit,
    onSelectAnalyticsPeriod: (AnalyticsPeriod) -> Unit,
    onSelectCalendarMode: (CalendarPeriodMode) -> Unit = {},
    onNavigateCalendarPrevious: () -> Unit = {},
    onNavigateCalendarNext: () -> Unit = {},
    onHistoryQueryChange: (String) -> Unit,
    onSelectHistoryDateFilter: (HistoryDateFilter) -> Unit,
    onSelectHistoryTypeFilter: (HistoryCallTypeFilter) -> Unit,
    onSelectHistorySimFilter: (String?) -> Unit,
    onContactsQueryChange: (String) -> Unit,
    onSelectContactsSortOption: (ContactSortOption) -> Unit,
    onSelectContactProfile: (String?) -> Unit,
    onOpenContactForRecord: (ArchivedCallRecord) -> Unit,
    onLaunchExportBackup: () -> Unit,
    onLaunchRestorePicker: () -> Unit,
    onConfirmRestore: (RestoreMode) -> Unit,
    onDismissPendingBackup: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: MainTab = MainTab.OVERVIEW,
    initialShowSettings: Boolean = false,
) {
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    var showSettings by rememberSaveable { mutableStateOf(initialShowSettings) }

    BackHandler(enabled = showSettings) {
        showSettings = false
    }

    Surface(
        modifier = modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background,
                    titleContentColor = MaterialTheme.colorScheme.onBackground,
                    actionIconContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                title = {
                    when {
                        showSettings -> Text(
                            text = "Settings",
                            style = MaterialTheme.typography.titleLarge,
                        )

                        selectedTab == MainTab.OVERVIEW -> CallyWordmarkHeader()

                        else -> Text(
                            text = selectedTab.label,
                            style = MaterialTheme.typography.titleLarge,
                        )
                    }
                },
                navigationIcon = {
                    if (showSettings) {
                        TextButton(onClick = { showSettings = false }) {
                            Text("Back")
                        }
                    }
                },
                actions = {
                    if (!showSettings && uiState.permissionState == CallLogPermissionState.GRANTED) {
                        IconButton(
                            onClick = onSyncNow,
                            enabled = !uiState.isSyncing,
                        ) {
                            Icon(
                                painter = painterResource(R.drawable.ic_sync),
                                contentDescription = "Sync now",
                            )
                        }
                    }
                    if (!showSettings) {
                        IconButton(onClick = { showSettings = true }) {
                            Icon(
                                painter = painterResource(R.drawable.ic_settings),
                                contentDescription = "Settings",
                            )
                        }
                    }
                },
            )
            HorizontalDivider(
                thickness = 1.dp,
                color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
            )

            val contentKey = if (showSettings) "settings" else selectedTab.name
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
            ) {
                AnimatedContent(
                    targetState = contentKey,
                    modifier = Modifier.fillMaxSize(),
                    transitionSpec = {
                        fadeIn(animationSpec = tween(170)) togetherWith fadeOut(animationSpec = tween(130))
                    },
                    label = "CallyNavigation",
                ) { target ->
                    when (target) {
                        "settings" -> SettingsScreen(
                            uiState = uiState,
                            onThemeModeChange = onThemeModeChange,
                            onToggleMaskNumbers = onToggleMaskNumbers,
                            onRequestPermission = onRequestPermission,
                            onRequestPhoneStatePermission = onRequestPhoneStatePermission,
                            onOpenAppSettings = onOpenAppSettings,
                            onSyncNow = onSyncNow,
                            onFullRescan = onFullRescan,
                            onLaunchExportBackup = onLaunchExportBackup,
                            onLaunchRestorePicker = onLaunchRestorePicker,
                            onConfirmRestore = onConfirmRestore,
                            onDismissPendingBackup = onDismissPendingBackup,
                        )

                        MainTab.OVERVIEW.name -> OverviewScreen(
                            uiState = uiState,
                            onSelectPeriod = onSelectAnalyticsPeriod,
                            onRequestPermission = onRequestPermission,
                            onOpenAppSettings = onOpenAppSettings,
                            onSyncNow = onSyncNow,
                            onOpenHistory = { selectedTab = MainTab.HISTORY },
                            onOpenInsights = { selectedTab = MainTab.INSIGHTS },
                            onOpenContact = { key ->
                                onSelectContactProfile(key)
                                selectedTab = MainTab.CONTACTS
                            },
                        )

                        MainTab.HISTORY.name -> HistoryScreen(
                            uiState = uiState,
                            onQueryChange = onHistoryQueryChange,
                            onSelectDateFilter = onSelectHistoryDateFilter,
                            onSelectTypeFilter = onSelectHistoryTypeFilter,
                            onSelectSimFilter = onSelectHistorySimFilter,
                            onRecordClick = { record ->
                                onOpenContactForRecord(record)
                                selectedTab = MainTab.CONTACTS
                            },
                            onRequestPermission = onRequestPermission,
                            onOpenAppSettings = onOpenAppSettings,
                            onSyncNow = onSyncNow,
                        )

                        MainTab.CONTACTS.name -> ContactsScreen(
                            uiState = uiState,
                            onQueryChange = onContactsQueryChange,
                            onSelectSort = onSelectContactsSortOption,
                            onSelectProfile = onSelectContactProfile,
                            onRequestContactsPermission = onRequestContactsPermission,
                            onRefreshContacts = onRefreshContacts,
                        )

                        MainTab.INSIGHTS.name -> InsightsScreen(
                            uiState = uiState,
                            onSelectPeriod = onSelectAnalyticsPeriod,
                            onSelectCalendarMode = onSelectCalendarMode,
                            onNavigateCalendarPrevious = onNavigateCalendarPrevious,
                            onNavigateCalendarNext = onNavigateCalendarNext,
                        )
                    }
                }
            }

            if (!showSettings) {
                HorizontalDivider(
                    thickness = 1.dp,
                    color = MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f),
                )
                NavigationBar(
                    containerColor = MaterialTheme.colorScheme.surface,
                    tonalElevation = 0.dp,
                ) {
                    MainTab.entries.forEach { tab ->
                        val selected = selectedTab == tab
                        NavigationBarItem(
                            selected = selected,
                            onClick = {
                                if (tab == MainTab.CONTACTS && selectedTab != MainTab.CONTACTS) {
                                    onSelectContactProfile(null)
                                }
                                selectedTab = tab
                            },
                            icon = {
                                Icon(
                                    painter = painterResource(tab.iconRes),
                                    contentDescription = tab.label,
                                )
                            },
                            label = { Text(tab.label) },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                indicatorColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f),
                                unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            ),
                        )
                    }
                }
            } else {
                Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }
    }
}
