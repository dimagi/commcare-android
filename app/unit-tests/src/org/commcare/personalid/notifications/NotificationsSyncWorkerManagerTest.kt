package org.commcare.personalid.notifications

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

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class NotificationsSyncWorkerManagerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val uniqueWorkName = "periodic_notification_request_name"

    @After
    fun tearDown() {
        WorkManager.getInstance(context).cancelUniqueWork(uniqueWorkName)
    }

    // The production request has no initial delay. It stays ENQUEUED here only because its network
    // constraint is unmet in the test WorkManager; if it ran and failed, the helper would re-enqueue it under a new ID.
    @Test
    fun `periodic retrieval is scheduled once under the moved worker`() {
        NotificationsSyncWorkerManager.schedulePeriodicPushNotificationRetrieval(context)
        val firstId = activeJob().id

        NotificationsSyncWorkerManager.schedulePeriodicPushNotificationRetrieval(context)
        val secondJob = activeJob()

        assertEquals(firstId, secondJob.id)
        assertTrue(secondJob.tags.contains("org.commcare.personalid.notifications.NotificationsSyncWorker"))
        assertTrue(secondJob.tags.contains("periodic_notification_worker"))
    }

    private fun activeJob(): WorkInfo {
        val jobs = WorkManager.getInstance(context).getWorkInfosForUniqueWork(uniqueWorkName).get()
        val active = jobs.filter { it.state != WorkInfo.State.CANCELLED && it.state != WorkInfo.State.FAILED }
        assertEquals(jobs.toString(), 1, active.size)
        return active.single()
    }
}
