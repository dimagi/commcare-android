package org.commcare.pn.workers

import android.content.Context
import android.os.Looper
import androidx.preference.PreferenceManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.ListenableWorker
import androidx.work.NetworkType
import androidx.work.WorkInfo
import androidx.work.WorkManager
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.android.gms.tasks.Tasks
import com.google.firebase.messaging.FirebaseMessaging
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import kotlinx.coroutines.runBlocking
import org.commcare.CommCareTestApplication
import org.commcare.utils.FirebaseMessagingUtil
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.IOException

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class FcmTokenRetryWorkerTest {
    private lateinit var context: Context
    private val firebaseMessaging = mockk<FirebaseMessaging>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        mockkStatic(FirebaseMessaging::class)
        every { FirebaseMessaging.getInstance() } returns firebaseMessaging
    }

    @After
    fun tearDown() {
        unmockkStatic(FirebaseMessaging::class)
    }

    @Test
    fun `succeeds and stores the token when the fetch returns one`() {
        every { firebaseMessaging.token } returns Tasks.forResult("retried-token")

        assertEquals(ListenableWorker.Result.success(), runWorker(runAttemptCount = 0))
        assertEquals(
            "retried-token",
            PreferenceManager
                .getDefaultSharedPreferences(context)
                .getString(FirebaseMessagingUtil.FCM_TOKEN, null),
        )
    }

    @Test
    fun `retries when the fetch fails before the last attempt`() {
        every { firebaseMessaging.token } returns Tasks.forException(IOException("SERVICE_NOT_AVAILABLE"))

        assertEquals(ListenableWorker.Result.retry(), runWorker(runAttemptCount = 0))
    }

    @Test
    fun `retries when the fetch returns an empty token`() {
        every { firebaseMessaging.token } returns Tasks.forResult("")

        assertEquals(ListenableWorker.Result.retry(), runWorker(runAttemptCount = 0))
    }

    @Test
    fun `still retries on the fourth attempt`() {
        every { firebaseMessaging.token } returns Tasks.forException(IOException("SERVICE_NOT_AVAILABLE"))

        assertEquals(ListenableWorker.Result.retry(), runWorker(runAttemptCount = 3))
    }

    @Test
    fun `fails without retrying on the fifth attempt`() {
        every { firebaseMessaging.token } returns Tasks.forException(IOException("SERVICE_NOT_AVAILABLE"))

        assertEquals(ListenableWorker.Result.failure(), runWorker(runAttemptCount = 4))
    }

    @Test
    fun `enqueues one job that requires a network connection`() {
        FcmTokenRetryWorker.enqueue(context)

        val workInfos = getRetryWorkInfos()
        assertEquals(1, workInfos.size)
        assertEquals(NetworkType.CONNECTED, workInfos[0].constraints.requiredNetworkType)
    }

    @Test
    fun `keeps the existing job when enqueued again`() {
        FcmTokenRetryWorker.enqueue(context)
        val firstJobId = getRetryWorkInfos()[0].id

        FcmTokenRetryWorker.enqueue(context)

        val workInfos = getRetryWorkInfos()
        assertEquals(1, workInfos.size)
        assertEquals(firstJobId, workInfos[0].id)
    }

    private fun runWorker(runAttemptCount: Int): ListenableWorker.Result {
        val worker =
            TestListenableWorkerBuilder<FcmTokenRetryWorker>(context)
                .setRunAttemptCount(runAttemptCount)
                .build()
        val result = runBlocking { worker.doWork() }
        // retryFCMTokenFetch stores the token from a listener that runs on the main thread.
        shadowOf(Looper.getMainLooper()).idle()
        return result
    }

    private fun getRetryWorkInfos(): List<WorkInfo> =
        WorkManager.getInstance(context).getWorkInfosForUniqueWork(FcmTokenRetryWorker.FCM_WORK_NAME).get()
}
