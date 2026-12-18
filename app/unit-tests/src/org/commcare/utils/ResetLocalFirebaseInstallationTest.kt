package org.commcare.utils

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.firebase.FirebaseApp
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkStatic
import org.commcare.CommCareTestApplication
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class ResetLocalFirebaseInstallationTest {
    private lateinit var context: Context
    private val installationFileName = "PersistedInstallation.$PERSISTENCE_KEY.json"

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        val firebaseApp = mockk<FirebaseApp>()
        every { firebaseApp.persistenceKey } returns PERSISTENCE_KEY
        mockkStatic(FirebaseApp::class)
        every { FirebaseApp.getInstance() } returns firebaseApp
    }

    @After
    fun tearDown() {
        unmockkStatic(FirebaseApp::class)
    }

    @Test
    fun `deletes the stored installation file from the no-backup folder`() {
        val installationFile = createFile(context.noBackupFilesDir, installationFileName)

        assertTrue(FirebaseMessagingUtil.resetLocalFirebaseInstallation(context))
        assertFalse(installationFile.exists())
    }

    @Test
    fun `deletes the stored installation file from the files folder`() {
        val installationFile = createFile(context.filesDir, installationFileName)

        assertTrue(FirebaseMessagingUtil.resetLocalFirebaseInstallation(context))
        assertFalse(installationFile.exists())
    }

    @Test
    fun `deletes the stored installation file from both folders when both exist`() {
        val noBackupFile = createFile(context.noBackupFilesDir, installationFileName)
        val filesFile = createFile(context.filesDir, installationFileName)

        assertTrue(FirebaseMessagingUtil.resetLocalFirebaseInstallation(context))
        assertFalse(noBackupFile.exists())
        assertFalse(filesFile.exists())
    }

    @Test
    fun `returns false when there is no stored installation file`() {
        assertFalse(FirebaseMessagingUtil.resetLocalFirebaseInstallation(context))
    }

    @Test
    fun `leaves other files in those folders untouched`() {
        createFile(context.noBackupFilesDir, installationFileName)
        val otherNoBackupFile = createFile(context.noBackupFilesDir, "PersistedInstallation.other-key.json")
        val otherFilesFile = createFile(context.filesDir, "unrelated.json")

        FirebaseMessagingUtil.resetLocalFirebaseInstallation(context)

        assertTrue(otherNoBackupFile.exists())
        assertTrue(otherFilesFile.exists())
    }

    @Test
    fun `returns false instead of throwing when Firebase is not initialised`() {
        val installationFile = createFile(context.noBackupFilesDir, installationFileName)
        every { FirebaseApp.getInstance() } throws IllegalStateException("Default FirebaseApp is not initialized")

        assertFalse(FirebaseMessagingUtil.resetLocalFirebaseInstallation(context))
        assertTrue(installationFile.exists())
    }

    private fun createFile(
        dir: File,
        name: String,
    ): File = File(dir, name).apply { writeText("{}") }

    companion object {
        private const val PERSISTENCE_KEY = "test-persistence-key"
    }
}
