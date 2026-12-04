package org.commcare.fragments.connect

import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import android.widget.TextView
import androidx.annotation.StringRes
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.button.MaterialButton
import io.mockk.Runs
import io.mockk.every
import io.mockk.just
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import org.commcare.AppUtils
import org.commcare.CommCareTestApplication
import org.commcare.activities.connect.ConnectActivity
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.android.database.connect.models.ConnectUserRecord
import org.commcare.android.database.connect.models.PersonalIdSessionData
import org.commcare.connect.ConnectAppUtils
import org.commcare.connect.ConnectConstants
import org.commcare.connect.ConnectJobTestData
import org.commcare.connect.MessageManager
import org.commcare.connect.PersonalIdSessionManager
import org.commcare.connect.database.ConnectDatabaseHelper
import org.commcare.connect.database.ConnectJobUtils
import org.commcare.connect.database.ConnectUserDatabaseUtil
import org.commcare.connect.network.ConnectMockApiServer
import org.commcare.connect.opportunityHomeSurface
import org.commcare.connect.repository.ConnectRepository
import org.commcare.connect.repository.ConnectRequestManager
import org.commcare.connect.repository.DataState
import org.commcare.connect.viewmodel.ConnectAppInstallViewModel
import org.commcare.connect.viewmodel.ConnectLearningProgressViewModel
import org.commcare.dalvik.R
import org.commcare.engine.resource.AppInstallStatus
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.utils.coroutines.DispatcherProvider
import org.commcare.views.connect.ConnectSuccessFailureCard
import org.commcare.views.connect.ConnectSyncStatusCard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.Calendar
import java.util.Date

/**
 * Robolectric tests for [ConnectLearningProgressFragment]: verifies which state the screen renders
 * before any refresh lands, and drives the delivery CTA through a real click so the claim call,
 * local status update and navigation are all covered end to end.
 *
 * The claim request goes through the real networking stack against [ConnectMockApiServer]; the
 * seeded user carries a live Connect token so the call skips the SSO round-trip.
 */
@Config(application = CommCareTestApplication::class, sdk = [Build.VERSION_CODES.Q])
@RunWith(AndroidJUnit4::class)
class ConnectLearningProgressFragmentTest {
    private lateinit var activityController: ActivityController<ConnectActivity>
    private lateinit var activity: ConnectActivity
    private lateinit var navHostFragment: NavHostFragment
    private lateinit var savedStatus: PersonalIdSessionManager.PersonalIdStatus
    private val mockApi = ConnectMockApiServer()

    private val navController: NavController get() = navHostFragment.navController

    @Before
    fun setUp() {
        savedStatus = PersonalIdSessionManager.getInstance().status
        PersonalIdSessionManager.getInstance().status = PersonalIdSessionManager.PersonalIdStatus.LoggedIn
        seedConnectUser(ApplicationProvider.getApplicationContext())

        mockApi.start()
        ConnectRepository.resetInstance()
        ConnectRequestManager.cancelAll()

        mockkObject(DispatcherProvider)
        every { DispatcherProvider.io() } returns UnconfinedTestDispatcher()

        mockkStatic(MessageManager::class)
        every { MessageManager.retrieveMessages(any(), any()) } returns Unit

        mockkStatic(FirebaseAnalyticsUtil::class)
        every { FirebaseAnalyticsUtil.getNavControllerPageChangeLoggingListener() } returns mockk(relaxed = true)
        every { FirebaseAnalyticsUtil.reportCccApiClaimJob(any()) } just Runs
        every { FirebaseAnalyticsUtil.reportCccApiLearnProgress(any()) } just Runs

        mockkStatic(AppUtils::class)
        every { AppUtils.isAppInstalled(any()) } returns false

        mockkObject(ConnectAppUtils)
        every { ConnectAppUtils.downloadApp(any(), any()) } returns true

        // Pre-enqueue a response so the getOpportunities request made by the start destination
        // does not hang, then drain it so it doesn't sit ahead of later requests in the queue.
        mockApi.server.enqueue(MockResponse().setResponseCode(200).setBody("[]"))

        activityController =
            Robolectric
                .buildActivity(ConnectActivity::class.java)
                .create()
                .postCreate(null)
                .start()
                .resume()
        activity = activityController.get()
        navHostFragment =
            activity.supportFragmentManager
                .findFragmentById(R.id.nav_host_fragment_connect) as NavHostFragment

        mockApi.drainHttp()
        ShadowLooper.idleMainLooper()
    }

    @After
    fun tearDown() {
        PersonalIdSessionManager.getInstance().status = savedStatus
        mockApi.shutdown()
        unmockkAll()
    }

    @Test
    fun `learn complete state is shown before any refresh emission`() {
        val fragment = launch(ConnectJobTestData.job())
        val view = fragment.requireView()

        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.learnCompleteView).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.learnProgressView).visibility)
    }

    @Test
    fun `toolbar shows the opportunity name and keeps the sync button`() {
        val job = ConnectJobTestData.job()
        launch(job)
        ShadowLooper.idleMainLooper()

        assertEquals(job.title, activity.supportActionBar!!.title)
        assertTrue(activity.isSyncMenuItemVisible())
    }

    @Test
    fun `opening straight to learning progress keeps the opportunity name as the title`() {
        val job = seedLearningJob()
        mockApi.server.enqueue(MockResponse().setResponseCode(400).setBody("{}"))
        val intent =
            Intent(ApplicationProvider.getApplicationContext(), ConnectActivity::class.java).apply {
                putExtra(ConnectConstants.GO_TO_JOB_STATUS, true)
                putExtra(ConnectConstants.OPPORTUNITY_UUID, job.jobUUID)
            }

        val launched = Robolectric.buildActivity(ConnectActivity::class.java, intent).setup().get()
        ShadowLooper.idleMainLooper()
        mockApi.awaitRequest()

        assertEquals(job.title, launched.supportActionBar!!.title)
    }

    @Test
    fun `progress state is shown while learning is incomplete`() {
        val fragment =
            launch(ConnectJobTestData.job(completedModules = 1, assessmentScore = null))
        val view = fragment.requireView()

        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.learnProgressView).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.learnCompleteView).visibility)
    }

    @Test
    fun `progress state is shown when the assessment was failed`() {
        val fragment = launch(ConnectJobTestData.job(assessmentScore = 10))
        val view = fragment.requireView()

        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.learnProgressView).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.learnCompleteView).visibility)
    }

    @Test
    fun `tapping the progress cta downloads the learn app without leaving the screen`() {
        val fragment =
            launch(ConnectJobTestData.job(completedModules = 1, assessmentScore = null))

        val requestsBefore = mockApi.server.requestCount
        val ctaButton = learnProgressCta(fragment)
        activity.runOnUiThread { ctaButton.performClick() }
        ShadowLooper.idleMainLooper()

        verify { ConnectAppUtils.downloadApp(ConnectJobTestData.LEARN_APP_INSTALL_URL, any()) }
        assertEquals(
            "The install runs on the page, which does not navigate away",
            R.id.connect_opportunity_home_fragment,
            navController.currentDestination?.id,
        )
        assertCtaBarShowsDownload(fragment, R.id.learnProgressView, R.string.connect_downloading_learn)
        assertEquals("Progress CTA should not claim the job", requestsBefore, mockApi.server.requestCount)
    }

    @Test
    fun `tapping the cta claims the job and downloads the delivery app in place`() {
        val job = ConnectJobTestData.job()
        val fragment = launch(job)

        clickCta(fragment)
        val request = respondToClaim(responseCode = 200)

        assertEquals("POST", request.method)
        assertEquals("/api/opportunity/${job.jobUUID}/claim", request.path)
        assertEquals(ConnectJobRecord.STATUS_DELIVERING, job.status)
        assertEquals(
            ConnectJobRecord.STATUS_DELIVERING,
            ConnectJobUtils.getCompositeJob(job.jobUUID)?.status,
        )
        verify { ConnectAppUtils.downloadApp(ConnectJobTestData.DELIVERY_APP_INSTALL_URL, any()) }
        assertEquals(
            "The install runs on the page, which does not navigate away",
            R.id.connect_opportunity_home_fragment,
            navController.currentDestination?.id,
        )
        assertCtaBarShowsDownload(fragment, R.id.learnCompleteView, R.string.connect_downloading_delivery)
    }

    @Test
    fun `claiming swaps the page to the delivery surface when the delivery app is installed`() {
        every { AppUtils.isAppInstalled(ConnectJobTestData.DELIVERY_APP_ID) } returns true
        val job = ConnectJobTestData.job()
        val fragment = launch(job)

        clickCta(fragment)
        respondToClaim(responseCode = 200)

        assertEquals(R.id.connect_opportunity_home_fragment, navController.currentDestination?.id)
        assertEquals(ConnectJobRecord.STATUS_DELIVERING, job.status)
        navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()
    }

    @Test
    fun `a refresh landing while the claim is in flight does not stop the page swapping`() {
        every { AppUtils.isAppInstalled(ConnectJobTestData.DELIVERY_APP_ID) } returns true
        val fragment = launch(ConnectJobTestData.job())

        clickCta(fragment)
        refreshFrom(fragment, ConnectJobTestData.job())
        respondToClaim(responseCode = 200)

        assertEquals(ConnectJobRecord.STATUS_DELIVERING, activity.activeJob.status)
        navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()
    }

    @Test
    fun `a refresh landing after the claim does not put back the learning status`() {
        val fragment = launch(ConnectJobTestData.job())

        clickCta(fragment)
        respondToClaim(responseCode = 200)
        refreshFrom(fragment, ConnectJobTestData.job())

        assertEquals(ConnectJobRecord.STATUS_DELIVERING, activity.activeJob.status)
    }

    @Test
    fun `a refreshed opportunity is published to the page, not kept on this screen`() {
        val fragment = launch(ConnectJobTestData.job())
        val refreshed = ConnectJobTestData.job()
        refreshFrom(fragment, refreshed)

        assertSame(
            "the refreshed opportunity has to reach the page that resolves the surface",
            refreshed,
            activity.activeJob,
        )
    }

    @Test
    fun `a refresh saying an unclaimed job has ended keeps the learning surface`() {
        val fragment = launch(ConnectJobTestData.job())

        refreshFrom(fragment, ConnectJobTestData.job(endDate = "2020-01-01"))

        navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>()
    }

    @Test
    fun `a delivery launch that fails after the install moves the page on to delivery`() {
        val fragment = launch(ConnectJobTestData.job())
        clickCta(fragment)
        respondToClaim(responseCode = 200)

        activity.runOnUiThread {
            installViewModel().markLaunching()
            installViewModel().clear()
        }
        ShadowLooper.idleMainLooper()

        navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()
    }

    @Test
    fun `a refresh that leaves the job learning keeps the screen`() {
        val fragment = launch(ConnectJobTestData.job())

        refreshFrom(fragment, ConnectJobTestData.job())

        assertSame(fragment, navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>())
    }

    @Test
    fun `coming back once the delivery app has installed shows the delivery surface`() {
        val fragment = launch(ConnectJobTestData.job())
        refreshFrom(fragment, ConnectJobTestData.job())

        clickCta(fragment)
        respondToClaim(responseCode = 200)

        every { AppUtils.isAppInstalled(ConnectJobTestData.DELIVERY_APP_ID) } returns true
        installViewModel().clear()
        activity.runOnUiThread {
            activityController
                .pause()
                .stop()
                .start()
                .resume()
        }
        ShadowLooper.idleMainLooper()

        verify { ConnectAppUtils.downloadApp(ConnectJobTestData.DELIVERY_APP_INSTALL_URL, any()) }
        navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()
    }

    @Test
    fun `a failed delivery install keeps its failure on screen across a resume`() {
        val fragment = launch(ConnectJobTestData.job())
        failDeliveryInstallAfterClaim(fragment)

        activity.runOnUiThread {
            activityController
                .pause()
                .stop()
                .start()
                .resume()
        }
        ShadowLooper.idleMainLooper()

        assertSame(fragment, navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>())
        assertEquals(View.VISIBLE, learnCompleteFailureCard(fragment).visibility)
        assertTrue("the failure leaves a retry", learnCompleteCta(fragment).isEnabled)
    }

    @Test
    fun `dismissing a failed delivery install moves the page on to delivery`() {
        val fragment = launch(ConnectJobTestData.job())
        failDeliveryInstallAfterClaim(fragment)

        activity.runOnUiThread {
            learnCompleteFailureCard(fragment).findViewById<View>(R.id.success_failure_card_close).performClick()
        }
        ShadowLooper.idleMainLooper()

        navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()
    }

    @Test
    fun `retrying after a failed delivery install downloads again without claiming again`() {
        val fragment = launch(ConnectJobTestData.job())
        failDeliveryInstallAfterClaim(fragment)
        val requestsBefore = mockApi.server.requestCount
        assertTrue("the failure leaves a retry", learnCompleteCta(fragment).isEnabled)

        clickCta(fragment)

        verify(exactly = 2) { ConnectAppUtils.downloadApp(ConnectJobTestData.DELIVERY_APP_INSTALL_URL, any()) }
        assertEquals("the job is already claimed", requestsBefore, mockApi.server.requestCount)
        assertCtaBarShowsDownload(fragment, R.id.learnCompleteView, R.string.connect_downloading_delivery)
    }

    @Test
    fun `a failed install from one job does not show on another job's screen`() {
        val firstJobScreen = launch(ConnectJobTestData.job())
        failDeliveryInstallAfterClaim(firstJobScreen)

        val otherJob = ConnectJobTestData.job().apply { jobUUID = "job-uuid-learn-2" }
        val otherJobScreen = launch(otherJob)

        assertNotSame(firstJobScreen, otherJobScreen)
        assertFalse(otherJobScreen.holdsAppInstall)
        assertNotEquals(View.VISIBLE, learnCompleteFailureCard(otherJobScreen).visibility)
    }

    @Test
    fun `a failed claim shows the failure card, re-enables the cta and stays on the screen`() {
        val job = ConnectJobTestData.job()
        val fragment = launch(job)
        val ctaButton = learnCompleteCta(fragment)

        clickCta(fragment)
        assertEquals("CTA should be disabled while claiming", false, ctaButton.isEnabled)

        respondToClaim(responseCode = 400)

        val failureCard =
            fragment.requireView().findViewById<ConnectSuccessFailureCard>(
                R.id.learn_complete_failure_card,
            )
        assertEquals(View.VISIBLE, failureCard.visibility)
        assertEquals(
            activity.getString(R.string.recovery_unable_to_claim_opportunity),
            failureCard.messageText.toString(),
        )
        assertTrue("CTA should be re-enabled after a failure", ctaButton.isEnabled)
        assertEquals(
            "The install runs on the page, which does not navigate away",
            R.id.connect_opportunity_home_fragment,
            navController.currentDestination?.id,
        )
        assertEquals(ConnectJobRecord.STATUS_LEARNING, job.status)
    }

    @Test
    fun `a claim rejected because the opportunity is full says no paid visits are left`() {
        assertClaimFailureMessage(
            serverErrorCode = "OPPORTUNITY_FULL",
            expectedMessage = R.string.connect_opportunity_full_claim_error,
        )
    }

    @Test
    fun `a claim rejected because the opportunity has ended says it has ended`() {
        assertClaimFailureMessage(
            serverErrorCode = "OPPORTUNITY_ENDED",
            expectedMessage = R.string.connect_opportunity_ended_claim_error,
        )
    }

    /**
     * The sync card is the in-page equivalent of the action bar's sync, so the click has to make the
     * same learn-progress call and leave the card reporting the sync that landed.
     */
    @Test
    fun `tapping the sync card reloads learning progress and clears the warning`() {
        val job = seedLearningJob()
        val fragment = launch(job)
        val syncCard = fragment.requireView().findViewById<ConnectSyncStatusCard>(R.id.learn_progress_sync_card)

        // The launch refresh fails, so the card starts out warning about the sync it could not make.
        assertTrue("a failed refresh leaves the card warning", syncCard.state.warning)

        mockApi.server.enqueue(
            MockResponse().setResponseCode(200).setBody("""{"completed_modules": [], "assessments": []}"""),
        )
        activity.runOnUiThread { syncCard.performClick() }
        val request = mockApi.awaitRequest()

        assertEquals("/api/opportunity/${job.jobUUID}/learn_progress", request.path)
        assertEquals(
            activity.getString(R.string.connect_sync_successful),
            syncCard.findViewById<TextView>(R.id.sync_card_subtext).text.toString(),
        )
        assertEquals(
            activity.getString(R.string.connect_sync_card_press_to_sync),
            syncCard.findViewById<TextView>(R.id.sync_card_text).text.toString(),
        )
        assertFalse("a landed sync leaves no warning on the card", syncCard.state.warning)
    }

    /**
     * A successful learn-progress sync writes the opportunity and reads it back, so unlike the
     * failure the other tests drive, the job has to exist in the database.
     */
    private fun seedLearningJob(): ConnectJobRecord {
        val seeded = ConnectJobTestData.job(completedModules = 1, assessmentScore = null)
        ConnectJobUtils.storeJobs(ApplicationProvider.getApplicationContext(), listOf(seeded), true)
        return ConnectJobUtils.getCompositeJob(ConnectJobTestData.JOB_UUID)!!
    }

    private fun launch(job: ConnectJobRecord): ConnectLearningProgressFragment {
        activity.setActiveJob(job)
        // Pre-enqueue a 400 for getLearningProgress so it doesn't hang; a 400 error leaves the
        // seeded job state intact (the observer ignores DataState.Error updates to the job field).
        mockApi.server.enqueue(MockResponse().setResponseCode(400).setBody("{}"))
        activity.runOnUiThread {
            navController.navigate(R.id.connect_opportunity_home_fragment)
        }
        ShadowLooper.idleMainLooper()
        // getLearningProgress finishes on ConnectRequestManager's background scope, so the result
        // needs awaiting rather than a single drain; it also clears the request queue for the claim.
        mockApi.awaitRequest()
        ShadowLooper.idleMainLooper()
        return navHostFragment.opportunityHomeSurface()
    }

    /** Drive one successful refresh emission carrying [refreshed], the way the repository does. */
    private fun refreshFrom(
        fragment: ConnectLearningProgressFragment,
        refreshed: ConnectJobRecord,
    ) {
        val repository = mockk<ConnectRepository>(relaxed = true)
        every { repository.getLearningProgress(any(), any(), any()) } returns
            flowOf(DataState.Loading, DataState.Success(refreshed))
        val viewModel = learningViewModel(fragment)
        viewModel.repository = repository

        activity.runOnUiThread { fragment.refresh(true) }
        ShadowLooper.idleMainLooper()
        viewModel.repository = ConnectRepository.getInstance()
    }

    /** Claims the job, then has the installer report that the delivery app download failed. */
    private fun failDeliveryInstallAfterClaim(fragment: ConnectLearningProgressFragment) {
        clickCta(fragment)
        respondToClaim(responseCode = 200)
        activity.runOnUiThread { installViewModel().failUnknown(AppInstallStatus.UnknownFailure) }
        ShadowLooper.idleMainLooper()
        assertEquals(View.VISIBLE, learnCompleteFailureCard(fragment).visibility)
    }

    private fun learnCompleteFailureCard(fragment: ConnectLearningProgressFragment): View =
        fragment
            .requireView()
            .findViewById<View>(R.id.learnCompleteView)
            .findViewById(R.id.cta_failure_card)

    private fun installViewModel(): ConnectAppInstallViewModel =
        ViewModelProvider(
            activity,
            ViewModelProvider.AndroidViewModelFactory.getInstance(activity.application),
        )[ConnectAppInstallViewModel::class.java]

    /** The screen's own view model, so a test can swap the repository behind its refresh. */
    private fun learningViewModel(fragment: ConnectLearningProgressFragment): ConnectLearningProgressViewModel =
        ViewModelProvider(
            fragment,
            ViewModelProvider.AndroidViewModelFactory.getInstance(activity.application),
        )[ConnectLearningProgressViewModel::class.java]

    /** The claim writes its status onto the stored job, which the opportunity list would have saved. */
    private fun clickCta(fragment: ConnectLearningProgressFragment) {
        ConnectJobUtils.upsertJob(activity.activeJob)
        val ctaButton = learnCompleteCta(fragment)
        activity.runOnUiThread { ctaButton.performClick() }
        ShadowLooper.idleMainLooper()
    }

    /**
     * Both the progress and the complete view carry a [org.commcare.views.connect.ConnectCtaBar], so
     * the lookup is scoped to the complete view rather than resolved from the fragment root.
     */
    private fun learnCompleteCta(fragment: ConnectLearningProgressFragment): MaterialButton =
        fragment
            .requireView()
            .findViewById<View>(R.id.learnCompleteView)
            .findViewById(R.id.cta_button)

    /** The progress view's own CTA, scoped for the same reason as [learnCompleteCta]. */
    private fun learnProgressCta(fragment: ConnectLearningProgressFragment): MaterialButton =
        fragment
            .requireView()
            .findViewById<View>(R.id.learnProgressView)
            .findViewById(R.id.cta_button)

    /**
     * Asserts the action bar inside [learnViewId] has swapped its CTA for a running download
     * labelled [downloadingLabelResId].
     */
    private fun assertCtaBarShowsDownload(
        fragment: ConnectLearningProgressFragment,
        learnViewId: Int,
        downloadingLabelResId: Int,
    ) {
        val learnView = fragment.requireView().findViewById<View>(learnViewId)
        assertEquals(View.VISIBLE, learnView.findViewById<View>(R.id.cta_progress_ring).visibility)
        assertEquals(View.GONE, learnView.findViewById<View>(R.id.cta_button).visibility)
        assertEquals(
            activity.getString(downloadingLabelResId),
            learnView.findViewById<TextView>(R.id.cta_subtitle_text).text.toString(),
        )
    }

    private fun assertClaimFailureMessage(
        serverErrorCode: String,
        @StringRes expectedMessage: Int,
    ) {
        val fragment = launch(ConnectJobTestData.job())

        clickCta(fragment)
        respondToClaim(responseCode = 400, body = """{"error_code":"$serverErrorCode"}""")

        val failureCard =
            fragment.requireView().findViewById<ConnectSuccessFailureCard>(
                R.id.learn_complete_failure_card,
            )
        assertEquals(View.VISIBLE, failureCard.visibility)
        assertEquals(activity.getString(expectedMessage), failureCard.messageText.toString())
    }

    /**
     * Answers the pending claim request with [responseCode] and drains the response callback,
     * returning the request the fragment actually sent.
     */
    private fun respondToClaim(
        responseCode: Int,
        body: String = "{}",
    ): RecordedRequest {
        mockApi.server.enqueue(MockResponse().setResponseCode(responseCode).setBody(body))
        val request = mockApi.drainHttp()
        ShadowLooper.idleMainLooper()
        return request
    }

    /**
     * Writes a real user through the Connect storage layer so the learn-complete view can read the
     * learner name and the claim call finds a live token instead of making an SSO round-trip.
     * [ConnectDatabaseHelper.dbExists] has to be stubbed because it probes for the on-disk connect
     * db, which never exists under the in-memory test open helper.
     */
    private fun seedConnectUser(context: Context = activity) {
        mockkStatic(ConnectDatabaseHelper::class)
        every { ConnectDatabaseHelper.dbExists() } returns true

        val user =
            ConnectUserRecord(
                "1234567890",
                "test-user-id",
                "password",
                "Test User",
                "1234",
                Date(),
                null,
                false,
                PersonalIdSessionData.PIN,
                true,
            )
        user.updateConnectToken("test-token", tomorrow())
        ConnectUserDatabaseUtil.storeUser(user)
    }

    private fun tomorrow(): Date = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }.time
}
