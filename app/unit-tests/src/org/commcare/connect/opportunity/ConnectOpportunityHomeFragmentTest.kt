package org.commcare.connect.opportunity

import android.graphics.drawable.Drawable
import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.appcompat.graphics.drawable.DrawerArrowDrawable
import androidx.appcompat.widget.Toolbar
import androidx.core.view.GravityCompat
import androidx.drawerlayout.widget.DrawerLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.button.MaterialButton
import io.mockk.clearMocks
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkConstructor
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.verify
import io.mockk.verifyOrder
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.StandardTestDispatcher
import org.commcare.AppUtils
import org.commcare.CommCareApp
import org.commcare.CommCareTestApplication
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.android.database.global.models.ApplicationRecord
import org.commcare.connect.core.db.ConnectJobUtils
import org.commcare.connect.core.launch.ConnectAppLauncher
import org.commcare.connect.core.launch.LaunchOutcome
import org.commcare.connect.core.repository.ConnectRepository
import org.commcare.connect.core.repository.DataState
import org.commcare.connect.core.repository.RefreshPolicy
import org.commcare.connect.core.ui.base.BaseConnectJobIntroTest
import org.commcare.connect.core.utils.ConnectAppUtils
import org.commcare.connect.core.viewmodel.AppInstallFailureRecovery
import org.commcare.connect.core.viewmodel.AppInstallState
import org.commcare.connect.core.viewmodel.AppInstallTarget
import org.commcare.connect.core.viewmodel.ConnectAppInstallViewModel
import org.commcare.connect.core.viewmodel.missingMedia
import org.commcare.connect.core.views.SemiCircleProgressBar
import org.commcare.connect.delivery.ConnectDeliveryDashboardFragment
import org.commcare.connect.delivery.ConnectDeliveryHomeFragment
import org.commcare.connect.learn.ConnectLearningProgressFragment
import org.commcare.dalvik.R
import org.commcare.engine.resource.AppInstallStatus
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.session.PersonalIdUserPreferences
import org.commcare.personalid.core.utils.ConnectDateUtils
import org.commcare.resources.model.MissingMediaException
import org.commcare.tasks.VerificationTask
import org.commcare.utils.coroutines.DispatcherProvider
import org.javarosa.core.util.SizeBoundUniqueVector
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.text.DateFormat
import java.util.Date
import java.util.concurrent.TimeUnit

@Config(application = CommCareTestApplication::class, sdk = [Build.VERSION_CODES.Q])
@RunWith(AndroidJUnit4::class)
class ConnectOpportunityHomeFragmentTest : BaseConnectJobIntroTest() {
    private lateinit var repository: ConnectRepository
    private val verificationDispatcher = StandardTestDispatcher()

    @Before
    override fun setUp() {
        super.setUp()
        repository = ConnectRepository.getInstance()
        stubMediaVerification(null)
        every { repository.getLearningProgress(any(), any(), any()) } returns emptyFlow()
        every { repository.getDeliveryProgress(any(), any(), any()) } returns emptyFlow()
        every { repository.shouldRefreshOpportunities(any()) } returns true
    }

    private fun openPage(args: Bundle? = null): ConnectOpportunityHomeFragment {
        activity.runOnUiThread { navController.navigate(R.id.connect_opportunity_home_fragment, args) }
        ShadowLooper.idleMainLooper()
        return navHostFragment.childFragmentManager.fragments
            .filterIsInstance<ConnectOpportunityHomeFragment>()
            .single()
    }

    @Test
    fun `an unaccepted opportunity opens on the job intro`() {
        job.status = ConnectJobRecord.STATUS_AVAILABLE

        openPage()

        navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>()
    }

    @Test
    fun `a learning opportunity opens on learn progress`() {
        job.status = ConnectJobRecord.STATUS_LEARNING

        openPage()

        navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>()
    }

    @Test
    fun `a delivering opportunity opens on the tab the link asked for`() {
        job.status = ConnectJobRecord.STATUS_DELIVERING

        openPage(
            Bundle().apply {
                putInt(ConnectDeliveryHomeFragment.TAB_POSITION, ConnectDeliveryHomeFragment.TAB_PAYMENT)
            },
        )

        val delivery = navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()
        assertEquals(
            ConnectDeliveryHomeFragment.TAB_PAYMENT,
            delivery.requireArguments().getInt(ConnectDeliveryHomeFragment.TAB_POSITION),
        )
    }

    @Test
    fun `a phase change swaps the surface in place`() {
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        val page = openPage()

        job.status = ConnectJobRecord.STATUS_LEARNING
        activity.runOnUiThread { page.onPhaseChanged() }
        ShadowLooper.idleMainLooper()

        navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>()
        assertEquals(R.id.connect_opportunity_home_fragment, navController.currentDestination?.id)
        assertEquals(1, page.childFragmentManager.fragments.size)
    }

    @Test
    fun `opening a learning opportunity reports the learn progress screen`() {
        job.status = ConnectJobRecord.STATUS_LEARNING

        openPage()

        verify(exactly = 1) {
            FirebaseAnalyticsUtil.reportScreenView(
                "fragment_connect_learning_progress",
                ConnectLearningProgressFragment::class.java.name,
            )
        }
    }

    @Test
    fun `a phase change reports each surface once`() {
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        val page = openPage()

        job.status = ConnectJobRecord.STATUS_LEARNING
        activity.runOnUiThread { page.onPhaseChanged() }
        ShadowLooper.idleMainLooper()

        verify(exactly = 1) {
            FirebaseAnalyticsUtil.reportScreenView("fragment_connect_job_intro", ConnectJobIntroFragment::class.java.name)
        }
        verify(exactly = 1) {
            FirebaseAnalyticsUtil.reportScreenView(
                "fragment_connect_learning_progress",
                ConnectLearningProgressFragment::class.java.name,
            )
        }
        verifyOrder {
            FirebaseAnalyticsUtil.reportScreenView("fragment_connect_job_intro", any())
            FirebaseAnalyticsUtil.reportScreenView("fragment_connect_learning_progress", any())
        }
    }

    @Test
    fun `resuming the activity reports the current surface again`() {
        job.status = ConnectJobRecord.STATUS_LEARNING
        openPage()

        activity.runOnUiThread { activityController.pause().stop() }
        ShadowLooper.idleMainLooper()
        activity.runOnUiThread { activityController.start().resume() }
        ShadowLooper.idleMainLooper()

        verify(exactly = 2) {
            FirebaseAnalyticsUtil.reportScreenView(
                "fragment_connect_learning_progress",
                ConnectLearningProgressFragment::class.java.name,
            )
        }
    }

    @Test
    fun `returning from a sub-destination reports the surface again`() {
        job.status = ConnectJobRecord.STATUS_DELIVERING
        openVisitsDetailAndReturn(openPage())

        verify(exactly = 2) {
            FirebaseAnalyticsUtil.reportScreenView(
                "fragment_connect_delivery_home",
                ConnectDeliveryHomeFragment::class.java.name,
            )
        }
    }

    private fun openVisitsDetailAndReturn(page: ConnectOpportunityHomeFragment) {
        activity.runOnUiThread {
            page.navigateFromOpportunityHost(
                ConnectOpportunityHomeFragmentDirections.actionConnectOpportunityHomeFragmentToConnectDeliveryVisitsDetailFragment(
                    "unit-1",
                ),
            )
        }
        ShadowLooper.idleMainLooper()
        activity.runOnUiThread { navController.popBackStack() }
        ShadowLooper.idleMainLooper()
    }

    @Test
    fun `a phase change while the page is stopped waits for the next resume`() {
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        val page = openPage()

        activity.runOnUiThread { activityController.pause().stop() }
        ShadowLooper.idleMainLooper()

        job.status = ConnectJobRecord.STATUS_LEARNING
        activity.runOnUiThread { page.onPhaseChanged() }
        ShadowLooper.idleMainLooper()

        activity.runOnUiThread { activityController.start().resume() }
        ShadowLooper.idleMainLooper()

        navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>()
    }

    @Test
    fun `returning from a sub-destination restores the surface`() {
        job.status = ConnectJobRecord.STATUS_DELIVERING
        val page = openPage()

        activity.runOnUiThread {
            page.navigateFromOpportunityHost(
                ConnectOpportunityHomeFragmentDirections.actionConnectOpportunityHomeFragmentToConnectDeliveryVisitsDetailFragment(
                    "unit-1",
                ),
            )
        }
        ShadowLooper.idleMainLooper()

        activity.runOnUiThread { navController.popBackStack() }
        ShadowLooper.idleMainLooper()

        val deliveryFragments =
            page.childFragmentManager.fragments.filterIsInstance<ConnectDeliveryHomeFragment>()
        assertEquals(1, deliveryFragments.size)
        assertEquals(R.id.connect_opportunity_home_fragment, navController.currentDestination?.id)
    }

    @Test
    fun `refresh reaches the surface being shown`() {
        job.status = ConnectJobRecord.STATUS_LEARNING
        val page = openPage()

        activity.runOnUiThread { page.refresh(true) }
        ShadowLooper.idleMainLooper()

        verify { repository.getLearningProgress(any(), true, any()) }
    }

    @Test
    fun `a page action is ignored once the page has been left`() {
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        val page = openPage()
        val directions =
            ConnectOpportunityHomeFragmentDirections.actionConnectOpportunityHomeFragmentToConnectLearnModulesBottomSheet()

        activity.runOnUiThread {
            page.navigateFromOpportunityHost(directions)
            page.navigateFromOpportunityHost(directions)
        }
        ShadowLooper.idleMainLooper()
        assertEquals(R.id.connect_learn_modules_bottom_sheet, navController.currentDestination?.id)

        activity.runOnUiThread { navController.popBackStack() }
        ShadowLooper.idleMainLooper()
        assertEquals(R.id.connect_opportunity_home_fragment, navController.currentDestination?.id)
    }

    @Test
    fun `a lock during an installed app's launch keeps the intro until the launch is over`() {
        val intro = startLaunchOfInstalledLearnApp()

        leaveAndReturnToScreen()

        assertSame(intro, navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>())
        assertEquals(AppInstallState.Launching, installViewModel().installState.value)
    }

    @Test
    fun `a failed launch moves the page on to the phase the job reached`() {
        startLaunchOfInstalledLearnApp()

        activity.runOnUiThread { installViewModel().clear() }
        ShadowLooper.idleMainLooper()

        navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>()
    }

    @Test
    fun `a launch cancelled with the screen's view leaves nothing in flight`() {
        startLaunchOfInstalledLearnApp()

        activity.runOnUiThread { navController.popBackStack() }
        ShadowLooper.idleMainLooper()

        assertEquals(AppInstallState.Idle, installViewModel().installState.value)
    }

    @Test
    fun `a finished download keeps the intro through the hand-off to verification`() {
        val introFragment = startLearnAppDownloadFromIntro()

        activity.runOnUiThread { installViewModel().reportSuccess(true) }
        ShadowLooper.idleMainLooper()

        assertSame(introFragment, navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>())
        assertEquals(AppInstallState.Verifying, installViewModel().installState.value)
        assertNull(shadowOf(activity).nextStartedActivity)
    }

    @Test
    fun `missing media fails the install on the page that started it`() {
        stubMediaVerification(missingMedia())
        val introFragment = startLearnAppDownloadFromIntro()

        activity.runOnUiThread { installViewModel().reportSuccess(true) }
        finishMediaVerification()

        assertSame(introFragment, navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>())
        assertEquals(
            AppInstallState.Failed(
                activity.getString(R.string.connect_app_media_missing),
                AppInstallFailureRecovery.None,
            ),
            installViewModel().installState.value,
        )
        assertNull(shadowOf(activity).nextStartedActivity)
        assertFalse(installViewModel().isInstalling)
    }

    @Test
    fun `tapping start on an installed app whose media never checked out checks it again before launching`() {
        mockkStatic(AppUtils::class)
        every { AppUtils.isAppInstalled(any()) } returns true
        every { AppUtils.getAppById(job.learnAppInfo.appId) } returns
            mockk<ApplicationRecord> { every { resourcesValidated() } returns false }
        mockkConstructor(ConnectAppLauncher::class)
        every { anyConstructed<ConnectAppLauncher>().start(any(), any(), any(), any(), any(), any()) } returns Job()
        every { repository.startLearning(any()) } returns flowOf(DataState.Success(Unit))
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        openPage()

        val cta =
            navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>().requireView().findViewById<MaterialButton>(
                R.id.cta_button,
            )
        activity.runOnUiThread { cta.performClick() }
        ShadowLooper.idleMainLooper()

        assertEquals(AppInstallState.Verifying, installViewModel().installState.value)
        verify(exactly = 0) { anyConstructed<ConnectAppLauncher>().start(any(), any(), any(), any(), any(), any()) }

        finishMediaVerification()

        assertEquals(AppInstallState.Launching, installViewModel().installState.value)
        verify(exactly = 1) { anyConstructed<ConnectAppLauncher>().start(any(), any(), any(), any(), any(), any()) }
    }

    @Test
    fun `an intro kept on screen by a failed install keeps its close icon`() {
        val introFragment = startLearnAppDownloadFromIntro()

        failAppInstall()

        assertEquals(ConnectJobRecord.STATUS_LEARNING, job.status)
        assertSame(introFragment, navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>())
        assertEquals(R.drawable.ic_connect_close, shadowOf(getNavigationIcon()).createdFromResId)
        assertEquals(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, getDrawerLockMode())
    }

    @Test
    fun `the sidebar is locked while an install runs and unlocked once it fails`() {
        mockkStatic(AppUtils::class)
        every { AppUtils.isAppInstalled(any()) } returns false
        mockkObject(ConnectAppUtils)
        every { ConnectAppUtils.downloadApp(any(), any()) } returns true
        job.status = ConnectJobRecord.STATUS_LEARNING
        openPageAtTaskBottom()
        val learningProgressFragment = navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>()
        val downloadLearnAppButton =
            learningProgressFragment
                .requireView()
                .findViewById<View>(R.id.learnProgressView)
                .findViewById<MaterialButton>(R.id.cta_button)

        activity.runOnUiThread { downloadLearnAppButton.performClick() }
        ShadowLooper.idleMainLooper()
        assertEquals(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, getDrawerLockMode())
        assertEquals(0f, (getNavigationIcon() as DrawerArrowDrawable).progress)

        failAppInstall()
        assertEquals(DrawerLayout.LOCK_MODE_UNLOCKED, getDrawerLockMode())
        assertEquals(0f, (getNavigationIcon() as DrawerArrowDrawable).progress)
    }

    @Test
    fun `a successful install unlocks the sidebar once the page moves on to learn`() {
        mockkConstructor(ConnectAppLauncher::class)
        every { anyConstructed<ConnectAppLauncher>().start(any(), any(), any(), any(), any(), any()) } answers {
            arg<ConnectAppLauncher.OutcomeCallback>(5).onOutcome(LaunchOutcome.Launched(alreadyLoggedIn = false))
            Job()
        }
        mockkObject(activity.coordinator)
        every { activity.coordinator.enterLaunchedApp(any()) } returns false
        startLearnAppDownloadFromIntro()

        activity.runOnUiThread { installViewModel().reportSuccess(true) }
        ShadowLooper.idleMainLooper()
        assertEquals(AppInstallState.Verifying, installViewModel().installState.value)
        assertEquals(R.drawable.ic_connect_close, shadowOf(getNavigationIcon()).createdFromResId)
        assertEquals(DrawerLayout.LOCK_MODE_LOCKED_CLOSED, getDrawerLockMode())

        finishMediaVerification()
        leaveAndReturnToScreen()

        navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>()
        assertEquals(AppInstallState.Idle, installViewModel().installState.value)
        assertEquals(0f, (getNavigationIcon() as DrawerArrowDrawable).progress)
        assertEquals(DrawerLayout.LOCK_MODE_UNLOCKED, getDrawerLockMode())
    }

    @Test
    fun `an install another screen started does not keep the page from showing a surface`() {
        installViewModel().launch(AppInstallTarget("other-app", true, "other-screen"))
        job.status = ConnectJobRecord.STATUS_LEARNING

        openPage()

        navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>()
    }

    @Test
    fun `opening a learning opportunity records it as the last accessed opportunity`() {
        job.status = ConnectJobRecord.STATUS_LEARNING

        openPage()

        assertEquals(job.jobUUID, PersonalIdUserPreferences.getLastAccessedOpportunityUuid())
    }

    @Test
    fun `a phase change out of the intro records the opportunity as last accessed`() {
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        val page = openPage()

        job.status = ConnectJobRecord.STATUS_LEARNING
        activity.runOnUiThread { page.onPhaseChanged() }
        ShadowLooper.idleMainLooper()

        assertEquals(job.jobUUID, PersonalIdUserPreferences.getLastAccessedOpportunityUuid())
    }

    @Test
    fun `opening an opportunity on its intro does not record it as last accessed`() {
        job.status = ConnectJobRecord.STATUS_AVAILABLE

        openPage()

        assertNull(PersonalIdUserPreferences.getLastAccessedOpportunityUuid())
    }

    @Test
    fun `opening an ended opportunity marks it seen ended`() {
        job.status = ConnectJobRecord.STATUS_DELIVERING
        job.setIsActive(false)

        openPage()

        assertTrue(PersonalIdUserPreferences.wasEndedOpportunitySeen(job.jobUUID))
    }

    @Test
    fun `opening a running opportunity clears an earlier seen ended mark`() {
        job.status = ConnectJobRecord.STATUS_DELIVERING
        PersonalIdUserPreferences.markEndedOpportunitySeen(job.jobUUID)

        openPage()

        assertFalse(PersonalIdUserPreferences.wasEndedOpportunitySeen(job.jobUUID))
    }

    /** The learn app is already on the device, and its launch never reports an outcome, so it stays in flight. */
    private fun startLaunchOfInstalledLearnApp(): ConnectJobIntroFragment {
        mockkStatic(AppUtils::class)
        every { AppUtils.isAppInstalled(any()) } returns true
        mockkConstructor(ConnectAppLauncher::class)
        every { anyConstructed<ConnectAppLauncher>().start(any(), any(), any(), any(), any(), any()) } returns Job()
        every { repository.startLearning(any()) } returns flowOf(DataState.Success(Unit))
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        openPage()

        val intro = navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>()
        val cta = intro.requireView().findViewById<MaterialButton>(R.id.cta_button)
        activity.runOnUiThread { cta.performClick() }
        ShadowLooper.idleMainLooper()

        assertEquals(ConnectJobRecord.STATUS_LEARNING, job.status)
        assertEquals(AppInstallState.Launching, installViewModel().installState.value)
        return intro
    }

    @Test
    fun `opening the page refreshes opportunities under the session and time policy`() {
        job.status = ConnectJobRecord.STATUS_LEARNING
        clearOpportunityListCalls()

        openPage()

        verify(exactly = 1) {
            repository.getOpportunities(false, RefreshPolicy.SESSION_AND_TIME_BASED())
        }
    }

    @Test
    fun `a fresh cache skips the refresh`() {
        job.status = ConnectJobRecord.STATUS_LEARNING
        every { repository.shouldRefreshOpportunities(any()) } returns false
        clearOpportunityListCalls()

        openPage()

        verify(exactly = 0) { repository.getOpportunities(any(), any()) }
        navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>()
    }

    @Test
    fun `a status change from the server swaps the surface`() {
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        val refreshed = refreshedJob(ConnectJobRecord.STATUS_LEARNING)
        val opportunities = MutableSharedFlow<DataState<List<ConnectJobRecord>>>(replay = 1)
        every { repository.getOpportunities(any(), any()) } returns opportunities
        val page = openPage()
        navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>()

        opportunities.tryEmit(DataState.Success(listOf(refreshed)))
        ShadowLooper.idleMainLooper()

        assertSame(refreshed, activity.activeJob)
        navHostFragment.opportunityHomeSurface<ConnectLearningProgressFragment>()
        assertEquals(1, page.childFragmentManager.fragments.size)
    }

    @Test
    fun `an extended opportunity redraws the surface it keeps`() {
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        val refreshed = refreshedJob(ConnectJobRecord.STATUS_AVAILABLE)
        refreshed.projectEndDate = Date(job.projectEndDate.time + TimeUnit.DAYS.toMillis(30))
        val opportunities = MutableSharedFlow<DataState<List<ConnectJobRecord>>>(replay = 1)
        every { repository.getOpportunities(any(), any()) } returns opportunities
        openPage()
        val intro = navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>()

        opportunities.tryEmit(DataState.Success(listOf(refreshed)))
        ShadowLooper.idleMainLooper()

        assertSame(intro, navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>())
        val expiry = intro.requireView().findViewById<TextView>(R.id.tv_expiry_value)
        assertEquals(ConnectDateUtils.formatDate(refreshed.projectEndDate, DateFormat.SHORT), expiry.text.toString())
    }

    @Test
    fun `an opportunity that ends during the refresh shows as ended on the delivery screen`() {
        job.status = ConnectJobRecord.STATUS_DELIVERING
        val refreshed = refreshedJob(ConnectJobRecord.STATUS_DELIVERING)
        refreshed.setIsActive(false)
        val opportunities = MutableSharedFlow<DataState<List<ConnectJobRecord>>>(replay = 1)
        every { repository.getOpportunities(any(), any()) } returns opportunities
        openPage()
        val delivery = navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()
        val endedMessage = activity.getString(R.string.connect_progress_warning_ended)
        assertNotEquals(endedMessage, deliveryDashboard(delivery).progressCardMessage())

        opportunities.tryEmit(DataState.Success(listOf(refreshed)))
        ShadowLooper.idleMainLooper()

        assertSame(delivery, navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>())
        assertEquals(endedMessage, deliveryDashboard(delivery).progressCardMessage())
        assertTrue(PersonalIdUserPreferences.wasEndedOpportunitySeen(job.jobUUID))
    }

    @Test
    fun `an extension while on the delivery screen shows the new end date and visit limit`() {
        job.status = ConnectJobRecord.STATUS_DELIVERING
        val refreshed = refreshedJob(ConnectJobRecord.STATUS_DELIVERING)
        refreshed.projectEndDate = Date(job.projectEndDate.time + TimeUnit.DAYS.toMillis(30))
        refreshed.maxVisits = job.maxVisits + 50
        val opportunities = MutableSharedFlow<DataState<List<ConnectJobRecord>>>(replay = 1)
        every { repository.getOpportunities(any(), any()) } returns opportunities
        openPage()
        val delivery = navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()

        opportunities.tryEmit(DataState.Success(listOf(refreshed)))
        ShadowLooper.idleMainLooper()

        assertSame(delivery, navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>())
        val dashboard = deliveryDashboard(delivery).requireView()
        val expiry = dashboard.findViewById<TextView>(R.id.delivery_expiry_value)
        assertEquals(ConnectDateUtils.formatDate(refreshed.projectEndDate, DateFormat.SHORT), expiry.text.toString())
        assertEquals(
            refreshed.maxVisits,
            dashboard.findViewById<SemiCircleProgressBar>(R.id.progress_card_semi_circle).max,
        )
    }

    @Test
    fun `a failed refresh keeps the cached surface`() {
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        every { repository.getOpportunities(any(), any()) } returns
            flowOf(DataState.Loading, DataState.Error(throwable = RuntimeException("offline")))

        openPage()

        assertSame(job, activity.activeJob)
        navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>()
    }

    @Test
    fun `resuming during a refresh does not start another`() {
        job.status = ConnectJobRecord.STATUS_LEARNING
        every { repository.getOpportunities(any(), any()) } returns MutableSharedFlow()
        clearOpportunityListCalls()
        openPage()

        activityController.pause().resume()
        ShadowLooper.idleMainLooper()

        verify(exactly = 1) { repository.getOpportunities(any(), any()) }
    }

    /** The dashboard is a ViewPager2 page, so it exists only once the pager has been laid out. */
    private fun deliveryDashboard(delivery: ConnectDeliveryHomeFragment): ConnectDeliveryDashboardFragment {
        val root = activity.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(1080, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(2400, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, 1080, 2400)
        ShadowLooper.idleMainLooper()
        return delivery.childFragmentManager.fragments
            .filterIsInstance<ConnectDeliveryDashboardFragment>()
            .single()
    }

    private fun ConnectDeliveryDashboardFragment.progressCardMessage(): String? =
        requireView()
            .takeIf { it.findViewById<View>(R.id.progress_card_info_message).visibility == View.VISIBLE }
            ?.findViewById<TextView>(R.id.progress_card_info_text)
            ?.text
            ?.toString()

    /** The Opportunity List the activity boots on fetches opportunities too. */
    private fun clearOpportunityListCalls() = clearMocks(repository, answers = false)

    /** The page reads the refreshed job back from storage, so storage hands back this copy. */
    private fun refreshedJob(status: Int): ConnectJobRecord =
        buildJob().also { refreshed ->
            refreshed.status = status
            mockkStatic(ConnectJobUtils::class)
            every { ConnectJobUtils.getCompositeJob(job.jobUUID) } returns refreshed
        }

    /** The learn app isn't on the device yet, so tapping Start learning starts its download, which stays in flight. */
    private fun startLearnAppDownloadFromIntro(): ConnectJobIntroFragment {
        mockkObject(ConnectAppUtils)
        every { ConnectAppUtils.downloadApp(any(), any()) } returns true
        every { repository.startLearning(any()) } returns flowOf(DataState.Success(Unit))
        job.status = ConnectJobRecord.STATUS_AVAILABLE
        openPageAtTaskBottom()

        val introFragment = navHostFragment.opportunityHomeSurface<ConnectJobIntroFragment>()
        val startLearningButton = introFragment.requireView().findViewById<MaterialButton>(R.id.cta_button)
        activity.runOnUiThread { startLearningButton.performClick() }
        ShadowLooper.idleMainLooper()
        return introFragment
    }

    /** Holds media verification on [verificationDispatcher] until [finishMediaVerification], then answers [problems]. */
    private fun stubMediaVerification(problems: SizeBoundUniqueVector<MissingMediaException>?) {
        mockkObject(DispatcherProvider)
        every { DispatcherProvider.io() } returns verificationDispatcher
        mockkStatic(VerificationTask::class)
        every { VerificationTask.findMissingMedia(null, null) } returns problems
        val learnApp = mockk<CommCareApp>(relaxed = true) { every { uniqueId } returns job.learnAppInfo.appId }
        installViewModel().seatedApp = { learnApp }
    }

    private fun finishMediaVerification() {
        verificationDispatcher.scheduler.advanceUntilIdle()
        ShadowLooper.idleMainLooper()
    }

    private fun leaveAndReturnToScreen() {
        activity.runOnUiThread { activityController.pause().stop() }
        ShadowLooper.idleMainLooper()
        activity.runOnUiThread { activityController.start().resume() }
        ShadowLooper.idleMainLooper()
    }

    private fun installViewModel(): ConnectAppInstallViewModel = ConnectAppInstallViewModel.of(activity)

    private fun openPageAtTaskBottom() {
        activity.runOnUiThread { activity.openOpportunityHomeAtTaskBottom() }
        ShadowLooper.idleMainLooper()
    }

    private fun failAppInstall() {
        activity.runOnUiThread { installViewModel().failUnknown(AppInstallStatus.UnknownFailure) }
        ShadowLooper.idleMainLooper()
    }

    private fun getNavigationIcon(): Drawable? = activity.findViewById<Toolbar>(R.id.toolbar).navigationIcon

    private fun getDrawerLockMode(): Int = activity.findViewById<DrawerLayout>(R.id.drawer_layout).getDrawerLockMode(GravityCompat.START)
}
