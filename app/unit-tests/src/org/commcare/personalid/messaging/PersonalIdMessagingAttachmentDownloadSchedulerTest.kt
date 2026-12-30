package org.commcare.personalid.messaging

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.commcare.CommCareTestApplication
import org.commcare.personalid.messaging.PersonalIdMessagingPreferences.AttachmentAutoDownload
import org.commcare.personalid.notifications.PushNotificationApiHelper
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.concurrent.TimeUnit

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdMessagingAttachmentDownloadSchedulerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        PersonalIdMessagingAttachmentDownloadScheduler.cancelDownloads(context)
        PersonalIdMessagingPreferences.clear(context)
    }

    @Test
    fun `by default one job downloads every queued attachment on any network`() {
        PersonalIdMessagingAttachmentDownloadScheduler.scheduleQueuedDownloads(context)

        assertEquals(NetworkType.CONNECTED, pendingNetworkType(PersonalIdMessagingAttachmentDownloadScheduler.ALL_FILES_WORK_NAME))
        assertTrue(pendingWork(PersonalIdMessagingAttachmentDownloadScheduler.LARGE_FILES_WORK_NAME).isEmpty())
    }

    @Test
    fun `large on wifi only holds large automatic downloads for wifi and keeps small ones on any network`() {
        PersonalIdMessagingPreferences.setAttachmentAutoDownload(context, AttachmentAutoDownload.LARGE_ON_WIFI_ONLY)

        PersonalIdMessagingAttachmentDownloadScheduler.scheduleQueuedDownloads(context)

        assertEquals(NetworkType.CONNECTED, pendingNetworkType(PersonalIdMessagingAttachmentDownloadScheduler.SMALL_FILES_WORK_NAME))
        assertEquals(NetworkType.UNMETERED, pendingNetworkType(PersonalIdMessagingAttachmentDownloadScheduler.LARGE_FILES_WORK_NAME))
        assertTrue(pendingWork(PersonalIdMessagingAttachmentDownloadScheduler.ALL_FILES_WORK_NAME).isEmpty())
    }

    @Test
    fun `manual only schedules no automatic downloads`() {
        PersonalIdMessagingPreferences.setAttachmentAutoDownload(context, AttachmentAutoDownload.MANUAL_ONLY)

        PersonalIdMessagingAttachmentDownloadScheduler.scheduleQueuedDownloads(context)

        assertTrue(automaticWork().isEmpty())
    }

    @Test
    fun `a tapped attachment is attempted right away whatever the setting or network`() {
        for (setting in AttachmentAutoDownload.values()) {
            PersonalIdMessagingPreferences.setAttachmentAutoDownload(context, setting)

            PersonalIdMessagingAttachmentDownloadScheduler.downloadNow(context, "attachment-${setting.value}")

            val work = latestWork(PersonalIdMessagingAttachmentDownloadScheduler.requestedWorkName("attachment-${setting.value}"))
            assertEquals(NetworkType.NOT_REQUIRED, work.constraints.requiredNetworkType)
            assertEquals(0L, work.initialDelayMillis)
        }
    }

    @Test
    fun `a failed tapped attachment is retried in the background once a network is available`() {
        PersonalIdMessagingAttachmentDownloadScheduler.retryRequestedDownloadLater(context, "attachment-1")

        val work = pendingWork(PersonalIdMessagingAttachmentDownloadScheduler.requestedRetryWorkName("attachment-1")).single()
        assertEquals(NetworkType.CONNECTED, work.constraints.requiredNetworkType)
        assertEquals(TimeUnit.MINUTES.toMillis(PushNotificationApiHelper.SYNC_BACKOFF_DELAY_IN_MINS), work.initialDelayMillis)
    }

    @Test
    fun `tapping again replaces the pending background retry with an immediate attempt`() {
        PersonalIdMessagingAttachmentDownloadScheduler.retryRequestedDownloadLater(context, "attachment-1")

        PersonalIdMessagingAttachmentDownloadScheduler.downloadNow(context, "attachment-1")

        assertEquals(
            WorkInfo.State.CANCELLED,
            latestWork(PersonalIdMessagingAttachmentDownloadScheduler.requestedRetryWorkName("attachment-1")).state,
        )
        assertEquals(
            NetworkType.NOT_REQUIRED,
            latestWork(PersonalIdMessagingAttachmentDownloadScheduler.requestedWorkName("attachment-1")).constraints.requiredNetworkType,
        )
    }

    @Test
    fun `applying a new setting replaces the automatic jobs`() {
        PersonalIdMessagingPreferences.setAttachmentAutoDownload(context, AttachmentAutoDownload.LARGE_ON_WIFI_ONLY)
        PersonalIdMessagingAttachmentDownloadScheduler.scheduleQueuedDownloads(context)

        PersonalIdMessagingPreferences.setAttachmentAutoDownload(context, AttachmentAutoDownload.ANY_NETWORK)
        PersonalIdMessagingAttachmentDownloadScheduler.applyAutoDownloadSetting(context)

        assertEquals(NetworkType.CONNECTED, pendingNetworkType(PersonalIdMessagingAttachmentDownloadScheduler.ALL_FILES_WORK_NAME))
        assertTrue(pendingWork(PersonalIdMessagingAttachmentDownloadScheduler.LARGE_FILES_WORK_NAME).isEmpty())
    }

    @Test
    fun `applying manual only cancels the automatic jobs`() {
        PersonalIdMessagingAttachmentDownloadScheduler.scheduleQueuedDownloads(context)

        PersonalIdMessagingPreferences.setAttachmentAutoDownload(context, AttachmentAutoDownload.MANUAL_ONLY)
        PersonalIdMessagingAttachmentDownloadScheduler.applyAutoDownloadSetting(context)

        assertTrue(automaticWork().isEmpty())
    }

    private fun automaticWork(): List<WorkInfo> =
        listOf(
            PersonalIdMessagingAttachmentDownloadScheduler.ALL_FILES_WORK_NAME,
            PersonalIdMessagingAttachmentDownloadScheduler.SMALL_FILES_WORK_NAME,
            PersonalIdMessagingAttachmentDownloadScheduler.LARGE_FILES_WORK_NAME,
        ).flatMap { pendingWork(it) }

    private fun pendingWork(workName: String): List<WorkInfo> =
        WorkManager
            .getInstance(context)
            .getWorkInfosForUniqueWork(workName)
            .get()
            .filter { !it.state.isFinished }

    private fun latestWork(workName: String): WorkInfo =
        WorkManager
            .getInstance(context)
            .getWorkInfosForUniqueWork(workName)
            .get()
            .single()

    private fun pendingNetworkType(workName: String): NetworkType = pendingWork(workName).single().constraints.requiredNetworkType
}
