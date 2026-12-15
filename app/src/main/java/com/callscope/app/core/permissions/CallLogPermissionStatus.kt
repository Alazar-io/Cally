package com.callscope.app.core.permissions

import android.Manifest
import android.app.Activity
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat

/**
 * Represents the current runtime state of a requested permission ([Manifest.permission.READ_CALL_LOG]
 * or [Manifest.permission.READ_CONTACTS]).
 */
enum class CallLogPermissionState {
    GRANTED,
    NOT_REQUESTED,
    DENIED_CAN_RETRY,
    PERMANENTLY_DENIED_OR_BLOCKED,
}

/**
 * Non-sensitive device and installer metadata used to verify restricted-permission allowlisting
 * behavior across installation routes (Android Studio/ADB vs. APK sideloading).
 */
data class DeviceInstallDiagnostics(
    val manufacturer: String,
    val model: String,
    val androidVersion: String,
    val sdkInt: Int,
    val installerPackage: String?,
) {
    /**
     * Returns true when installed on Android 13+ via a manual package-installer route or unknown
     * installer, where Android marks READ_CALL_LOG as a hard-restricted permission until exempted.
     */
    val isPotentiallySideloadRestricted: Boolean
        get() = sdkInt >= Build.VERSION_CODES.TIRAMISU &&
            (installerPackage == null || installerPackage == "com.google.android.packageinstaller")
}

object PermissionDiagnostics {

    private const val PREFS_NAME = "callscope_m0_prefs"
    private const val KEY_PERMISSION_REQUESTED_ONCE = "read_call_log_requested_once"
    private const val KEY_CONTACTS_REQUESTED_ONCE = "read_contacts_requested_once"
    private const val KEY_FIRST_LAUNCH_PROMPT_COMPLETED = "first_launch_permissions_prompted"

    fun hasReadCallLogPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CALL_LOG,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasReadContactsPermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_CONTACTS,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasReadPhoneStatePermission(context: Context): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.READ_PHONE_STATE,
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun markPermissionRequested(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_PERMISSION_REQUESTED_ONCE, true)
            .apply()
    }

    fun hasRequestedPermissionOnce(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_PERMISSION_REQUESTED_ONCE, false)
    }

    fun markContactsPermissionRequested(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_CONTACTS_REQUESTED_ONCE, true)
            .apply()
    }

    fun hasRequestedContactsPermissionOnce(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_CONTACTS_REQUESTED_ONCE, false)
    }

    fun markFirstLaunchPromptCompleted(context: Context) {
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putBoolean(KEY_FIRST_LAUNCH_PROMPT_COMPLETED, true)
            .apply()
    }

    fun hasCompletedFirstLaunchPrompt(context: Context): Boolean {
        return context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .getBoolean(KEY_FIRST_LAUNCH_PROMPT_COMPLETED, false)
    }

    fun resolveCallLogPermissionState(activity: Activity): CallLogPermissionState {
        return resolveRuntimePermissionState(
            activity = activity,
            permission = Manifest.permission.READ_CALL_LOG,
            wasRequestedOnce = hasRequestedPermissionOnce(activity),
        )
    }

    fun resolveContactsPermissionState(activity: Activity): CallLogPermissionState {
        return resolveRuntimePermissionState(
            activity = activity,
            permission = Manifest.permission.READ_CONTACTS,
            wasRequestedOnce = hasRequestedContactsPermissionOnce(activity),
        )
    }

    internal fun resolveRuntimePermissionState(
        activity: Activity,
        permission: String,
        wasRequestedOnce: Boolean,
    ): CallLogPermissionState {
        if (ContextCompat.checkSelfPermission(activity, permission) == PackageManager.PERMISSION_GRANTED) {
            return CallLogPermissionState.GRANTED
        }
        val shouldShowRationale = ActivityCompat.shouldShowRequestPermissionRationale(activity, permission)
        if (shouldShowRationale) {
            return CallLogPermissionState.DENIED_CAN_RETRY
        }
        return if (wasRequestedOnce) {
            CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED
        } else {
            CallLogPermissionState.NOT_REQUESTED
        }
    }

    fun collectDeviceInstallDiagnostics(context: Context): DeviceInstallDiagnostics {
        val installerPackage = readInstallerPackageName(context)
        return DeviceInstallDiagnostics(
            manufacturer = Build.MANUFACTURER.orEmpty().ifBlank { "Unknown" },
            model = Build.MODEL.orEmpty().ifBlank { "Unknown" },
            androidVersion = Build.VERSION.RELEASE.orEmpty().ifBlank { "Unknown" },
            sdkInt = Build.VERSION.SDK_INT,
            installerPackage = installerPackage,
        )
    }

    @Suppress("DEPRECATION")
    private fun readInstallerPackageName(context: Context): String? {
        return try {
            val pm = context.packageManager
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                pm.getInstallSourceInfo(context.packageName).installingPackageName
            } else {
                pm.getInstallerPackageName(context.packageName)
            }
        } catch (_: Exception) {
            null
        }
    }
}
