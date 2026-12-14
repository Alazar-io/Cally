package com.callscope.app.data.sync

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.Configuration
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.WorkManagerTestInitHelper
import com.callscope.app.domain.model.BackgroundScheduleState
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class WorkManagerSyncSchedulerTest {

    private lateinit var context: Context

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val config = Configuration.Builder().build()
        WorkManagerTestInitHelper.initializeTestWorkManager(context, config)
    }

    @After
    fun tearDown() {
        WorkManager.getInstance(context).cancelAllWork()
    }

    @Test
    fun ensurePeriodicSyncScheduled_enqueuesUniqueBatteryAwareOfflineWork_andCancelStopsIt() = runTest {
        val scheduler = WorkManagerSyncScheduler(context)

        scheduler.ensurePeriodicSyncScheduled()
        val infos = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(WorkManagerSyncScheduler.PERIODIC_WORK_NAME)
            .get()

        assertEquals(1, infos.size)
        val info = infos.first()
        assertEquals(WorkInfo.State.ENQUEUED, info.state)
        assertTrue(info.constraints.requiresBatteryNotLow())
        assertEquals(NetworkType.NOT_REQUIRED, info.constraints.requiredNetworkType)

        val scheduledState = scheduler.observeBackgroundScheduleInfo().first {
            it.state == BackgroundScheduleState.ENQUEUED
        }
        assertEquals(BackgroundScheduleState.ENQUEUED, scheduledState.state)

        // Calling again keeps unique work without duplicating
        scheduler.ensurePeriodicSyncScheduled()
        val infosAfterKeep = WorkManager.getInstance(context)
            .getWorkInfosForUniqueWork(WorkManagerSyncScheduler.PERIODIC_WORK_NAME)
            .get()
        assertEquals(1, infosAfterKeep.size)

        // Cancelling updates schedule state cleanly
        scheduler.cancelPeriodicSync()
        val cancelledState = scheduler.observeBackgroundScheduleInfo().first {
            it.state == BackgroundScheduleState.CANCELLED
        }
        assertEquals(BackgroundScheduleState.CANCELLED, cancelledState.state)
    }
}
