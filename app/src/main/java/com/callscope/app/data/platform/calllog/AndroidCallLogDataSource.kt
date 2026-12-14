package com.callscope.app.data.platform.calllog

import android.content.ContentResolver
import android.content.Context
import android.database.Cursor
import android.os.Build
import android.os.Bundle
import android.provider.CallLog
import android.telephony.PhoneNumberUtils
import com.callscope.app.core.permissions.PermissionDiagnostics
import com.callscope.app.core.util.PhoneNumberMasker
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

/**
 * Queries [CallLog.Calls.CONTENT_URI] safely via [ContentResolver] using bounded keyset pagination
 * (`DATE DESC, _ID DESC`). Never logs raw phone numbers, contact names, or call details.
 */
class AndroidCallLogDataSource(
    context: Context,
) : CallLogReader, ProviderCallLogSource {

    private val appContext = context.applicationContext

    override suspend fun readSample(limit: Int): CallLogSampleResult = withContext(Dispatchers.IO) {
        val boundedLimit = limit.coerceIn(1, MAX_SAMPLE_LIMIT)
        return@withContext when (val batch = readBatch(anchor = null, batchSize = boundedLimit)) {
            is ProviderBatchResult.PermissionMissing -> CallLogSampleResult.PermissionMissing
            is ProviderBatchResult.Error -> CallLogSampleResult.Error(batch.message)
            is ProviderBatchResult.Success -> {
                val records = batch.rows.map { row ->
                    val componentName = row.phoneAccountComponentName
                    val displayTitle = row.cachedName ?: PhoneNumberMasker.mask(row.rawNumber)
                    CallLogSampleRecord(
                        id = row.providerCallId,
                        displayTitle = displayTitle,
                        hasContactName = row.cachedName != null,
                        callType = CallClassificationInspector.mapCallType(row.callType),
                        dateEpochMs = row.dateEpochMs,
                        durationSeconds = row.durationSeconds,
                        phoneAccountComponentName = componentName,
                        hasPhoneAccountId = row.phoneAccountId != null,
                        phoneAccountIdHint = CallClassificationInspector.redactAccountIdHint(row.phoneAccountId),
                        featuresMask = row.featuresMask,
                        featureFlags = CallClassificationInspector.decodeFeatureFlags(row.featuresMask),
                        originClassification = CallClassificationInspector.classifyOrigin(componentName),
                    )
                }
                CallLogSampleResult.Success(
                    records = records,
                    summary = CallClassificationInspector.summarize(records),
                )
            }
        }
    }

    override suspend fun readBatch(
        anchor: CallLogPageAnchor?,
        batchSize: Int,
    ): ProviderBatchResult = withContext(Dispatchers.IO) {
        if (!PermissionDiagnostics.hasReadCallLogPermission(appContext)) {
            return@withContext ProviderBatchResult.PermissionMissing
        }

        val boundedBatchSize = batchSize.coerceIn(1, MAX_BATCH_LIMIT)
        val projection = arrayOf(
            CallLog.Calls._ID,
            CallLog.Calls.NUMBER,
            CallLog.Calls.COUNTRY_ISO,
            CallLog.Calls.TYPE,
            CallLog.Calls.DATE,
            CallLog.Calls.DURATION,
            CallLog.Calls.CACHED_NAME,
            CallLog.Calls.PHONE_ACCOUNT_ID,
            CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME,
            CallLog.Calls.FEATURES,
            CallLog.Calls.IS_READ,
            CallLog.Calls.LAST_MODIFIED,
        )

        return@withContext try {
            val cursor = queryCallLogCursor(projection, anchor, boundedBatchSize)
            if (cursor == null) {
                ProviderBatchResult.Error("CallLog provider returned a null cursor.")
            } else {
                cursor.use { activeCursor ->
                    val rows = parseCursorRows(activeCursor, boundedBatchSize)
                    val lastRow = rows.lastOrNull()
                    val hasMore = rows.size >= boundedBatchSize && lastRow != null
                    val nextAnchor = if (hasMore) {
                        CallLogPageAnchor(
                            dateEpochMs = lastRow.dateEpochMs,
                            providerCallId = lastRow.providerCallId,
                        )
                    } else {
                        null
                    }
                    ProviderBatchResult.Success(
                        rows = rows,
                        nextAnchor = nextAnchor,
                        hasMore = hasMore,
                    )
                }
            }
        } catch (_: SecurityException) {
            ProviderBatchResult.PermissionMissing
        } catch (exception: Exception) {
            val reason = exception.javaClass.simpleName
            ProviderBatchResult.Error("Unable to query call log ($reason).")
        }
    }

    private fun queryCallLogCursor(
        projection: Array<String>,
        anchor: CallLogPageAnchor?,
        boundedBatchSize: Int,
    ): Cursor? {
        val resolver = appContext.contentResolver
        val selection = if (anchor != null) {
            "(${CallLog.Calls.DATE} < ?) OR (${CallLog.Calls.DATE} = ? AND ${CallLog.Calls._ID} < ?)"
        } else {
            null
        }
        val selectionArgs = if (anchor != null) {
            arrayOf(
                anchor.dateEpochMs.toString(),
                anchor.dateEpochMs.toString(),
                anchor.providerCallId.toString(),
            )
        } else {
            null
        }

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            val queryArgs = Bundle().apply {
                if (selection != null && selectionArgs != null) {
                    putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection)
                    putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, selectionArgs)
                }
                putStringArray(
                    ContentResolver.QUERY_ARG_SORT_COLUMNS,
                    arrayOf(CallLog.Calls.DATE, CallLog.Calls._ID),
                )
                putInt(
                    ContentResolver.QUERY_ARG_SORT_DIRECTION,
                    ContentResolver.QUERY_SORT_DIRECTION_DESCENDING,
                )
                putInt(ContentResolver.QUERY_ARG_LIMIT, boundedBatchSize)
            }
            resolver.query(CallLog.Calls.CONTENT_URI, projection, queryArgs, null)
        } else {
            resolver.query(
                CallLog.Calls.CONTENT_URI,
                projection,
                selection,
                selectionArgs,
                "${CallLog.Calls.DATE} DESC, ${CallLog.Calls._ID} DESC",
            )
        }
    }

    private fun parseCursorRows(cursor: Cursor, maxRows: Int): List<ProviderCallRow> {
        val idIndex = cursor.getColumnIndex(CallLog.Calls._ID)
        val numberIndex = cursor.getColumnIndex(CallLog.Calls.NUMBER)
        val countryIsoIndex = cursor.getColumnIndex(CallLog.Calls.COUNTRY_ISO)
        val typeIndex = cursor.getColumnIndex(CallLog.Calls.TYPE)
        val dateIndex = cursor.getColumnIndex(CallLog.Calls.DATE)
        val durationIndex = cursor.getColumnIndex(CallLog.Calls.DURATION)
        val cachedNameIndex = cursor.getColumnIndex(CallLog.Calls.CACHED_NAME)
        val accountIdIndex = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_ID)
        val componentNameIndex = cursor.getColumnIndex(CallLog.Calls.PHONE_ACCOUNT_COMPONENT_NAME)
        val featuresIndex = cursor.getColumnIndex(CallLog.Calls.FEATURES)
        val isReadIndex = cursor.getColumnIndex(CallLog.Calls.IS_READ)
        val lastModifiedIndex = cursor.getColumnIndex(CallLog.Calls.LAST_MODIFIED)

        val defaultCountry = Locale.getDefault().country.takeIf { it.length == 2 }
        val rows = mutableListOf<ProviderCallRow>()
        while (cursor.moveToNext() && rows.size < maxRows) {
            val providerId = cursor.getLongOrDefault(idIndex, -1L)
            if (providerId < 0L) continue

            val rawNumber = cursor.getStringOrNull(numberIndex)?.trim().orEmpty()
            val countryIso = cursor.getStringOrNull(countryIsoIndex)?.trim()?.uppercase(Locale.US)?.takeIf { it.isNotEmpty() }
            val normalizedNumber = normalizeToE164Safely(rawNumber, countryIso ?: defaultCountry)
            val rawType = cursor.getIntOrDefault(typeIndex, -1)
            val dateEpochMs = cursor.getLongOrDefault(dateIndex, 0L)
            val durationSeconds = cursor.getLongOrDefault(durationIndex, 0L).coerceAtLeast(0L)
            val cachedName = cursor.getStringOrNull(cachedNameIndex)?.trim()?.takeIf { it.isNotEmpty() }
            val phoneAccountId = cursor.getStringOrNull(accountIdIndex)?.trim()?.takeIf { it.isNotEmpty() }
            val componentName = cursor.getStringOrNull(componentNameIndex)?.trim()?.takeIf { it.isNotEmpty() }
            val featuresMask = cursor.getIntOrDefault(featuresIndex, 0)
            val isRead = cursor.getIntOrDefault(isReadIndex, 0) == 1
            val providerLastModifiedMs = cursor.getLongOrDefault(lastModifiedIndex, dateEpochMs)

            rows.add(
                ProviderCallRow(
                    providerCallId = providerId,
                    rawNumber = rawNumber,
                    normalizedNumber = normalizedNumber,
                    countryIso = countryIso,
                    callType = rawType,
                    dateEpochMs = dateEpochMs,
                    durationSeconds = durationSeconds,
                    cachedName = cachedName,
                    phoneAccountId = phoneAccountId,
                    phoneAccountComponentName = componentName,
                    featuresMask = featuresMask,
                    isRead = isRead,
                    providerLastModifiedMs = providerLastModifiedMs,
                )
            )
        }
        return rows
    }

    private fun normalizeToE164Safely(rawNumber: String, countryIso: String?): String? {
        if (rawNumber.isBlank() || countryIso.isNullOrBlank()) return null
        return try {
            PhoneNumberUtils.formatNumberToE164(rawNumber, countryIso)
        } catch (_: Exception) {
            null
        }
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
        const val MAX_SAMPLE_LIMIT = 50
        const val MAX_BATCH_LIMIT = 250
    }
}
