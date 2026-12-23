package org.commcare.personalid.core.workers

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.commcare.CommCareTestApplication
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

/** Tests scheduling of the periodic release-toggle fetch. */
@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class ConnectReleaseTogglesWorkerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val uniqueWorkName = "connect_release_toggles_periodic_fetch_worker"

    @After
    fun tearDown() {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName)
    }

    // The production request has no initial delay. It stays ENQUEUED here only because its network
    // constraint is unmet in the test WorkManager; if it ran and failed, the helper would re-enqueue it under a new ID.
    @Test
    fun `scheduling the periodic fetch twice keeps one job tagged with its worker`() {
        ConnectReleaseTogglesWorker.schedulePeriodicFetch(context)
        val firstId = activeJob().id

        ConnectReleaseTogglesWorker.schedulePeriodicFetch(context)
        val job = activeJob()

        assertEquals(firstId, job.id)
        assertTrue(job.tags.contains("org.commcare.personalid.core.workers.ConnectReleaseTogglesWorker"))
    }

    private fun activeJob(): WorkInfo {
        val jobs = WorkManager.getInstance(context).getWorkInfosForUniqueWork(uniqueWorkName).get()
        val active = jobs.filter { it.state != WorkInfo.State.CANCELLED && it.state != WorkInfo.State.FAILED }
        assertEquals(jobs.toString(), 1, active.size)
        return active.single()
    }
}
