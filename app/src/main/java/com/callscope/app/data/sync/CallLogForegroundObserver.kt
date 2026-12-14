package com.callscope.app.data.sync

import android.content.Context
import android.database.ContentObserver
import android.os.Handler
import android.os.Looper
import android.provider.CallLog
import com.callscope.app.core.permissions.PermissionDiagnostics
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Supplementary lifecycle-scoped [ContentObserver] registered only while the UI is active and
 * [android.Manifest.permission.READ_CALL_LOG] is granted. Debounces provider notifications before
 * requesting an incremental sync.
 */
class CallLogForegroundObserver(
    context: Context,
    private val scope: CoroutineScope,
    private val debounceMs: Long = DEFAULT_DEBOUNCE_MS,
    private val onCallLogChanged: () -> Unit,
) {
    private val appContext = context.applicationContext
    private var isRegistered = false
    private var debounceJob: Job? = null

    private val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
        override fun onChange(selfChange: Boolean) {
            debounceJob?.cancel()
            debounceJob = scope.launch {
                delay(debounceMs)
                onCallLogChanged()
            }
        }
    }

    fun startIfPermitted() {
        if (isRegistered) return
        if (!PermissionDiagnostics.hasReadCallLogPermission(appContext)) return
        try {
            appContext.contentResolver.registerContentObserver(
                CallLog.Calls.CONTENT_URI,
                true,
                observer,
            )
            isRegistered = true
        } catch (_: SecurityException) {
            isRegistered = false
        }
    }

    fun stop() {
        debounceJob?.cancel()
        debounceJob = null
        if (!isRegistered) return
        try {
            appContext.contentResolver.unregisterContentObserver(observer)
        } catch (_: Exception) {
            // Safe cleanup when already unregistered
        } finally {
            isRegistered = false
        }
    }

    companion object {
        const val DEFAULT_DEBOUNCE_MS = 1_500L
    }
}
