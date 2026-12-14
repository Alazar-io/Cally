package com.callscope.app.domain.sim

import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.domain.model.ArchivedCallRecord

data class OsSimAccountInfo(
    val accountId: String,
    val slotIndex: Int? = null,
    val displayName: String? = null,
)

data class SimAccountSummary(
    val accountId: String,
    val label: String,
    val callCount: Int,
    val totalDurationSeconds: Long,
    val isReliablyIdentified: Boolean,
)

data class SimInventory(
    val accounts: List<SimAccountSummary> = emptyList(),
    val labelsByAccountId: Map<String, String> = emptyMap(),
    val distinctObservedAccountCount: Int = 0,
    val recordsMissingSimMetadata: Int = 0,
    val hasReliableMultiSim: Boolean = false,
)

/**
 * Resolves SIM / phone account display labels strictly from verified OS metadata or clear
 * multi-SIM account separation, never guessing physical SIM slots when metadata is ambiguous
 * or unavailable. Records without SIM metadata are always preserved and counted accurately.
 */
object SimMetadataResolver {

    fun resolve(
        records: List<ArchivedCallRecord>,
        osAccounts: Map<String, OsSimAccountInfo> = emptyMap(),
    ): SimInventory {
        if (records.isEmpty()) return SimInventory()

        var missingCount = 0
        val byAccountId = linkedMapOf<String, MutableList<ArchivedCallRecord>>()
        val cellularAccountIds = linkedSetOf<String>()

        for (record in records) {
            val accountId = record.phoneAccountId?.trim()?.takeIf { it.isNotEmpty() }
            if (accountId == null) {
                missingCount++
                continue
            }
            byAccountId.getOrPut(accountId) { mutableListOf() }.add(record)
            if (record.originClassification != OriginClassification.THIRD_PARTY_APP_CANDIDATE) {
                cellularAccountIds.add(accountId)
            }
        }

        if (byAccountId.isEmpty()) {
            return SimInventory(
                recordsMissingSimMetadata = missingCount,
            )
        }

        val sortedAccountIds = byAccountId.keys.sortedWith(compareBy<String> { it.toIntOrNull() ?: Int.MAX_VALUE }.thenBy { it })
        val sortedCellularIds = cellularAccountIds.sortedWith(compareBy<String> { it.toIntOrNull() ?: Int.MAX_VALUE }.thenBy { it })
        val hasMultipleCellularAccounts = sortedCellularIds.size >= 2

        val labelsByAccountId = linkedMapOf<String, String>()
        val summaries = mutableListOf<SimAccountSummary>()

        var fallbackLineCounter = 0
        for (accountId in sortedAccountIds) {
            val accountRecords = byAccountId[accountId].orEmpty()
            val osInfo = osAccounts[accountId]
            val slot = osInfo?.slotIndex
            val osDisplay = osInfo?.displayName?.trim()?.takeIf { it.isNotEmpty() }

            val resolvedPair: Pair<String, Boolean>? = when {
                slot != null -> {
                    val slotLabel = "SIM ${slot + 1}"
                    val label = if (osDisplay != null) "$slotLabel · $osDisplay" else slotLabel
                    label to true
                }

                osDisplay != null -> {
                    osDisplay to true
                }

                hasMultipleCellularAccounts && accountId in cellularAccountIds -> {
                    when {
                        sortedCellularIds == listOf("0", "1") -> {
                            val idx = if (accountId == "0") 1 else 2
                            "SIM $idx (ID $accountId)" to true
                        }

                        sortedCellularIds == listOf("1", "2") -> {
                            val idx = if (accountId == "1") 1 else 2
                            "SIM $idx (ID $accountId)" to true
                        }

                        else -> {
                            fallbackLineCounter++
                            val hint = if (accountId.length <= 4) accountId else "••${accountId.takeLast(2)}"
                            "Line $fallbackLineCounter ($hint)" to false
                        }
                    }
                }

                else -> null
            }

            if (resolvedPair != null) {
                val (label, reliable) = resolvedPair
                labelsByAccountId[accountId] = label
                summaries.add(
                    SimAccountSummary(
                        accountId = accountId,
                        label = label,
                        callCount = accountRecords.size,
                        totalDurationSeconds = accountRecords.sumOf { it.durationSeconds },
                        isReliablyIdentified = reliable,
                    )
                )
            }
        }

        return SimInventory(
            accounts = summaries,
            labelsByAccountId = labelsByAccountId,
            distinctObservedAccountCount = byAccountId.size,
            recordsMissingSimMetadata = missingCount,
            hasReliableMultiSim = summaries.size >= 2,
        )
    }
}
