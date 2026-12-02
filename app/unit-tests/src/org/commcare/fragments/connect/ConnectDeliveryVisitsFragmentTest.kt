package org.commcare.fragments.connect

import android.os.Build
import android.os.Bundle
import android.view.View
import android.widget.TextView
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.fragment.NavHostFragment
import androidx.recyclerview.widget.RecyclerView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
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
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Robolectric tests for [ConnectDeliveryVisitsFragment], driven end to end: the job is seeded into
 * the real Connect database, deliveries arrive over the real networking stack from
 * [ConnectMockApiServer], and the payment unit cards are read through the tab they live in — down to
 * tapping one and asserting the visits it opens.
 */
@Config(application = CommCareTestApplication::class, sdk = [Build.VERSION_CODES.Q])
@RunWith(AndroidJUnit4::class)
class ConnectDeliveryVisitsFragmentTest {
    private lateinit var activity: ConnectActivity
    private lateinit var navHostFragment: NavHostFragment
    private lateinit var savedStatus: PersonalIdSessionManager.PersonalIdStatus
    private lateinit var job: ConnectJobRecord
    private val mockApi = ConnectMockApiServer()

    @Volatile
    private var deliveryProgressBody: String = "{}"

    private val visitDateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US)
    private val navController: NavController get() = navHostFragment.navController
    private val appContext get() = ApplicationProvider.getApplicationContext<CommCareTestApplication>()

    /** Each unit's own cap, so a unit can be exhausted without ending the job. */
    private val perUnitTotal = ConnectJobTestData.MAX_VISITS / ConnectJobTestData.PAYMENT_UNIT_COUNT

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

    @Test
    fun `a card is shown for each payment unit`() {
        val cards =
            getPaymentUnitCards(
                launchVisitsTab(buildDeliveryProgressJson(deliveries = buildApprovedDeliveriesJson(unit = 1, count = 2))),
            )

        assertEquals(ConnectJobTestData.PAYMENT_UNIT_COUNT, cards.size)
        assertEquals("Unit 1", cards[0].getTitleText())
        assertEquals("Unit 2", cards[1].getTitleText())
    }

    @Test
    fun `cards are listed by their payment unit's most recent visit with unvisited payment units last`() {
        val cards =
            getPaymentUnitCards(
                launchVisitsTab(buildDeliveryProgressJson(deliveries = buildApprovedDeliveriesJson(unit = 2, count = 1))),
            )

        assertEquals(listOf("Unit 2", "Unit 1"), cards.map { it.getTitleText() })
    }

    @Test
    fun `a card shows its payment unit's approved count out of its limit`() {
        val card =
            getPaymentUnitCards(
                launchVisitsTab(buildDeliveryProgressJson(deliveries = buildApprovedDeliveriesJson(unit = 1, count = 2))),
            )[0]

        assertEquals("2/$perUnitTotal", card.getCountText())
    }

    @Test
    fun `a payment unit without a limit shows only its approved count`() {
        job = seedDeliveryJob { it.paymentUnits.single { unit -> unit.name == "Unit 2" }.setMaxTotal(0) }

        val cards =
            getPaymentUnitCards(
                launchVisitsTab(buildDeliveryProgressJson(deliveries = buildApprovedDeliveriesJson(unit = 2, count = 3))),
            )

        assertEquals("3", cards.findCardWithTitle("Unit 2").getCountText())
        assertEquals("0/$perUnitTotal", cards.findCardWithTitle("Unit 1").getCountText())
    }

    @Test
    fun `the subtitle stays hidden while a payment unit has none`() {
        val card =
            getPaymentUnitCards(
                launchVisitsTab(buildDeliveryProgressJson(deliveries = buildApprovedDeliveriesJson(unit = 1, count = 2))),
            )[0]

        assertEquals(View.GONE, card.findViewById<View>(R.id.tvDeliverySubtitle).visibility)
    }

    @Test
    fun `each card counts only its own payment unit's deliveries`() {
        val cards =
            getPaymentUnitCards(
                launchVisitsTab(
                    buildDeliveryProgressJson(
                        deliveries =
                            buildApprovedDeliveriesJson(unit = 1, count = 2) +
                                buildApprovedDeliveriesJson(unit = 2, count = 3, startId = 50),
                    ),
                ),
            )

        assertEquals("2/$perUnitTotal", cards.findCardWithTitle("Unit 1").getCountText())
        assertEquals("3/$perUnitTotal", cards.findCardWithTitle("Unit 2").getCountText())
    }

    @Test
    fun `only approved deliveries count toward a payment unit's progress`() {
        val card =
            getPaymentUnitCards(
                launchVisitsTab(
                    buildDeliveryProgressJson(
                        deliveries =
                            buildApprovedDeliveriesJson(unit = 1, count = 2) +
                                buildDeliveriesJson(unit = 1, count = 4, status = "rejected", startId = 20) +
                                buildDeliveriesJson(unit = 1, count = 3, status = "pending", startId = 30),
                    ),
                ),
            )[0]

        assertEquals("2/$perUnitTotal", card.getCountText())
    }

    @Test
    fun `a payment unit that has reached its limit shows its full count`() {
        val card =
            getPaymentUnitCards(
                launchVisitsTab(
                    buildDeliveryProgressJson(deliveries = buildApprovedDeliveriesJson(unit = 1, count = perUnitTotal)),
                ),
            )[0]

        assertEquals("$perUnitTotal/$perUnitTotal", card.getCountText())
    }

    /**
     * Also covers the hosting: this tab sits two levels down inside Opportunity Home, so the current
     * destination is that page rather than a delivery home the generated action could start from.
     */
    @Test
    fun `tapping View Details opens that payment unit's visits and lists only its own deliveries`() {
        val visits =
            launchVisitsTab(
                buildDeliveryProgressJson(
                    deliveries =
                        buildApprovedDeliveriesJson(unit = 1, count = 2) +
                            buildApprovedDeliveriesJson(unit = 2, count = 3, startId = 50),
                ),
            )
        val unitTwoCard = getPaymentUnitCards(visits).findCardWithTitle("Unit 2")

        activity.runOnUiThread { unitTwoCard.findViewById<View>(R.id.btnViewDetails).performClick() }
        ShadowLooper.idleMainLooper()
        layOutHierarchy()

        assertEquals(
            R.id.connect_delivery_visits_detail_fragment,
            navController.currentDestination?.id,
        )
        assertEquals(
            appContext.getString(R.string.connect_visit_type_title, "Unit 2"),
            activity.supportActionBar?.title,
        )
        assertEquals(
            "only the tapped unit's visits are listed",
            listOf("Entity 50", "Entity 51", "Entity 52"),
            getVisitNamesOnDetailScreen(),
        )
    }

    @Test
    fun `tapping a card outside View Details stays on the visits tab`() {
        val visits = launchVisitsTab(buildDeliveryProgressJson(deliveries = buildApprovedDeliveriesJson(unit = 1, count = 2)))
        val destinationBeforeTap = navController.currentDestination?.id
        val unitOneCard = getPaymentUnitCards(visits).findCardWithTitle("Unit 1")

        activity.runOnUiThread { unitOneCard.performClick() }
        ShadowLooper.idleMainLooper()
        layOutHierarchy()

        assertEquals(destinationBeforeTap, navController.currentDestination?.id)
    }

    @Test
    fun `a payment unit with no visits shows the empty visits placeholder`() {
        openDetailForPaymentUnit(index = 1, deliveries = buildApprovedDeliveriesJson(unit = 1, count = 2))

        assertEquals(emptyList<String>(), getVisitNamesOnDetailScreen())
        assertEquals(View.VISIBLE, getDetailEmptyView().visibility)
        assertEquals(
            appContext.getString(R.string.connect_delivery_visits_empty),
            getDetailEmptyView().text.toString(),
        )
    }

    @Test
    fun `a payment unit with visits hides the empty visits placeholder`() {
        openDetailForPaymentUnit(index = 0, deliveries = buildApprovedDeliveriesJson(unit = 1, count = 2))

        assertEquals(View.GONE, getDetailEmptyView().visibility)
    }

    @Test
    fun `a filter with no matching visits shows the filter placeholder`() {
        openDetailForPaymentUnit(index = 0, deliveries = buildApprovedDeliveriesJson(unit = 1, count = 2))

        activity.runOnUiThread { getDetailView().findViewById<View>(R.id.rejectedFilterButton).performClick() }
        ShadowLooper.idleMainLooper()
        layOutHierarchy()

        assertEquals(emptyList<String>(), getVisitNamesOnDetailScreen())
        assertEquals(View.VISIBLE, getDetailEmptyView().visibility)
        assertEquals(
            appContext.getString(R.string.connect_delivery_visits_filter_empty),
            getDetailEmptyView().text.toString(),
        )
    }

    private fun openDetailForPaymentUnit(
        index: Int,
        deliveries: List<String>,
    ) {
        val card = getPaymentUnitCards(launchVisitsTab(buildDeliveryProgressJson(deliveries = deliveries)))[index]
        activity.runOnUiThread { card.findViewById<View>(R.id.btnViewDetails).performClick() }
        ShadowLooper.idleMainLooper()
        layOutHierarchy()
    }

    private fun getDetailView(): View =
        (navHostFragment.childFragmentManager.primaryNavigationFragment as ConnectDeliveryVisitsDetailFragment)
            .requireView()

    private fun getDetailEmptyView(): TextView = getDetailView().findViewById(R.id.delivery_list_empty)

    /**
     * Navigates to the delivery home tabs, answers the delivery-progress request the screen fires on
     * resume with [responseBody], then selects the Visits tab and returns it once laid out.
     */
    private fun launchVisitsTab(responseBody: String): ConnectDeliveryVisitsFragment {
        deliveryProgressBody = responseBody

        activity.setActiveJob(job)
        activity.runOnUiThread { navController.navigate(R.id.connect_opportunity_home_fragment) }
        ShadowLooper.idleMainLooper()

        awaitDeliverySync()
        layOutHierarchy()

        val home = navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()
        home
            .requireView()
            .findViewById<ViewPager2>(R.id.connect_delivery_home_view_pager)
            .setCurrentItem(ConnectDeliveryHomeFragment.TAB_VISITS, false)
        ShadowLooper.idleMainLooper()
        layOutHierarchy()

        val visits =
            home.childFragmentManager.fragments
                .filterIsInstance<ConnectDeliveryVisitsFragment>()
                .first()

        // The pass above instantiated the page; this one measures and positions the rows it created,
        // so the item views exist to assert on.
        layOutHierarchy()
        return visits
    }

    /**
     * The tab is a [androidx.viewpager2.widget.ViewPager2] page holding a
     * [RecyclerView], so neither the page nor its rows exist until the tree is measured.
     */
    private fun layOutHierarchy() {
        val root = activity.window.decorView
        root.measure(
            View.MeasureSpec.makeMeasureSpec(SCREEN_WIDTH_PX, View.MeasureSpec.EXACTLY),
            View.MeasureSpec.makeMeasureSpec(SCREEN_HEIGHT_PX, View.MeasureSpec.EXACTLY),
        )
        root.layout(0, 0, SCREEN_WIDTH_PX, SCREEN_HEIGHT_PX)
        ShadowLooper.idleMainLooper()
    }

    private fun getPaymentUnitCards(visits: ConnectDeliveryVisitsFragment): List<View> {
        val recycler = visits.requireView().findViewById<RecyclerView>(R.id.rvPaymentUnits)
        return (0 until recycler.childCount).map { recycler.getChildAt(it) }
    }

    private fun getVisitNamesOnDetailScreen(): List<String> {
        val detail =
            navHostFragment.childFragmentManager.primaryNavigationFragment
                as ConnectDeliveryVisitsDetailFragment
        val recycler = detail.requireView().findViewById<RecyclerView>(R.id.delivery_list)
        return (0 until recycler.childCount).map { index ->
            recycler
                .getChildAt(index)
                .findViewById<TextView>(R.id.delivery_item_name)
                .text
                .toString()
        }
    }

    private fun View.getTitleText(): String = findViewById<TextView>(R.id.tvDeliveryTitle).text.toString()

    private fun List<View>.findCardWithTitle(title: String): View = single { it.getTitleText() == title }

    private fun View.getCountText(): String = findViewById<TextView>(R.id.tvDeliveryCount).text.toString()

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
     * Waits for the delivery-progress response to be applied — the sync timestamp is written right
     * after the database write — then drains the main looper so the resulting UI update lands.
     */
    private fun awaitDeliverySync() {
        val syncKey = ConnectRepository.SYNC_KEY_DELIVERY_PREFIX + ConnectJobTestData.JOB_UUID
        val prefs = ConnectSyncPreferences.getInstance()
        val deadline = System.currentTimeMillis() + SYNC_TIMEOUT_MS

        while (prefs.getLastSyncTime(syncKey) == null) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("Delivery progress was never synced within ${SYNC_TIMEOUT_MS}ms")
            }
            ShadowLooper.idleMainLooper()
            Thread.sleep(POLL_INTERVAL_MS)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun buildDeliveryProgressJson(deliveries: List<String> = emptyList()): String =
        """{"deliveries": [${deliveries.joinToString(",")}]}"""

    private fun buildApprovedDeliveriesJson(
        unit: Int,
        count: Int,
        startId: Int = 1,
    ): List<String> = buildDeliveriesJson(unit, count, status = "approved", startId = startId)

    /** One visit per earlier day, so a unit can reach its total cap without hitting a daily cap. */
    private fun buildDeliveriesJson(
        unit: Int,
        count: Int,
        status: String,
        startId: Int = 1,
    ): List<String> =
        (0 until count).map { index ->
            val date = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -(index + 1)) }.time
            """
            {
                "id": ${startId + index},
                "visit_date": "${visitDateFormat.format(date)}",
                "status": "$status",
                "deliver_unit_name": "Unit $unit",
                "deliver_unit_slug": "unit-$unit",
                "entity_id": "entity-${startId + index}",
                "entity_name": "Entity ${startId + index}",
                "reason": "",
                "deliver_unit_slug_id": "unit-$unit"
            }
            """.trimIndent()
        }

    /**
     * Writes the opportunity through the real storage layer so the repository's cache read and the
     * tab both see the same record production would.
     */
    private fun seedDeliveryJob(configureJob: (ConnectJobRecord) -> Unit = {}): ConnectJobRecord {
        val seeded =
            ConnectJobTestData.job().apply {
                status = ConnectJobRecord.STATUS_DELIVERING
                configureJob(this)
            }
        ConnectJobUtils.storeJobs(appContext, listOf(seeded), true)
        return ConnectJobUtils.getCompositeJob(ConnectJobTestData.JOB_UUID)!!
    }

    /**
     * Writes a real user carrying a live Connect token so the progress call skips the SSO
     * round-trip. [ConnectDatabaseHelper.dbExists] has to be stubbed because it probes for the
     * on-disk connect db, which never exists under the in-memory test open helper.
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

    private companion object {
        const val DELIVERY_PROGRESS_PATH = "/delivery_progress"
        const val SYNC_TIMEOUT_MS = 10_000L
        const val POLL_INTERVAL_MS = 20L
        const val SCREEN_WIDTH_PX = 1080
        const val SCREEN_HEIGHT_PX = 1920
    }
}
