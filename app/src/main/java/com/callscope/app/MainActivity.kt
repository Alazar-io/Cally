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
import com.callscope.app.core.permissions.PermissionDiagnostics
import com.callscope.app.presentation.m1.CallArchiveScreen
import com.callscope.app.presentation.m1.CallArchiveViewModel
import com.callscope.app.presentation.theme.CallScopeTheme

class MainActivity : ComponentActivity() {

    private val viewModel: CallArchiveViewModel by viewModels {
        val app = application as CallScopeApplication
        CallArchiveViewModel.Factory(app.callArchiveRepository)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()

        setContent {
            CallScopeTheme {
                val uiState by viewModel.uiState.collectAsStateWithLifecycle()
                val context = LocalContext.current

                val permissionLauncher = rememberLauncherForActivityResult(
                    contract = ActivityResultContracts.RequestPermission(),
                ) {
                    syncPermissionAndDiagnostics()
                }

                LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
                    syncPermissionAndDiagnostics()
                }

                CallArchiveScreen(
                    uiState = uiState,
                    onRequestPermission = {
                        PermissionDiagnostics.markPermissionRequested(context)
                        permissionLauncher.launch(Manifest.permission.READ_CALL_LOG)
                    },
                    onOpenAppSettings = {
                        val intent = Intent(
                            Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                            Uri.fromParts("package", packageName, null),
                        )
                        startActivity(intent)
                    },
                    onImportNow = {
                        syncPermissionAndDiagnostics()
                        viewModel.importCallHistory()
                    },
                    onToggleMaskNumbers = viewModel::toggleMaskNumbers,
                )
            }
        }
    }

    private fun syncPermissionAndDiagnostics() {
        val permissionState = PermissionDiagnostics.resolveCallLogPermissionState(this)
        val diagnostics = PermissionDiagnostics.collectDeviceInstallDiagnostics(this)
        viewModel.updateEnvironmentAndPermission(
            permissionState = permissionState,
            diagnostics = diagnostics,
        )
    }
}
