package org.commcare.fragments.connect

import android.os.Bundle
import android.view.View
import androidx.fragment.app.Fragment
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ApplicationProvider
import androidx.viewpager2.widget.ViewPager2
import io.mockk.every
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import org.commcare.AppUtils
import org.commcare.CommCareTestApplication
import org.commcare.activities.connect.ConnectActivity
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.android.database.connect.models.ConnectUserRecord
import org.commcare.android.database.connect.models.PersonalIdSessionData
import org.commcare.connect.ConnectJobTestData
import org.commcare.connect.MessageManager
import org.commcare.connect.PersonalIdSessionManager
import org.commcare.connect.database.ConnectDatabaseHelper
import org.commcare.connect.database.ConnectJobUtils
import org.commcare.connect.database.ConnectUserDatabaseUtil
import org.commcare.connect.network.ConnectMockApiServer
import org.commcare.connect.opportunityHomeSurface
import org.commcare.connect.repository.ConnectRepository
import org.commcare.connect.repository.ConnectSyncPreferences
import org.commcare.dalvik.R
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.junit.After
import org.junit.Before
import org.robolectric.Robolectric
import org.robolectric.shadows.ShadowLooper
import java.util.Calendar
import java.util.Date

/**
 * Boots a real [ConnectActivity] over a delivering opportunity seeded into the real Connect database,
 * and serves the delivery-progress response from [ConnectMockApiServer] so delivery home tabs can be
 * driven end to end.
 */
abstract class BaseConnectDeliveryTabTest {
    protected lateinit var activity: ConnectActivity
    protected lateinit var navHostFragment: NavHostFragment
    protected lateinit var job: ConnectJobRecord
    protected val navController: NavController get() = navHostFragment.navController
    protected val appContext: CommCareTestApplication get() = ApplicationProvider.getApplicationContext()

    @Volatile
    private var deliveryProgressBody: String = "{}"

    private lateinit var savedStatus: PersonalIdSessionManager.PersonalIdStatus
    private val mockApi = ConnectMockApiServer()

    @Before
    fun setUp() {
        savedStatus = PersonalIdSessionManager.getInstance().status
        PersonalIdSessionManager.getInstance().status = PersonalIdSessionManager.PersonalIdStatus.LoggedIn
        mockApi.start()
        mockApi.server.dispatcher = createPathRoutingDispatcher()
        ConnectSyncPreferences.getInstance().clearAll()

        mockkStatic(MessageManager::class)
        every { MessageManager.retrieveMessages(any(), any()) } returns Unit

        mockkStatic(FirebaseAnalyticsUtil::class)
        every { FirebaseAnalyticsUtil.reportConnectTabChange(any(), any()) } returns Unit
        every { FirebaseAnalyticsUtil.getNavControllerPageChangeLoggingListener() } returns
            object : NavController.OnDestinationChangedListener {
                override fun onDestinationChanged(
                    controller: NavController,
                    destination: NavDestination,
                    arguments: Bundle?,
                ) = Unit
            }

        mockkStatic(AppUtils::class)
        every { AppUtils.isAppInstalled(any()) } returns false

        seedConnectUser()
        job = seedDeliveryJob()

        activity =
            Robolectric
                .buildActivity(ConnectActivity::class.java)
                .create()
                .postCreate(null)
                .start()
                .resume()
                .get()
        navHostFragment =
            activity.supportFragmentManager
                .findFragmentById(R.id.nav_host_fragment_connect) as NavHostFragment
    }

    @After
    fun tearDown() {
        PersonalIdSessionManager.getInstance().status = savedStatus
        mockApi.shutdown()
        unmockkAll()
    }

    /**
     * Navigates to the delivery home tabs, answers the delivery-progress request the screen fires on
     * resume with [progressBody], then selects the tab at [tabIndex] and returns it once laid out.
     */
    protected fun <T : Fragment> launchDeliveryTab(
        tabIndex: Int,
        tabClass: Class<T>,
        progressBody: String,
    ): T {
        deliveryProgressBody = progressBody

        activity.activeJob = job
        activity.runOnUiThread { navController.navigate(R.id.connect_opportunity_home_fragment) }
        ShadowLooper.idleMainLooper()

        awaitDeliverySync()
        measureAndLayOutHierarchy()

        val homeFragment = navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()
        homeFragment
            .requireView()
            .findViewById<ViewPager2>(R.id.connect_delivery_home_view_pager)
            .setCurrentItem(tabIndex, false)
        ShadowLooper.idleMainLooper()
        measureAndLayOutHierarchy()

        val tab =
            homeFragment.childFragmentManager.fragments
                .filterIsInstance(tabClass)
                .first()

        // The pass above instantiated the page; this one measures and positions the rows it created,
        // so the item views exist to assert on.
        measureAndLayOutHierarchy()
        return tab
    }

    /**
     * Delivery tabs are [ViewPager2] pages holding a [androidx.recyclerview.widget.RecyclerView], so
     * neither the page nor its rows exist until the tree is measured.
     */
    protected fun measureAndLayOutHierarchy() {
        val root = activity.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(SCREEN_WIDTH_PX, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(SCREEN_HEIGHT_PX, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, SCREEN_WIDTH_PX, SCREEN_HEIGHT_PX)
        ShadowLooper.idleMainLooper()
    }

    /**
     * Writes a delivering opportunity through the real storage layer so the repository's cache read and
     * the tab both see the same record production would.
     */
    protected fun seedDeliveryJob(
        paymentUnitDisplayNames: Map<Int, String> = emptyMap(),
        configureJob: (ConnectJobRecord) -> Unit = {},
    ): ConnectJobRecord {
        val seeded =
            ConnectJobTestData.job(paymentUnitDisplayNames = paymentUnitDisplayNames).apply {
                status = ConnectJobRecord.STATUS_DELIVERING
                configureJob(this)
            }
        ConnectJobUtils.storeJobs(appContext, listOf(seeded), true)
        return ConnectJobUtils.getCompositeJob(ConnectJobTestData.JOB_UUID)!!
    }

    /**
     * Writes a real user carrying a live Connect token so the progress call skips the SSO round-trip.
     * [ConnectDatabaseHelper.dbExists] has to be stubbed because it probes for the on-disk connect db,
     * which never exists under the in-memory test open helper.
     */
    private fun seedConnectUser() {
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
        user.updateConnectToken("test-token", getTomorrow())
        ConnectUserDatabaseUtil.storeUser(user)
    }

    private fun getTomorrow(): Date = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }.time

    /**
     * Answers by path so the opportunity-list sync the start destination fires cannot consume the
     * tab's response. An empty opportunities body is deliberate: a parsed empty list would prune the
     * seeded job out of the database.
     */
    private fun createPathRoutingDispatcher(): Dispatcher =
        object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body =
                    if (request.path?.endsWith(DELIVERY_PROGRESS_PATH) == true) {
                        deliveryProgressBody
                    } else {
                        ""
                    }
                return MockResponse().setResponseCode(200).setBody(body)
            }
        }

    /**
     * Waits until the delivery-progress response is stored and the job on the activity carries it.
     * Either the delivery sync or the opportunities refresh can be the one that publishes that job.
     */
    private fun awaitDeliverySync() {
        val deadline = System.currentTimeMillis() + SYNC_TIMEOUT_MS

        while (!isDeliverySyncApplied()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Delivery progress was never synced within ${SYNC_TIMEOUT_MS}ms")
            }
            ShadowLooper.idleMainLooper()
            Thread.sleep(POLL_INTERVAL_MS)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun isDeliverySyncApplied(): Boolean {
        val syncKey = ConnectRepository.SYNC_KEY_DELIVERY_PREFIX + ConnectJobTestData.JOB_UUID
        if (ConnectSyncPreferences.getInstance().getLastSyncTime(syncKey) == null) {
            return false
        }
        val storedJob = ConnectJobUtils.getCompositeJob(ConnectJobTestData.JOB_UUID) ?: return false
        val shownJob = activity.activeJob ?: return false
        return shownJob.deliveries.size == storedJob.deliveries.size &&
            shownJob.payments.size == storedJob.payments.size &&
            shownJob.paymentAccrued == storedJob.paymentAccrued
    }

    private companion object {
        const val DELIVERY_PROGRESS_PATH = "/delivery_progress"
        const val SYNC_TIMEOUT_MS = 10_000L
        const val POLL_INTERVAL_MS = 20L
        const val SCREEN_WIDTH_PX = 1080
        const val SCREEN_HEIGHT_PX = 1920
    }
}
