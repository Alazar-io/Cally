package com.callscope.app

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.runtime.getValue
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.lifecycleScope
import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.PermissionDiagnostics
import com.callscope.app.data.sync.CallLogForegroundObserver
import com.callscope.app.presentation.m1.CallArchiveViewModel
import com.callscope.app.presentation.navigation.CallScopeAppShell
import com.callscope.app.presentation.theme.CallScopeTheme
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

class MainActivity : ComponentActivity() {

    private val viewModel: CallArchiveViewModel by viewModels {
        val app = application as CallScopeApplication
        CallArchiveViewModel.Factory(
            repository = app.callArchiveRepository,
            contactsRepository = app.contactsRepository,
            syncScheduler = app.syncScheduler,
            themePreferences = app.themePreferences,
            simAccountDataSource = app.simAccountDataSource,
            backupFileStore = app.backupFileStore,
        )
    }

    private lateinit var foregroundObserver: CallLogForegroundObserver

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        foregroundObserver = CallLogForegroundObserver(
            context = applicationContext,
            scope = lifecycleScope,
            onCallLogChanged = { viewModel.onCallLogChangedInForeground() },
        )

        setContent {
            val uiState by viewModel.uiState.collectAsStateWithLifecycle()
            val context = LocalContext.current

            val callLogPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) {
                syncPermissionsAndObserver()
            }

            val contactsPermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) {
                syncPermissionsAndObserver()
            }

            val phoneStatePermissionLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.RequestPermission(),
            ) {
                syncPermissionsAndObserver()
            }

            val createBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.CreateDocument("application/json"),
            ) { uri: Uri? ->
                if (uri != null) {
                    viewModel.exportBackupToUri(uri)
                }
            }

            val openBackupLauncher = rememberLauncherForActivityResult(
                contract = ActivityResultContracts.OpenDocument(),
            ) { uri: Uri? ->
                if (uri != null) {
                    viewModel.inspectBackupFromUri(uri)
                }
            }

            LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                syncPermissionsAndObserver()
            }

            LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) {
                foregroundObserver.stop()
            }

            CallScopeTheme(themeMode = uiState.themeMode) {
                CallScopeAppShell(
                    uiState = uiState,
                    onRequestPermission = {
                        PermissionDiagnostics.markPermissionRequested(context)
                        callLogPermissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                    },
                    onRequestContactsPermission = {
                        contactsPermissionLauncher.launch(Manifest.permission.READ_CONTACTS)
                    },
                    onRequestPhoneStatePermission = {
                        phoneStatePermissionLauncher.launch(Manifest.permission.READ_PHONE_STATE)
                    },
                    onRefreshContacts = {
                        syncPermissionsAndObserver()
                        viewModel.refreshContactsDirectory()
                    },
                    onOpenAppSettings = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null),
                        )
                        startActivity(intent)
                    },
                    onSyncNow = {
                        syncPermissionsAndObserver()
                        viewModel.syncNow()
                    },
                    onFullRescan = {
                        syncPermissionsAndObserver()
                        viewModel.fullRescan()
                    },
                    onToggleMaskNumbers = viewModel::toggleMaskNumbers,
                    onThemeModeChange = viewModel::setThemeMode,
                    onSelectAnalyticsPeriod = viewModel::selectAnalyticsPeriod,
                    onSelectCalendarMode = viewModel::selectCalendarMode,
                    onNavigateCalendarPrevious = viewModel::navigateCalendarPrevious,
                    onNavigateCalendarNext = viewModel::navigateCalendarNext,
                    onHistoryQueryChange = viewModel::updateHistoryQuery,
                    onSelectHistoryDateFilter = viewModel::selectHistoryDateFilter,
                    onSelectHistoryTypeFilter = viewModel::selectHistoryTypeFilter,
                    onSelectHistorySimFilter = viewModel::selectHistorySimFilter,
                    onContactsQueryChange = viewModel::updateContactsQuery,
                    onSelectContactsSortOption = viewModel::selectContactsSortOption,
                    onSelectContactProfile = viewModel::selectContactProfile,
                    onOpenContactForRecord = viewModel::openContactForRecord,
                    onLaunchExportBackup = {
                        val stamp = DateTimeFormatter.ofPattern("yyyyMMdd-HHmm")
                            .withZone(ZoneId.systemDefault())
                            .format(Instant.now())
                        createBackupLauncher.launch("cally-backup-$stamp.json")
                    },
                    onLaunchRestorePicker = {
                        openBackupLauncher.launch(arrayOf("application/json", "*/*"))
                    },
                    onConfirmRestore = viewModel::confirmRestore,
                    onDismissPendingBackup = viewModel::dismissPendingBackup,
                )
            }
        }
    }

    private fun syncPermissionsAndObserver() {
        val permissionState = PermissionDiagnostics.resolveCallLogPermissionState(this)
        val contactsGranted = PermissionDiagnostics.hasReadContactsPermission(this)
        val phoneStateGranted = PermissionDiagnostics.hasReadPhoneStatePermission(this)
        val diagnostics = PermissionDiagnostics.collectDeviceInstallDiagnostics(this)
        viewModel.updateEnvironmentAndPermission(
            permissionState = permissionState,
            contactsPermissionGranted = contactsGranted,
            phoneStatePermissionGranted = phoneStateGranted,
            diagnostics = diagnostics,
        )
        if (permissionState == CallLogPermissionState.GRANTED) {
            foregroundObserver.startIfPermitted()
        } else {
            foregroundObserver.stop()
        }
    }
}
