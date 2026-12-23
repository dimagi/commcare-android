package org.commcare.personalid.core.session

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.commcare.CommCareTestApplication
import org.commcare.android.database.connect.models.ConnectUserRecord
import org.commcare.android.util.ConnectTestUtils
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.personalid.core.auth.PersonalIdUnlocker
import org.commcare.personalid.core.db.ConnectDatabaseHelper
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Date

/**
 * The session core of [PersonalIdSessionManager]: what state it reports, and the transitions
 * between those states. Everything else moved out under CCCT-2654.
 */
@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdSessionManagerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val heartbeatWorkName = "connect_hearbeat_periodic_request"

    @Before
    fun resetSingleton() {
        PersonalIdSessionManager.clearInstance()
    }

    @After
    fun tearDown() {
        try {
            PersonalIdSessionManager.clearInstance()
            ConnectDatabaseHelper.teardown()
        } finally {
            // Unlocking schedules several workers; the test WorkManager outlives each test.
            val workManager = WorkManager.getInstance(context)
            workManager.cancelAllWork().result.get()
            workManager.pruneWork().result.get()
        }
    }

    private fun storeUser(registrationPhase: Int = ConnectConstants.PERSONAL_ID_USER_STATUS_REGISTERED) {
        ConnectTestUtils.createConnectDbFile()
        val user =
            ConnectUserRecord("", "", "", "Test User", "", Date(), null, false, "", false)
        user.registrationPhase = registrationPhase
        ConnectUserDatabaseUtil.storeUser(user)
    }

    @Test
    fun `status is NotIntroduced when no user has been stored`() {
        assertEquals(
            PersonalIdSessionManager.PersonalIdStatus.NotIntroduced,
            PersonalIdSessionManager.getInstance().status,
        )
        assertFalse(PersonalIdSessionManager.getInstance().isloggedIn())
    }

    @Test
    fun `a registered user resolves to LoggedIn`() {
        storeUser()
        assertEquals(
            PersonalIdSessionManager.PersonalIdStatus.LoggedIn,
            PersonalIdSessionManager.getInstance().status,
        )
    }

    @Test
    fun `a user mid-registration resolves to Registering`() {
        storeUser(registrationPhase = ConnectConstants.PERSONAL_ID_USER_STATUS_REGISTERED - 1)
        assertEquals(
            PersonalIdSessionManager.PersonalIdStatus.Registering,
            PersonalIdSessionManager.getInstance().status,
        )
        assertFalse(PersonalIdSessionManager.getInstance().isloggedIn())
    }

    /**
     * The point of the CCCT-2654 change: callers no longer have to run [init] first. Before it,
     * this returned a stale false.
     */
    @Test
    fun `isloggedIn resolves the session without a prior init`() {
        storeUser()
        assertTrue(PersonalIdSessionManager.getInstance().isloggedIn())
    }

    @Test
    fun `forgetUser clears the stored user and resets the status`() {
        storeUser()
        val manager = PersonalIdSessionManager.getInstance()
        assertTrue(manager.isloggedIn())

        manager.forgetUser("test")

        assertEquals(PersonalIdSessionManager.PersonalIdStatus.NotIntroduced, manager.status)
        assertFalse(manager.isloggedIn())
        assertNull(ConnectUserDatabaseUtil.getUser())
    }

    @Test
    fun `forgetUser forgets a declined unlock`() {
        storeUser()
        PersonalIdUnlocker.declineForSession()

        PersonalIdSessionManager.getInstance().forgetUser("test")

        assertFalse(PersonalIdUnlocker.isDeclinedForSession)
    }

    @Test
    fun `getInstance returns the same instance until it is cleared`() {
        val first = PersonalIdSessionManager.getInstance()
        assertTrue(first === PersonalIdSessionManager.getInstance())

        PersonalIdSessionManager.clearInstance()
        assertFalse(first === PersonalIdSessionManager.getInstance())
    }

    // The production request has no initial delay. It stays ENQUEUED here only because its network
    // constraint is unmet in the test WorkManager; if it ran and failed, the helper would re-enqueue it under a new ID.
    @Test
    fun `unlocking twice keeps one heartbeat job tagged with its worker`() {
        storeUser()
        PersonalIdSessionManager.getInstance().userUnlockedPersonalId()
        val firstId = activeHeartbeat().id

        PersonalIdSessionManager.getInstance().userUnlockedPersonalId()
        val job = activeHeartbeat()

        assertEquals(firstId, job.id)
        assertTrue(job.tags.contains("org.commcare.personalid.core.workers.ConnectHeartbeatWorker"))
        assertTrue(job.tags.contains("connect_heartbeat_worker"))
    }

    @Test
    fun `unlocking without a logged-in user schedules no heartbeat`() {
        PersonalIdSessionManager.getInstance().userUnlockedPersonalId()
        assertTrue(heartbeatJobs().isEmpty())
    }

    private fun heartbeatJobs(): List<WorkInfo> = WorkManager.getInstance(context).getWorkInfosForUniqueWork(heartbeatWorkName).get()

    private fun activeHeartbeat(): WorkInfo {
        val jobs = heartbeatJobs()
        val active = jobs.filter { it.state != WorkInfo.State.CANCELLED && it.state != WorkInfo.State.FAILED }
        assertEquals(jobs.toString(), 1, active.size)
        return active.single()
    }
}
