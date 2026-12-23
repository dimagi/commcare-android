package org.commcare.utils

import android.content.Context
import android.os.Looper
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkManager
import com.google.android.gms.tasks.OnCompleteListener
import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import com.google.firebase.FirebaseApp
import com.google.firebase.installations.FirebaseInstallations
import com.google.firebase.messaging.FirebaseMessaging
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import io.mockk.verify
import org.commcare.CommCareTestApplication
import org.commcare.pn.workers.FcmTokenRetryWorker
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.io.IOException

/** Drives the FCM token listener's failure branches with Firebase mocked. */
@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class FcmTokenRecoveryTest {
    private lateinit var context: Context
    private val firebaseMessaging = mockk<FirebaseMessaging>()
    private val firebaseInstallations = mockk<FirebaseInstallations>()
    private lateinit var installationFile: File

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()

        val firebaseApp = mockk<FirebaseApp>()
        every { firebaseApp.persistenceKey } returns PERSISTENCE_KEY
        mockkStatic(FirebaseApp::class, FirebaseMessaging::class, FirebaseInstallations::class)
        every { FirebaseApp.getInstance() } returns firebaseApp
        every { FirebaseMessaging.getInstance() } returns firebaseMessaging
        every { FirebaseInstallations.getInstance() } returns firebaseInstallations
        every { firebaseMessaging.token } returns Tasks.forResult("recovered-token")

        installationFile =
            File(context.noBackupFilesDir, "PersistedInstallation.$PERSISTENCE_KEY.json").apply { writeText("{}") }
    }

    @After
    fun tearDown() {
        unmockkStatic(FirebaseApp::class, FirebaseMessaging::class, FirebaseInstallations::class)
    }

    @Test
    fun `resets the local installation and retries when the delete fails on FIS_AUTH_ERROR`() {
        every { firebaseInstallations.delete() } returns Tasks.forException(IOException("FIS unavailable"))

        deliverTokenFailure(IOException("FIS_AUTH_ERROR"))

        assertFalse(installationFile.exists())
        verify(exactly = 1) { firebaseMessaging.token }
    }

    @Test
    fun `retries without resetting the local installation when the delete succeeds on FIS_AUTH_ERROR`() {
        every { firebaseInstallations.delete() } returns Tasks.forResult(null)

        deliverTokenFailure(IOException("FIS_AUTH_ERROR"))

        assertTrue(installationFile.exists())
        verify(exactly = 1) { firebaseMessaging.token }
    }

    @Test
    fun `schedules the retry worker on SERVICE_NOT_AVAILABLE`() {
        deliverTokenFailure(IOException("SERVICE_NOT_AVAILABLE"))

        val retryJobs =
            WorkManager
                .getInstance(context)
                .getWorkInfosForUniqueWork(FcmTokenRetryWorker.FCM_WORK_NAME)
                .get()
        assertEquals(1, retryJobs.size)
        verify(exactly = 0) { firebaseInstallations.delete() }
    }

    /** Feeds a failed token fetch to the real listener, as FirebaseMessaging.getToken() would. */
    @Suppress("UNCHECKED_CAST")
    private fun deliverTokenFailure(error: Exception) {
        val failedFetch: Task<String> = Tasks.forException(error)
        failedFetch.addOnCompleteListener(FirebaseMessagingUtil.handleFCMTokenRetrieval() as OnCompleteListener<String>)
        shadowOf(Looper.getMainLooper()).idle()
    }

    companion object {
        private const val PERSISTENCE_KEY = "test-persistence-key"
    }
}
