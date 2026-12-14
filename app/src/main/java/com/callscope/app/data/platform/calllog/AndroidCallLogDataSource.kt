package com.callscope.app.data.platform.calllog

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import com.callscope.app.core.permissions.PermissionDiagnostics
import com.callscope.app.core.util.PhoneNumberMasker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Queries [CallLog.Calls.CONTENT_URI] safely via [ContentResolver] for Milestone 0 validation.
 * Never logs raw phone numbers, contact names, or call details.
 */
class AndroidCallLogDataSource(
    context: Context,
) : CallLogReader {

    private val appContext = context.applicationContext

    override suspend fun readSample(limit: Int): CallLogSampleResult = withContext(Dispatchers.IO) {
        if (!PermissionDiagnostics.hasReadCallLogPermission(appContext)) {
            return@withContext CallLogSampleResult.PermissionMissing
        }

        val boundedLimit = limit.coerceIn(1, MAX_ALLOWED_LIMIT)
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.PHONE_ACCOUNT_ID,
            CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME,
            CallLog.Calls.FEATURES,
        )

        return@withContext try {
            val cursor = queryCallLogCursor(projection, boundedLimit)
            if (cursor == null) {
                CallLogSampleResult.Error("CallLog provider returned a null cursor.")
            } else {
                cursor.use { activeCursor ->
                    val records = parseCursorRows(activeCursor, boundedLimit)
                    val summary = CallClassificationInspector.summarize(records)
                    CallLogSampleResult.Success(records = records, summary = summary)
                }
            }
        } catch (_: SecurityException) {
            CallLogSampleResult.PermissionMissing
        } catch (exception: Exception) {
            val reason = exception.javaClass.simpleName
            CallLogSampleResult.Error("Unable to query call log ($reason).")
        }
    }

    private fun queryCallLogCursor(projection: Array<String>, boundedLimit: Int): Cursor? {
        val resolver = appContext.contentResolver
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val queryArgs = Bundle().apply {
                putStringArray(
                    ContentResolver.QUERY_ARG_SORT_COLUMNS,
                    arrayOf(CallLog.Calls.DATE),
                )
                putInt(
                    ContentResolver.QUERY_ARG_SORT_DIRECTION,
                    ContentResolver.QUERY_SORT_DIRECTION_DESCENDING,
                )
                putInt(ContentResolver.QUERY_ARG_LIMIT, boundedLimit)
            }
            resolver.query(CallLog.Calls.CONTENT_URI, projection, queryArgs, null)
        } else {
            resolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                null,
                null,
                "${CallLog.Calls.DATE} DESC",
            )
        }
    }

    private fun parseCursorRows(cursor: Cursor, maxRows: Int): List<CallLogSampleRecord> {
        val idIndex = cursor.getColumnIndex(CallLog.Calls._ID)
        val numberIndex = cursor.getColumnIndex(CallLog.Calls.NUMBER)
        val typeIndex = cursor.getColumnIndex(CallLog.Calls.TYPE)
        val dateIndex = cursor.getColumnIndex(CallLog.Calls.DATE)
        val durationIndex = cursor.getColumnIndex(CallLog.Calls.DURATION)
        val cachedNameIndex = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
        val accountIdIndex = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)
        val componentNameIndex = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME)
        val featuresIndex = cursor.getColumnIndex(CallLog.Calls.FEATURES)

        val records = mutableListOf<CallLogSampleRecord>()
        while (cursor.moveToNext() && records.size < maxRows) {
            val id = cursor.getLongOrDefault(idIndex, records.size.toLong())
            val rawNumber = cursor.getStringOrNull(numberIndex)
            val rawType = cursor.getIntOrDefault(typeIndex, -1)
            val dateEpochMs = cursor.getLongOrDefault(dateIndex, 0L)
            val durationSeconds = cursor.getLongOrDefault(durationIndex, 0L).coerceAtLeast(0L)
            val cachedName = cursor.getStringOrNull(cachedNameIndex)?.trim()?.takeIf { it.isNotEmpty() }
            val phoneAccountId = cursor.getStringOrNull(accountIdIndex)?.trim()?.takeIf { it.isNotEmpty() }
            val componentName = cursor.getStringOrNull(componentNameIndex)?.trim()?.takeIf { it.isNotEmpty() }
            val featuresMask = cursor.getIntOrDefault(featuresIndex, 0)

            val displayTitle = cachedName ?: PhoneNumberMasker.mask(rawNumber)
            records.add(
                CallLogSampleRecord(
                    id = id,
                    displayTitle = displayTitle,
                    hasContactName = cachedName != null,
                    callType = CallClassificationInspector.mapCallType(rawType),
                    dateEpochMs = dateEpochMs,
                    durationSeconds = durationSeconds,
                    phoneAccountComponentName = componentName,
                    hasPhoneAccountId = phoneAccountId != null,
                    phoneAccountIdHint = CallClassificationInspector.redactAccountIdHint(phoneAccountId),
                    featuresMask = featuresMask,
                    featureFlags = CallClassificationInspector.decodeFeatureFlags(featuresMask),
                    originClassification = CallClassificationInspector.classifyOrigin(componentName),
                )
            )
        }
        return records
    }

    private fun Cursor.getStringOrNull(index: Int): String? {
        if (index < 0 || isNull(index)) return null
        return getString(index)
    }

    private fun Cursor.getLongOrDefault(index: Int, defaultValue: Long): Long {
        if (index < 0 || isNull(index)) return defaultValue
        return getLong(index)
    }

    private fun Cursor.getIntOrDefault(index: Int, defaultValue: Int): Int {
        if (index < 0 || isNull(index)) return defaultValue
        return getInt(index)
    }

    private companion object {
        const val MAX_ALLOWED_LIMIT = 50
    }
}
