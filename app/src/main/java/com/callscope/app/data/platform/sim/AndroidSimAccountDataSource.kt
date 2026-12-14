package com.callscope.app.data.platform.sim

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.telecom.TelecomManager
import android.telephony.SubscriptionInfo
import android.telephony.SubscriptionManager
import com.callscope.app.core.permissions.PermissionDiagnostics
import com.callscope.app.domain.sim.OsSimAccountInfo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

interface SimAccountDataSource {
    suspend fun readAvailableOsSimAccounts(): Map<String, OsSimAccountInfo>
}

/**
 * Safely queries [SubscriptionManager] and [TelecomManager] when optional phone state permission
 * is granted, never crashing or exposing raw SIM subscriber numbers or ICCIDs.
 */
class AndroidSimAccountDataSource(
    context: Context,
) : SimAccountDataSource {

    private val appContext = context.applicationContext

    @SuppressLint("MissingPermission")
    override suspend fun readAvailableOsSimAccounts(): Map<String, OsSimAccountInfo> = withContext(Dispatchers.IO) {
        if (!PermissionDiagnostics.hasReadPhoneStatePermission(appContext)) {
            return@withContext emptyMap()
        }

        val resolved = linkedMapOf<String, OsSimAccountInfo>()
        val subscriptionManager = appContext.getSystemService(SubscriptionManager::class.java)
        val telecomManager = appContext.getSystemService(TelecomManager::class.java)

        val subscriptions: List<SubscriptionInfo> = try {
            subscriptionManager?.activeSubscriptionInfoList.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Throwable) {
            emptyList()
        }

        for (info in subscriptions) {
            val slotIndex = info.simSlotIndex.takeIf { it >= 0 }
            val carrierName = (info.displayName ?: info.carrierName)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            val keys = buildSet {
                add(info.subscriptionId.toString())
                if (slotIndex != null) add(slotIndex.toString())
                @Suppress("DEPRECATION")
                info.iccId?.trim()?.takeIf { it.isNotEmpty() }?.let { add(it) }
            }
            for (key in keys) {
                resolved[key] = OsSimAccountInfo(
                    accountId = key,
                    slotIndex = slotIndex,
                    displayName = carrierName,
                )
            }
        }

        val handles = try {
            telecomManager?.callCapablePhoneAccounts.orEmpty()
        } catch (_: SecurityException) {
            emptyList()
        } catch (_: Throwable) {
            emptyList()
        }

        for (handle in handles) {
            val handleId = handle.id?.trim()?.takeIf { it.isNotEmpty() } ?: continue
            if (handleId in resolved) continue
            val phoneAccount = try {
                telecomManager?.getPhoneAccount(handle)
            } catch (_: Throwable) {
                null
            }
            val label = phoneAccount?.label?.toString()?.trim()?.takeIf { it.isNotEmpty() }
            if (label != null) {
                val matchingSub = subscriptions.firstOrNull { sub ->
                    val slotIdx = sub.simSlotIndex
                    handleId == sub.subscriptionId.toString() ||
                        (slotIdx >= 0 && handleId == slotIdx.toString()) ||
                        label.contains(sub.displayName?.toString().orEmpty(), ignoreCase = true)
                }
                val slot = matchingSub?.simSlotIndex?.takeIf { it >= 0 }
                resolved[handleId] = OsSimAccountInfo(
                    accountId = handleId,
                    slotIndex = slot,
                    displayName = label,
                )
            }
        }

        resolved
    }
}
