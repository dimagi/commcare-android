package org.commcare.personalid.core.workers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.PeriodicWorkRequest
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.Worker
import androidx.work.WorkerParameters
import org.commcare.CommCareTestApplication
import org.commcare.personalid.notifications.NotificationsSyncWorker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.UUID
import java.util.concurrent.TimeUnit

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PeriodicWorkSchedulerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val workName = "periodic_work_scheduler_test"

    @After
    fun tearDown() {
        WorkManager.getInstance(context).cancelUniqueWork(workName)
    }

    @Test
    fun `hasFailed is true when any job failed`() {
        assertTrue(PeriodicWorkScheduler.hasFailed(listOf(info(WorkInfo.State.FAILED))))
        assertTrue(
            PeriodicWorkScheduler.hasFailed(
                listOf(info(WorkInfo.State.CANCELLED), info(WorkInfo.State.FAILED)),
            ),
        )
    }

    @Test
    fun `a healthy or cancelled job is left to UPDATE`() {
        listOf(
            WorkInfo.State.ENQUEUED,
            WorkInfo.State.RUNNING,
            WorkInfo.State.BLOCKED,
            WorkInfo.State.SUCCEEDED,
            WorkInfo.State.CANCELLED,
        ).forEach { state ->
            assertFalse("$state", PeriodicWorkScheduler.hasFailed(listOf(info(state))))
        }
        assertFalse(PeriodicWorkScheduler.hasFailed(emptyList()))
    }

    @Test
    fun `scheduling twice keeps the same job`() {
        PeriodicWorkScheduler.enqueueRecoveringFailed(context, workName, buildRequest())
        val firstId = activeJob().id

        PeriodicWorkScheduler.enqueueRecoveringFailed(context, workName, buildRequest())
        val secondJob = activeJob()

        assertEquals(firstId, secondJob.id)
        assertEquals(WorkInfo.State.ENQUEUED, secondJob.state)
    }

    @Test
    fun `a cancelled job is replaced by a new one`() {
        PeriodicWorkScheduler.enqueueRecoveringFailed(context, workName, buildRequest())
        val firstId = activeJob().id
        WorkManager
            .getInstance(context)
            .cancelUniqueWork(workName)
            .result
            .get()

        PeriodicWorkScheduler.enqueueRecoveringFailed(context, workName, buildRequest())
        val newJob = activeJob()

        assertNotEquals(firstId, newJob.id)
        assertEquals(WorkInfo.State.ENQUEUED, newJob.state)
    }

    @Test
    fun `a failed job is replaced and then left alone`() {
        val failingRequest = PeriodicWorkRequestBuilder<ThrowingWorker>(15, TimeUnit.MINUTES).build()
        PeriodicWorkScheduler.enqueueRecoveringFailed(context, workName, failingRequest)
        assertEquals(listOf(WorkInfo.State.FAILED), allJobs().map { it.state })

        PeriodicWorkScheduler.enqueueRecoveringFailed(context, workName, buildRequest())
        val recovered = activeJob()
        assertEquals(WorkInfo.State.ENQUEUED, recovered.state)
        assertNotEquals(failingRequest.id, recovered.id)

        PeriodicWorkScheduler.enqueueRecoveringFailed(context, workName, buildRequest())
        assertEquals(recovered.id, activeJob().id)
        assertEquals(listOf(WorkInfo.State.ENQUEUED), allJobs().map { it.state })
    }

    @Test
    fun `a second replacement of the same failure keeps the first`() {
        val failingRequest = PeriodicWorkRequestBuilder<ThrowingWorker>(15, TimeUnit.MINUTES).build()
        PeriodicWorkScheduler.enqueueRecoveringFailed(context, workName, failingRequest)
        val staleJobs = allJobs()
        val workManager = WorkManager.getInstance(context)

        PeriodicWorkScheduler.replaceIfFailed(workManager, workName, buildRequest(), staleJobs)
        val firstReplacement = activeJob().id
        // An overlapping call that read the jobs before the first replacement still sees FAILED.
        PeriodicWorkScheduler.replaceIfFailed(workManager, workName, buildRequest(), staleJobs)

        assertEquals(firstReplacement, activeJob().id)
    }

    private class ThrowingWorker(
        context: Context,
        params: WorkerParameters,
    ) : Worker(context, params) {
        override fun doWork(): Result = throw IllegalStateException("always fails")
    }

    private fun allJobs(): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork(workName).get()

    // The initial delay keeps the test WorkManager from running the job, so it stays ENQUEUED.
    private fun buildRequest(): PeriodicWorkRequest =
        PeriodicWorkRequestBuilder<NotificationsSyncWorker>(15, TimeUnit.MINUTES)
            .setInitialDelay(1, TimeUnit.DAYS)
            .build()

    private fun activeJob(): WorkInfo {
        val active = allJobs().filter { it.state != WorkInfo.State.CANCELLED && it.state != WorkInfo.State.FAILED }
        assertEquals(1, active.size)
        return active.single()
    }

    private fun info(state: WorkInfo.State) = WorkInfo(UUID.randomUUID(), state, emptySet())
}
