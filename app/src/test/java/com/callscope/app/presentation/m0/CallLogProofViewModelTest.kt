package com.callscope.app.presentation.m0

import com.callscope.app.core.permissions.CallLogPermissionState
import com.callscope.app.core.permissions.DeviceInstallDiagnostics
import com.callscope.app.data.platform.calllog.CallClassificationInspector
import com.callscope.app.data.platform.calllog.CallLogReader
import com.callscope.app.data.platform.calllog.CallLogSampleRecord
import com.callscope.app.data.platform.calllog.CallLogSampleResult
import com.callscope.app.data.platform.calllog.CallTypeKind
import com.callscope.app.data.platform.calllog.OriginClassification
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class CallLogProofViewModelTest {

    private val testDispatcher = StandardTestDispatcher()

    private val sampleDiagnostics = DeviceInstallDiagnostics(
        manufacturer = "Samsung",
        model = "SM-Test",
        androidVersion = "15",
        sdkInt = 35,
        installerPackage = "com.android.shell",
    )

    @Before
    fun setUp() {
        Dispatchers.setMain(testDispatcher)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    @Test
    fun `does not query when permission is not granted`() = runTest {
        var readCalls = 0
        val fakeReader = object : CallLogReader {
            override suspend fun readSample(limit: Int): CallLogSampleResult {
                readCalls++
                return CallLogSampleResult.PermissionMissing
            }
        }
        val viewModel = CallLogProofViewModel(fakeReader)

        viewModel.updateEnvironmentAndPermission(
            permissionState = CallLogPermissionState.DENIED_CAN_RETRY,
            diagnostics = sampleDiagnostics,
        )
        advanceUntilIdle()

        assertEquals(0, readCalls)
        assertEquals(CallLogPermissionState.DENIED_CAN_RETRY, viewModel.uiState.value.permissionState)
        assertTrue(viewModel.uiState.value.records.isEmpty())
    }

    @Test
    fun `loads bounded sample when permission becomes granted`() = runTest {
        val sampleRecord = CallLogSampleRecord(
            id = 42L,
            displayTitle = "Alice",
            hasContactName = true,
            callType = CallTypeKind.Outgoing,
            dateEpochMs = 1_700_000_000_000L,
            durationSeconds = 95L,
            phoneAccountComponentName = "com.android.phone/TelephonyConnectionService",
            hasPhoneAccountId = true,
            phoneAccountIdHint = "…0001 (len=5)",
            featuresMask = 4,
            featureFlags = listOf("HD"),
            originClassification = OriginClassification.CELLULAR_CANDIDATE,
        )
        val fakeReader = object : CallLogReader {
            override suspend fun readSample(limit: Int): CallLogSampleResult {
                val records = listOf(sampleRecord)
                return CallLogSampleResult.Success(
                    records = records,
                    summary = CallClassificationInspector.summarize(records),
                )
            }
        }
        val viewModel = CallLogProofViewModel(fakeReader)

        viewModel.updateEnvironmentAndPermission(
            permissionState = CallLogPermissionState.GRANTED,
            diagnostics = sampleDiagnostics,
        )
        advanceUntilIdle()

        val state = viewModel.uiState.value
        assertEquals(CallLogPermissionState.GRANTED, state.permissionState)
        assertEquals(1, state.records.size)
        assertEquals("Alice", state.records.first().displayTitle)
        assertEquals(1, state.metadataSummary?.cellularCandidateCount)
        assertNull(state.errorMessage)
    }

    @Test
    fun `clears records safely when permission is revoked`() = runTest {
        val fakeReader = object : CallLogReader {
            override suspend fun readSample(limit: Int): CallLogSampleResult {
                val records = listOf(
                    CallLogSampleRecord(
                        id = 1L,
                        displayTitle = "••••••1234",
                        hasContactName = false,
                        callType = CallTypeKind.Missed,
                        dateEpochMs = 1_700_000_000_000L,
                        durationSeconds = 0L,
                        phoneAccountComponentName = null,
                        hasPhoneAccountId = false,
                        phoneAccountIdHint = null,
                        featuresMask = 0,
                        featureFlags = emptyList(),
                        originClassification = OriginClassification.UNCLASSIFIED,
                    )
                )
                return CallLogSampleResult.Success(
                    records = records,
                    summary = CallClassificationInspector.summarize(records),
                )
            }
        }
        val viewModel = CallLogProofViewModel(fakeReader)

        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, sampleDiagnostics)
        advanceUntilIdle()
        assertEquals(1, viewModel.uiState.value.records.size)

        viewModel.updateEnvironmentAndPermission(
            CallLogPermissionState.PERMANENTLY_DENIED_OR_BLOCKED,
            sampleDiagnostics,
        )
        advanceUntilIdle()
        assertTrue(viewModel.uiState.value.records.isEmpty())
        assertNull(viewModel.uiState.value.metadataSummary)
    }

    @Test
    fun `surfaces error message safely when reader returns Error`() = runTest {
        val fakeReader = object : CallLogReader {
            override suspend fun readSample(limit: Int): CallLogSampleResult {
                return CallLogSampleResult.Error("Unable to query call log (IllegalStateException).")
            }
        }
        val viewModel = CallLogProofViewModel(fakeReader)

        viewModel.updateEnvironmentAndPermission(CallLogPermissionState.GRANTED, sampleDiagnostics)
        advanceUntilIdle()

        assertEquals(
            "Unable to query call log (IllegalStateException).",
            viewModel.uiState.value.errorMessage,
        )
        assertTrue(viewModel.uiState.value.records.isEmpty())
    }
}
