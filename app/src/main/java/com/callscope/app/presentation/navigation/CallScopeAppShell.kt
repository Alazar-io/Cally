package com.callscope.app.presentation.navigation

import androidx.activity.compose.BackHandler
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
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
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
import com.callscope.app.presentation.calls.CallsScreen
import com.callscope.app.presentation.calls.CallsSubTab
import com.callscope.app.presentation.components.CallyWordmarkHeader
import com.callscope.app.presentation.insights.InsightsScreen
import com.callscope.app.presentation.m1.CallArchiveUiState
import com.callscope.app.presentation.overview.OverviewScreen
import com.callscope.app.presentation.settings.SettingsScreen
import com.callscope.app.presentation.theme.CallScopeSpacing
import com.callscope.app.presentation.theme.LocalSemanticCallColors
import com.callscope.app.presentation.theme.ThemeMode

enum class MainTab(
    val label: String,
    val iconRes: Int,
) {
    OVERVIEW("Overview", R.drawable.ic_overview),
    CALLS("Calls", R.drawable.ic_history),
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
    initialCallsSubTab: CallsSubTab = CallsSubTab.TIMELINE,
    initialShowSettings: Boolean = false,
) {
    var selectedTab by rememberSaveable { mutableStateOf(initialTab) }
    var selectedCallsSubTab by rememberSaveable { mutableStateOf(initialCallsSubTab) }
    var showSettings by rememberSaveable { mutableStateOf(initialShowSettings) }
    val semantic = LocalSemanticCallColors.current
    val isLight = MaterialTheme.colorScheme.background.luminance() > 0.5f

    BackHandler(enabled = showSettings) {
        showSettings = false
    }

    val backdropBrush = Brush.verticalGradient(
        colorStops = arrayOf(
            0.0f to semantic.mintBackdropTop,
            0.34f to MaterialTheme.colorScheme.background,
            1.0f to MaterialTheme.colorScheme.background,
        ),
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(backdropBrush),
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = Color.Transparent,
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
                        TopBarCircleAction(
                            iconRes = R.drawable.ic_sync,
                            contentDescription = "Sync now",
                            enabled = !uiState.isSyncing,
                            isLight = isLight,
                            onClick = onSyncNow,
                        )
                    }
                    if (!showSettings) {
                        Spacer(modifier = Modifier.size(6.dp))
                        TopBarCircleAction(
                            iconRes = R.drawable.ic_settings,
                            contentDescription = "Settings",
                            enabled = true,
                            isLight = isLight,
                            onClick = { showSettings = true },
                        )
                        Spacer(modifier = Modifier.size(10.dp))
                    }
                },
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
                            onOpenHistory = {
                                selectedCallsSubTab = CallsSubTab.TIMELINE
                                selectedTab = MainTab.CALLS
                            },
                            onOpenInsights = { selectedTab = MainTab.INSIGHTS },
                            onOpenContacts = {
                                onSelectContactProfile(null)
                                selectedCallsSubTab = CallsSubTab.PEOPLE
                                selectedTab = MainTab.CALLS
                            },
                            onOpenContact = { key ->
                                onSelectContactProfile(key)
                                selectedCallsSubTab = CallsSubTab.PEOPLE
                                selectedTab = MainTab.CALLS
                            },
                        )

                        MainTab.CALLS.name -> CallsScreen(
                            uiState = uiState,
                            selectedSubTab = selectedCallsSubTab,
                            onSelectSubTab = { subTab -> selectedCallsSubTab = subTab },
                            onHistoryQueryChange = onHistoryQueryChange,
                            onSelectHistoryDateFilter = onSelectHistoryDateFilter,
                            onSelectHistoryTypeFilter = onSelectHistoryTypeFilter,
                            onSelectHistorySimFilter = onSelectHistorySimFilter,
                            onOpenContactForRecord = onOpenContactForRecord,
                            onRequestPermission = onRequestPermission,
                            onSyncNow = onSyncNow,
                            onContactsQueryChange = onContactsQueryChange,
                            onSelectContactsSortOption = onSelectContactsSortOption,
                            onSelectContactProfile = onSelectContactProfile,
                            onRequestContactsPermission = onRequestContactsPermission,
                            onRefreshContacts = onRefreshContacts,
                            onOpenAppSettings = onOpenAppSettings,
                        )

                        MainTab.INSIGHTS.name -> InsightsScreen(
                            uiState = uiState,
                            onSelectPeriod = onSelectAnalyticsPeriod,
                            onSelectCalendarMode = onSelectCalendarMode,
                            onNavigateCalendarPrevious = onNavigateCalendarPrevious,
                            onNavigateCalendarNext = onNavigateCalendarNext,
                            onOpenContact = { key ->
                                onSelectContactProfile(key)
                                selectedCallsSubTab = CallsSubTab.PEOPLE
                                selectedTab = MainTab.CALLS
                            },
                        )
                    }
                }
            }

            if (showSettings) {
                Spacer(modifier = Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
            }
        }

        // Dribbble-inspired Floating Pill Bottom Navigation Bar
        if (!showSettings) {
            FloatingPillNavigationBar(
                selectedTab = selectedTab,
                onSelectTab = { tab ->
                    if (tab == MainTab.CALLS) {
                        onSelectContactProfile(null)
                    }
                    selectedTab = tab
                },
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .navigationBarsPadding()
                    .padding(horizontal = CallScopeSpacing.lg, vertical = 12.dp),
            )
        }
    }
}

@Composable
private fun TopBarCircleAction(
    iconRes: Int,
    contentDescription: String,
    enabled: Boolean,
    isLight: Boolean,
    onClick: () -> Unit,
) {
    Surface(
        onClick = onClick,
        enabled = enabled,
        shape = CircleShape,
        color = MaterialTheme.colorScheme.surface.copy(alpha = if (isLight) 0.94f else 0.9f),
        shadowElevation = if (isLight) 1.5.dp else 0.dp,
        border = BorderStroke(
            0.75.dp,
            MaterialTheme.colorScheme.outlineVariant.copy(alpha = if (isLight) 0.55f else 0.3f),
        ),
        modifier = Modifier.size(38.dp),
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.45f)
                },
                modifier = Modifier.size(19.dp),
            )
        }
    }
}

@Composable
private fun FloatingPillNavigationBar(
    selectedTab: MainTab,
    onSelectTab: (MainTab) -> Unit,
    modifier: Modifier = Modifier,
) {
    val semantic = LocalSemanticCallColors.current
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(34.dp),
        color = semantic.navCapsuleContainer,
        shadowElevation = 10.dp,
        border = BorderStroke(0.75.dp, Color.White.copy(alpha = 0.10f)),
    ) {
        Row(
            modifier = Modifier
                .padding(horizontal = 8.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            MainTab.entries.forEach { tab ->
                val selected = tab == selectedTab
                val pillBg = if (selected) semantic.navCapsuleActivePill else Color.Transparent
                val contentTint = if (selected) {
                    semantic.navCapsuleOnActivePill
                } else {
                    Color(0xFFD5E8DF)
                }

                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(26.dp))
                        .background(pillBg)
                        .clickable { onSelectTab(tab) }
                        .padding(
                            horizontal = if (selected) 16.dp else 14.dp,
                            vertical = 10.dp,
                        ),
                    contentAlignment = Alignment.Center,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Icon(
                            painter = painterResource(tab.iconRes),
                            contentDescription = tab.label,
                            tint = contentTint,
                            modifier = Modifier.size(19.dp),
                        )
                        if (selected) {
                            Text(
                                text = tab.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = contentTint,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}
