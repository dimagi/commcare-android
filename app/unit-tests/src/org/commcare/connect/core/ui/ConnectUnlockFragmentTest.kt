package org.commcare.connect.core.ui

import android.content.Intent
import android.os.Build
import android.os.Bundle
import android.os.Looper
import android.view.View
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import org.commcare.AppUtils
import org.commcare.CommCareTestApplication
import org.commcare.activities.DispatchActivity
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.android.util.ActivityAssertions
import org.commcare.android.util.ConnectTestUtils
import org.commcare.connect.core.db.ConnectJobUtils
import org.commcare.connect.core.repository.ConnectRepository
import org.commcare.connect.core.repository.DataState
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.connect.delivery.ConnectDeliveryHomeFragment
import org.commcare.dalvik.R
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.auth.PersonalIdUnlocker
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.personalid.core.utils.ConnectActivityCompleteListener
import org.commcare.personalid.messaging.MessageManager
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** Routing [ConnectUnlockFragment] performs once PersonalID has unlocked and opportunities are fetched. */
@Config(application = CommCareTestApplication::class, sdk = [Build.VERSION_CODES.Q])
@RunWith(AndroidJUnit4::class)
class ConnectUnlockFragmentTest {
    private val uuid = "opp-uuid-1234"
    private val app = ApplicationProvider.getApplicationContext<CommCareTestApplication>()
    private lateinit var savedStatus: PersonalIdSessionManager.PersonalIdStatus
    private val repository = mockk<ConnectRepository>(relaxed = true)

    @Before
    fun setUp() {
        val manager = PersonalIdSessionManager.getInstance()
        savedStatus = manager.status
        manager.status = PersonalIdSessionManager.PersonalIdStatus.LoggedIn
        ConnectTestUtils.signInToPersonalId(hasConnectAccess = true)

        mockkStatic(FirebaseAnalyticsUtil::class)
        every { FirebaseAnalyticsUtil.reportConnectTabChange(any(), any()) } returns Unit
        every { FirebaseAnalyticsUtil.reportExternalAppLaunchEvent(any(), any(), any()) } returns Unit
        every { FirebaseAnalyticsUtil.reportUserPromptEvent(any(), any(), any()) } returns Unit
        every { FirebaseAnalyticsUtil.getNavControllerPageChangeLoggingListener() } returns
            object : NavController.OnDestinationChangedListener {
                override fun onDestinationChanged(
                    controller: NavController,
                    destination: NavDestination,
                    arguments: Bundle?,
                ) = Unit
            }

        val job = mockk<ConnectJobRecord>(relaxed = true)
        every { job.status } returns ConnectJobRecord.STATUS_DELIVERING
        mockkStatic(ConnectJobUtils::class)
        every { ConnectJobUtils.getCompositeJob(eq(uuid)) } returns job
        every { ConnectJobUtils.getCompositeJobs(any(), any()) } returns emptyList()
        every { ConnectJobUtils.getPaymentsSortedByDate(any()) } returns emptyList()

        mockkStatic(MessageManager::class)
        every { MessageManager.retrieveMessages(any(), any()) } returns Unit

        mockkObject(PersonalIdUnlocker)
        every { PersonalIdUnlocker.unlock(any(), any(), any(), any()) } answers {
            arg<ConnectActivityCompleteListener>(3).connectActivityComplete(true, null)
        }

        every { repository.retrieveOpportunitiesForJava(any()) } answers {
            firstArg<ConnectActivityCompleteListener>().connectActivityComplete(true, null)
        }
        every { repository.getDeliveryProgress(any(), any(), any()) } returns flowOf(DataState.Loading)
        every { repository.getOpportunities(any(), any()) } returns emptyFlow()
        mockkObject(ConnectRepository.Companion)
        every { ConnectRepository.getInstance() } returns repository

        mockkStatic(AppUtils::class)
        every { AppUtils.isAppInstalled(any()) } returns false
    }

    @After
    fun tearDown() {
        PersonalIdSessionManager.getInstance().status = savedStatus
        unmockkAll()
        PersonalIdUnlocker.forgetDecline()
    }

    @Test
    fun `an opportunity summary link opens opportunity home on the dashboard`() =
        assertUnlockOpensConnectOpportunityHome(
            ConnectConstants.CCC_DEST_OPPORTUNITY_SUMMARY_PAGE,
            ConnectDeliveryHomeFragment.TAB_DASHBOARD,
        )

    @Test
    fun `a learn progress link opens opportunity home on the dashboard`() =
        assertUnlockOpensConnectOpportunityHome(
            ConnectConstants.CCC_DEST_LEARN_PROGRESS,
            ConnectDeliveryHomeFragment.TAB_DASHBOARD,
        )

    @Test
    fun `a delivery progress link opens opportunity home on the dashboard`() =
        assertUnlockOpensConnectOpportunityHome(
            ConnectConstants.CCC_DEST_DELIVERY_PROGRESS,
            ConnectDeliveryHomeFragment.TAB_DASHBOARD,
        )

    @Test
    fun `a payments link opens opportunity home on the payment tab`() =
        assertUnlockOpensConnectOpportunityHome(
            ConnectConstants.CCC_DEST_PAYMENTS,
            ConnectDeliveryHomeFragment.TAB_PAYMENT,
        )

    @Test
    fun `an unrecognised action falls back to the opportunities list`() {
        val navController = unlockWith("not_a_destination")

        assertEquals(R.id.connect_jobs_list_fragment, navController.currentDestination?.id)
        assertNull(navController.previousBackStackEntry)
    }

    @Test
    fun `a startup launch opens the opportunity's home without refreshing opportunities`() {
        val activity = launchFromStartupRouting(uuid)

        val navController = navControllerOf(activity)
        assertEquals(R.id.connect_opportunity_home_fragment, navController.currentDestination?.id)
        assertNull(navController.previousBackStackEntry)
        verify(exactly = 0) { repository.retrieveOpportunitiesForJava(any()) }
    }

    @Test
    fun `a startup launch on an opportunity's intro opens it on top of the opportunities list`() {
        val introJob = mockk<ConnectJobRecord>(relaxed = true)
        every { introJob.status } returns ConnectJobRecord.STATUS_AVAILABLE_NEW
        every { ConnectJobUtils.getCompositeJob(eq(uuid)) } returns introJob

        val activity = launchFromStartupRouting(uuid)

        val navController = navControllerOf(activity)
        assertEquals(R.id.connect_opportunity_home_fragment, navController.currentDestination?.id)
        assertEquals(R.id.connect_jobs_list_fragment, navController.previousBackStackEntry?.destination?.id)
    }

    @Test
    fun `a startup launch without an opportunity opens the opportunities list`() {
        val activity = launchFromStartupRouting(null)

        assertEquals(R.id.connect_jobs_list_fragment, navControllerOf(activity).currentDestination?.id)
    }

    @Test
    fun `a declined unlock on a startup launch restarts routing as the only screen in the task`() {
        declineUnlock()

        val activity = launchFromStartupRouting(uuid)

        val dispatch = ActivityAssertions.assertStarted(activity, DispatchActivity::class.java)
        assertTrue(dispatch.getBooleanExtra(DispatchActivity.EXTRA_PERSONAL_ID_UNLOCK_DECLINED, false))
        val taskRootFlags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        assertEquals(taskRootFlags, dispatch.flags and taskRootFlags)
        assertTrue(activity.isFinishing)
    }

    @Test
    fun `a startup prompt that closes without a decision offers to unlock again`() {
        dismissUnlockPrompt()

        val activity = launchFromStartupRouting(uuid)

        ActivityAssertions.assertStartedNothing(activity)
        assertFalse(activity.isFinishing)
        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.unlock_again_offer).visibility)
    }

    @Test
    fun `sync is hidden until PersonalID unlocks`() {
        dismissUnlockPrompt()
        val activity = launchFromStartupRouting(uuid)
        assertFalse(activity.isSyncMenuItemVisible())
        every { PersonalIdUnlocker.unlock(any(), any(), any(), any()) } answers {
            arg<ConnectActivityCompleteListener>(3).connectActivityComplete(true, null)
        }

        activity.findViewById<View>(R.id.unlock_again_button).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertTrue(activity.isSyncMenuItemVisible())
    }

    @Test
    fun `unlocking again after a dismissed startup prompt opens the opportunity's home`() {
        dismissUnlockPrompt()
        val activity = launchFromStartupRouting(uuid)
        every { PersonalIdUnlocker.unlock(any(), any(), any(), any()) } answers {
            arg<ConnectActivityCompleteListener>(3).connectActivityComplete(true, null)
        }

        activity.findViewById<View>(R.id.unlock_again_button).performClick()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(R.id.connect_opportunity_home_fragment, navControllerOf(activity).currentDestination?.id)
    }

    @Test
    fun `not now after a dismissed startup prompt restarts routing as declined`() {
        dismissUnlockPrompt()
        val activity = launchFromStartupRouting(uuid)

        activity.findViewById<View>(R.id.unlock_not_now_button).performClick()

        val dispatch = ActivityAssertions.assertStarted(activity, DispatchActivity::class.java)
        assertTrue(dispatch.getBooleanExtra(DispatchActivity.EXTRA_PERSONAL_ID_UNLOCK_DECLINED, false))
        assertTrue(activity.isFinishing)
        assertTrue(PersonalIdUnlocker.isDeclinedForSession)
    }

    @Test
    fun `back after a dismissed startup prompt exits and skips the prompt on the next launch`() {
        dismissUnlockPrompt()
        val activity = launchFromStartupRouting(uuid)

        activity.onBackPressedDispatcher.onBackPressed()

        ActivityAssertions.assertStartedNothing(activity)
        assertTrue(activity.isFinishing)
        assertTrue(PersonalIdUnlocker.isDeclinedForSession)
    }

    @Test
    fun `a declined unlock on a launch from outside the app restarts routing as the only screen in the task`() {
        declineUnlock()
        val intent =
            Intent(app, ConnectActivity::class.java).apply {
                putExtra(ConnectConstants.REDIRECT_ACTION, ConnectConstants.CCC_DEST_PAYMENTS)
                putExtra(ConnectConstants.OPPORTUNITY_UUID, uuid)
                putExtra(ConnectConstants.OPENED_FROM_NOTIFICATION_OR_INVITE, true)
            }

        val activity = Robolectric.buildActivity(ConnectActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        val dispatch = ActivityAssertions.assertStarted(activity, DispatchActivity::class.java)
        assertTrue(dispatch.getBooleanExtra(DispatchActivity.EXTRA_PERSONAL_ID_UNLOCK_DECLINED, false))
        val taskRootFlags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK
        assertEquals(taskRootFlags, dispatch.flags and taskRootFlags)
        assertTrue(activity.isFinishing)
    }

    @Test
    fun `an Opportunity Home whose opportunity no longer exists opens the opportunities list`() {
        every { ConnectJobUtils.getCompositeJob(eq("removed-uuid")) } returns null
        val intent =
            Intent(app, ConnectActivity::class.java)
                .putExtra(ConnectConstants.GO_TO_JOB_STATUS, true)
                .putExtra(ConnectConstants.OPPORTUNITY_UUID, "removed-uuid")

        val activity = Robolectric.buildActivity(ConnectActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(R.id.connect_jobs_list_fragment, navControllerOf(activity).currentDestination?.id)
    }

    @Test
    fun `a declined unlock on any other launch just closes Connect`() {
        declineUnlock()
        val intent =
            Intent(app, ConnectActivity::class.java).apply {
                putExtra(ConnectConstants.REDIRECT_ACTION, ConnectConstants.CCC_DEST_PAYMENTS)
                putExtra(ConnectConstants.OPPORTUNITY_UUID, uuid)
            }

        val activity = Robolectric.buildActivity(ConnectActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        ActivityAssertions.assertStartedNothing(activity)
        assertTrue(activity.isFinishing)
    }

    @Test
    fun `a startup unlock shows the Connect logo behind the prompt`() {
        holdUnlockPrompt()

        val activity = launchFromStartupRouting(uuid)

        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.startup_logo).visibility)
    }

    @Test
    fun `an unlock for a notification or invite link shows the Connect logo behind the prompt`() {
        holdUnlockPrompt()
        val intent =
            Intent(app, ConnectActivity::class.java).apply {
                putExtra(ConnectConstants.REDIRECT_ACTION, ConnectConstants.CCC_DEST_PAYMENTS)
                putExtra(ConnectConstants.OPPORTUNITY_UUID, uuid)
                putExtra(ConnectConstants.OPENED_FROM_NOTIFICATION_OR_INVITE, true)
            }

        val activity = Robolectric.buildActivity(ConnectActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.startup_logo).visibility)
    }

    @Test
    fun `an unlock opened from inside the app hides the Connect logo`() {
        holdUnlockPrompt()
        val intent =
            Intent(app, ConnectActivity::class.java).apply {
                putExtra(ConnectConstants.REDIRECT_ACTION, ConnectConstants.CCC_DEST_PAYMENTS)
                putExtra(ConnectConstants.OPPORTUNITY_UUID, uuid)
            }

        val activity = Robolectric.buildActivity(ConnectActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(View.GONE, activity.findViewById<View>(R.id.startup_logo).visibility)
    }

    @Test
    fun `the offer and its unlock button are reported`() {
        dismissUnlockPrompt()
        val activity = launchFromStartupRouting(uuid)
        verifyOfferReported(AnalyticsParamValue.USER_PROMPT_ACTION_SHOWN, AnalyticsParamValue.UNLOCK_SOURCE_STARTUP)
        holdUnlockPrompt()

        activity.findViewById<View>(R.id.unlock_again_button).performClick()

        verifyOfferReported(AnalyticsParamValue.USER_PROMPT_ACTION_ACCEPT, AnalyticsParamValue.UNLOCK_SOURCE_STARTUP)
        verify(exactly = 2) {
            PersonalIdUnlocker.unlock(any(), any(), AnalyticsParamValue.UNLOCK_SOURCE_STARTUP, any())
        }
    }

    @Test
    fun `not now on the offer is reported`() {
        dismissUnlockPrompt()
        val activity = launchFromStartupRouting(uuid)

        activity.findViewById<View>(R.id.unlock_not_now_button).performClick()

        verifyOfferReported(AnalyticsParamValue.USER_PROMPT_ACTION_SKIP, AnalyticsParamValue.UNLOCK_SOURCE_STARTUP)
    }

    @Test
    fun `back on an offer opened from a notification or invite is reported`() {
        dismissUnlockPrompt()
        val intent =
            Intent(app, ConnectActivity::class.java).apply {
                putExtra(ConnectConstants.REDIRECT_ACTION, ConnectConstants.CCC_DEST_PAYMENTS)
                putExtra(ConnectConstants.OPPORTUNITY_UUID, uuid)
                putExtra(ConnectConstants.OPENED_FROM_NOTIFICATION_OR_INVITE, true)
            }
        val activity = Robolectric.buildActivity(ConnectActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        activity.onBackPressedDispatcher.onBackPressed()

        verifyOfferReported(
            AnalyticsParamValue.USER_PROMPT_ACTION_CANCEL,
            AnalyticsParamValue.UNLOCK_SOURCE_NOTIFICATION_OR_INVITE,
        )
    }

    @Test
    fun `the opportunity refresh after an unlock shows a loading indicator until it finishes`() {
        lateinit var finishRefresh: ConnectActivityCompleteListener
        every { repository.retrieveOpportunitiesForJava(any()) } answers { finishRefresh = firstArg() }
        val intent =
            Intent(app, ConnectActivity::class.java)
                .putExtra(ConnectConstants.REDIRECT_ACTION, ConnectConstants.CCC_DEST_PAYMENTS)
                .putExtra(ConnectConstants.OPPORTUNITY_UUID, uuid)

        val activity = Robolectric.buildActivity(ConnectActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        assertEquals(View.VISIBLE, activity.findViewById<View>(R.id.loading_indicator).visibility)
        finishRefresh.connectActivityComplete(true, null)
        shadowOf(Looper.getMainLooper()).idle()
        assertEquals(R.id.connect_opportunity_home_fragment, navControllerOf(activity).currentDestination?.id)
    }

    private fun verifyOfferReported(
        action: String,
        source: String,
    ) = verify(exactly = 1) {
        FirebaseAnalyticsUtil.reportUserPromptEvent(
            AnalyticsParamValue.USER_PROMPT_TYPE_PERSONAL_ID_UNLOCK,
            action,
            source,
        )
    }

    private fun holdUnlockPrompt() {
        every { PersonalIdUnlocker.unlock(any(), any(), any(), any()) } returns Unit
    }

    private fun declineUnlock() {
        every { PersonalIdUnlocker.unlock(any(), any(), any(), any()) } answers {
            arg<ConnectActivityCompleteListener>(3).connectActivityComplete(false, null)
        }
    }

    private fun dismissUnlockPrompt() {
        every { PersonalIdUnlocker.unlock(any(), any(), any(), any()) } answers {
            arg<ConnectActivityCompleteListener>(3)
                .connectActivityComplete(false, PersonalIdUnlocker.PROMPT_DISMISSED)
        }
    }

    private fun launchFromStartupRouting(opportunityUuid: String?): ConnectActivity {
        val intent =
            Intent(app, ConnectActivity::class.java).apply {
                putExtra(ConnectConstants.FROM_STARTUP_ROUTING, true)
                if (opportunityUuid != null) {
                    putExtra(ConnectConstants.REDIRECT_ACTION, ConnectConstants.CCC_GENERIC_OPPORTUNITY)
                    putExtra(ConnectConstants.OPPORTUNITY_UUID, opportunityUuid)
                } else {
                    putExtra(ConnectConstants.REDIRECT_ACTION, ConnectConstants.CCC_DEST_OPPORTUNITY_LIST)
                }
            }
        val activity = Robolectric.buildActivity(ConnectActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()
        return activity
    }

    private fun navControllerOf(activity: ConnectActivity): NavController =
        (activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment_connect) as NavHostFragment)
            .navController

    private fun assertUnlockOpensConnectOpportunityHome(
        redirectAction: String,
        expectedTab: Int,
    ) {
        val navController = unlockWith(redirectAction)

        assertEquals(R.id.connect_opportunity_home_fragment, navController.currentDestination?.id)
        assertEquals(
            expectedTab,
            navController.currentBackStackEntry
                ?.arguments
                ?.getInt(ConnectDeliveryHomeFragment.TAB_POSITION, -1),
        )
        assertNull(navController.previousBackStackEntry)
    }

    /** Opens ConnectActivity on [redirectAction] and returns its nav controller once unlock has routed. */
    private fun unlockWith(redirectAction: String): NavController {
        val intent =
            Intent(app, ConnectActivity::class.java).apply {
                putExtra(ConnectConstants.REDIRECT_ACTION, redirectAction)
                putExtra(ConnectConstants.OPPORTUNITY_UUID, uuid)
            }
        val activity = Robolectric.buildActivity(ConnectActivity::class.java, intent).setup().get()
        shadowOf(Looper.getMainLooper()).idle()

        return (activity.supportFragmentManager.findFragmentById(R.id.nav_host_fragment_connect) as NavHostFragment)
            .navController
    }
}
