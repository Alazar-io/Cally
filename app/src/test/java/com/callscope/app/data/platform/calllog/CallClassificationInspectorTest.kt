package com.callscope.app.data.platform.calllog

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CallClassificationInspectorTest {

    @Test
    fun `maps standard call log types and unknown types`() {
        assertEquals(CallTypeKind.Incoming, CallClassificationInspector.mapCallType(1))
        assertEquals(CallTypeKind.Outgoing, CallClassificationInspector.mapCallType(2))
        assertEquals(CallTypeKind.Missed, CallClassificationInspector.mapCallType(3))
        assertEquals(CallTypeKind.Voicemail, CallClassificationInspector.mapCallType(4))
        assertEquals(CallTypeKind.Rejected, CallClassificationInspector.mapCallType(5))
        assertEquals(CallTypeKind.Blocked, CallClassificationInspector.mapCallType(6))
        assertEquals(CallTypeKind.AnsweredExternally, CallClassificationInspector.mapCallType(7))
        assertEquals(CallTypeKind.Unknown(99), CallClassificationInspector.mapCallType(99))
    }

    @Test
    fun `decodes feature bitmask flags cleanly`() {
        assertEquals(emptyList<String>(), CallClassificationInspector.decodeFeatureFlags(0))
        val mask = CallClassificationInspector.FEATURE_HD_CALL or
            CallClassificationInspector.FEATURE_WIFI or
            CallClassificationInspector.FEATURE_VOLTE
        assertEquals(listOf("HD", "Wi-Fi", "VoLTE"), CallClassificationInspector.decodeFeatureFlags(mask))
    }

    @Test
    fun `classifies system telephony vs third party vs missing component`() {
        assertEquals(
            OriginClassification.CELLULAR_CANDIDATE,
            CallClassificationInspector.classifyOrigin("com.android.phone/com.android.services.telephony.TelephonyConnectionService"),
        )
        assertEquals(
            OriginClassification.THIRD_PARTY_APP_CANDIDATE,
            CallClassificationInspector.classifyOrigin("com.whatsapp/com.whatsapp.calling.telecom.SelfManagedConnectionService"),
        )
        assertEquals(
            OriginClassification.UNCLASSIFIED,
            CallClassificationInspector.classifyOrigin(null),
        )
        assertEquals(
            OriginClassification.UNCLASSIFIED,
            CallClassificationInspector.classifyOrigin("   "),
        )
    }

    @Test
    fun `redacts phone account id without leaking full value`() {
        assertNull(CallClassificationInspector.redactAccountIdHint(null))
        assertNull(CallClassificationInspector.redactAccountIdHint(" "))
        assertEquals("len=3", CallClassificationInspector.redactAccountIdHint("sim"))
        assertEquals("…7890 (len=10)", CallClassificationInspector.redactAccountIdHint("1234567890"))
    }
}
