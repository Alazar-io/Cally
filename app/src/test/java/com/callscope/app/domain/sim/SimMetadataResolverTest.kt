package com.callscope.app.domain.sim

import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification
import com.callscope.app.domain.model.ArchivedCallRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SimMetadataResolverTest {

    private fun record(
        id: Long,
        accountId: String?,
        origin: OriginClassification = OriginClassification.CELLULAR_CANDIDATE,
        durationSeconds: Long = 30L,
    ) = ArchivedCallRecord(
        id = id,
        providerCallId = id,
        dateEpochMs = 1_700_000_000_000L + id,
        rawNumber = "+1415555010$id",
        normalizedNumber = "+1415555010$id",
        countryIso = "US",
        callType = CallTypeKind.Outgoing,
        durationSeconds = durationSeconds,
        cachedName = null,
        phoneAccountId = accountId,
        phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
        featuresMask = 0,
        featureFlags = emptyList(),
        originClassification = origin,
        isRead = true,
        firstSeenEpochMs = 1_700_000_000_000L,
        lastSyncedEpochMs = 1_700_000_000_000L,
    )

    @Test
    fun `single unconfirmed account or missing SIM metadata never fabricates labels and preserves counts`() {
        val records = listOf(
            record(1L, "0"),
            record(2L, null),
            record(3L, "  "),
        )
        val inventory = SimMetadataResolver.resolve(records)

        assertTrue(inventory.labelsByAccountId.isEmpty())
        assertFalse(inventory.hasReliableMultiSim)
        assertEquals(1, inventory.distinctObservedAccountCount)
        assertEquals(2, inventory.recordsMissingSimMetadata)
    }

    @Test
    fun `dual SIM slot IDs and OS metadata produce reliable SIM labels and filter readiness`() {
        val records = listOf(
            record(1L, "0", durationSeconds = 40L),
            record(2L, "0", durationSeconds = 20L),
            record(3L, "1", durationSeconds = 90L),
        )

        val fallbackInventory = SimMetadataResolver.resolve(records)
        assertTrue(fallbackInventory.hasReliableMultiSim)
        assertEquals("SIM 1 (ID 0)", fallbackInventory.labelsByAccountId["0"])
        assertEquals("SIM 2 (ID 1)", fallbackInventory.labelsByAccountId["1"])
        assertTrue(fallbackInventory.accounts.all { it.isReliablyIdentified })

        val osInventory = SimMetadataResolver.resolve(
            records = records,
            osAccounts = mapOf(
                "0" to OsSimAccountInfo("0", slotIndex = 0, displayName = "Carrier A"),
                "1" to OsSimAccountInfo("1", slotIndex = 1, displayName = "Carrier B"),
            ),
        )
        assertEquals("SIM 1 · Carrier A", osInventory.labelsByAccountId["0"])
        assertEquals("SIM 2 · Carrier B", osInventory.labelsByAccountId["1"])
    }

    @Test
    fun `opaque multi-SIM IDs distinguish lines without claiming physical slot index`() {
        val records = listOf(
            record(1L, "8901260000001111"),
            record(2L, "8901260000002222"),
        )
        val inventory = SimMetadataResolver.resolve(records)

        assertTrue(inventory.hasReliableMultiSim)
        assertTrue(inventory.labelsByAccountId.getValue("8901260000001111").startsWith("Line 1"))
        assertFalse(inventory.labelsByAccountId.getValue("8901260000001111").startsWith("SIM 1"))
        assertFalse(inventory.accounts.first().isReliablyIdentified)
    }
}
