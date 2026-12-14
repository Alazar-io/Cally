package com.callscope.app.data.platform.contacts

import android.content.Context
import android.provider.ContactsContract
import android.telephony.PhoneNumberUtils
import com.callscope.app.core.permissions.PermissionDiagnostics
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

data class ResolvedContactNumber(
    val lookupKey: String,
    val displayName: String,
    val numberKey: String,
    val rawNumber: String,
    val label: String?,
)

sealed interface ContactsReadResult {
    data class Success(val entries: List<ResolvedContactNumber>) : ContactsReadResult
    data object PermissionMissing : ContactsReadResult
    data class Error(val message: String) : ContactsReadResult
}

interface ContactsDataSource {
    suspend fun readAllPhoneNumbers(): ContactsReadResult
}

class SystemContactsDataSource(
    context: Context,
) : ContactsDataSource {

    private val appContext = context.applicationContext

    override suspend fun readAllPhoneNumbers(): ContactsReadResult = withContext(Dispatchers.IO) {
        if (!PermissionDiagnostics.hasReadContactsPermission(appContext)) {
            return@withContext ContactsReadResult.PermissionMissing
        }

        val projection = arrayOf(
            ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY,
            ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY,
            ContactsContract.CommonDataKinds.Phone.NUMBER,
            ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER,
            ContactsContract.CommonDataKinds.Phone.TYPE,
            ContactsContract.CommonDataKinds.Phone.LABEL,
        )

        return@withContext try {
            val cursor = appContext.contentResolver.query(
                ContactsContract.CommonDataKinds.Phone.CONTENT_URI,
                projection,
                null,
                null,
                null,
            )
            if (cursor == null) {
                ContactsReadResult.Error("Contacts provider returned a null cursor.")
            } else {
                val defaultCountry = Locale.getDefault().country.takeIf { it.length == 2 }
                val results = mutableListOf<ResolvedContactNumber>()
                cursor.use { active ->
                    val lookupIdx = active.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LOOKUP_KEY)
                    val nameIdx = active.getColumnIndex(ContactsContract.CommonDataKinds.Phone.DISPLAY_NAME_PRIMARY)
                    val numberIdx = active.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NUMBER)
                    val normalizedIdx = active.getColumnIndex(ContactsContract.CommonDataKinds.Phone.NORMALIZED_NUMBER)
                    val typeIdx = active.getColumnIndex(ContactsContract.CommonDataKinds.Phone.TYPE)
                    val labelIdx = active.getColumnIndex(ContactsContract.CommonDataKinds.Phone.LABEL)

                    while (active.moveToNext()) {
                        val lookupKey = if (lookupIdx >= 0 && !active.isNull(lookupIdx)) active.getString(lookupIdx)?.trim() else null
                        val displayName = if (nameIdx >= 0 && !active.isNull(nameIdx)) active.getString(nameIdx)?.trim() else null
                        val rawNumber = if (numberIdx >= 0 && !active.isNull(numberIdx)) active.getString(numberIdx)?.trim() else null
                        if (lookupKey.isNullOrEmpty() || displayName.isNullOrEmpty() || rawNumber.isNullOrEmpty()) {
                            continue
                        }

                        val providerNormalized = if (normalizedIdx >= 0 && !active.isNull(normalizedIdx)) {
                            active.getString(normalizedIdx)?.trim()?.takeIf { it.isNotEmpty() }
                        } else {
                            null
                        }
                        val e164 = providerNormalized ?: try {
                            if (!defaultCountry.isNullOrBlank()) {
                                PhoneNumberUtils.formatNumberToE164(rawNumber, defaultCountry)
                            } else {
                                null
                            }
                        } catch (_: Exception) {
                            null
                        }

                        val numberKey = e164 ?: rawNumber.filter { it.isDigit() || it == '+' }
                        if (numberKey.isEmpty()) continue

                        val phoneType = if (typeIdx >= 0 && !active.isNull(typeIdx)) {
                            active.getInt(typeIdx)
                        } else {
                            ContactsContract.CommonDataKinds.Phone.TYPE_OTHER
                        }
                        val customLabel = if (labelIdx >= 0 && !active.isNull(labelIdx)) {
                            active.getString(labelIdx)?.trim()
                        } else {
                            null
                        }
                        val typeLabel = ContactsContract.CommonDataKinds.Phone.getTypeLabel(
                            appContext.resources,
                            phoneType,
                            customLabel,
                        )?.toString()?.takeIf { it.isNotBlank() }

                        results.add(
                            ResolvedContactNumber(
                                lookupKey = lookupKey,
                                displayName = displayName,
                                numberKey = numberKey,
                                rawNumber = rawNumber,
                                label = typeLabel,
                            )
                        )
                    }
                }
                ContactsReadResult.Success(results)
            }
        } catch (_: SecurityException) {
            ContactsReadResult.PermissionMissing
        } catch (exception: Exception) {
            ContactsReadResult.Error("Unable to read contacts (${exception.javaClass.simpleName}).")
        }
    }
}
