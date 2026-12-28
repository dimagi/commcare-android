package org.commcare.connect.delivery

import android.os.Build
import android.os.Bundle
import android.view.View
import android.view.ViewGroup
import android.widget.GridLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.navigation.NavController
import androidx.navigation.NavDestination
import androidx.navigation.fragment.NavHostFragment
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.color.MaterialColors
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import okhttp3.mockwebserver.Dispatcher
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.RecordedRequest
import org.commcare.AppUtils
import org.commcare.CommCareTestApplication
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.android.database.connect.models.ConnectPaymentUnitRecord
import org.commcare.android.database.connect.models.ConnectTaskRecord
import org.commcare.android.database.connect.models.ConnectUserRecord
import org.commcare.connect.core.db.ConnectJobTestData
import org.commcare.connect.core.db.ConnectJobUtils
import org.commcare.connect.core.network.ConnectMockApiServer
import org.commcare.connect.core.repository.ConnectRepository
import org.commcare.connect.core.repository.ConnectSyncPreferences
import org.commcare.connect.core.ui.ConnectActivity
import org.commcare.connect.core.utils.ConnectAppUtils
import org.commcare.connect.core.views.ConnectSyncStatusCard
import org.commcare.connect.core.views.SemiCircleProgressBar
import org.commcare.connect.opportunity.opportunityHomeSurface
import org.commcare.dalvik.R
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.db.ConnectDatabaseHelper
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.commcare.personalid.core.model.PersonalIdSessionData
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.personalid.messaging.MessageManager
import org.commcare.utils.coroutines.DispatcherProvider
import org.commcare.views.extensions.themeColor
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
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
 * Robolectric tests for [ConnectDeliveryDashboardFragment], driven end to end: the job is seeded
 * into the real Connect database, delivery progress arrives over the real networking stack from
 * [ConnectMockApiServer], and the dashboard is read through the tab it actually lives in.
 */
@Config(application = CommCareTestApplication::class, sdk = [Build.VERSION_CODES.Q])
@RunWith(AndroidJUnit4::class)
class ConnectDeliveryDashboardFragmentTest {
    private lateinit var activity: ConnectActivity
    private lateinit var navHostFragment: NavHostFragment
    private lateinit var savedStatus: PersonalIdSessionManager.PersonalIdStatus
    private lateinit var job: ConnectJobRecord
    private val mockApi = ConnectMockApiServer()

    @Volatile
    private var deliveryProgressBody: String = "{}"

    @Volatile
    private var deliveryProgressRequests: Int = 0

    private val visitDateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US)
    private val navController: NavController get() = navHostFragment.navController
    private val appContext get() = ApplicationProvider.getApplicationContext<CommCareTestApplication>()

    @Before
    fun setUp() {
        savedStatus = PersonalIdSessionManager.getInstance().status
        PersonalIdSessionManager.getInstance().status = PersonalIdSessionManager.PersonalIdStatus.LoggedIn
        mockApi.start()
        mockApi.server.dispatcher = pathRoutingDispatcher()
        ConnectSyncPreferences.getInstance().clearAll()

        mockkObject(DispatcherProvider)
        every { DispatcherProvider.io() } returns UnconfinedTestDispatcher()

        mockkStatic(MessageManager::class)
        every { MessageManager.retrieveMessages(any(), any()) } returns Unit

        mockkStatic(FirebaseAnalyticsUtil::class)
        every { FirebaseAnalyticsUtil.reportConnectTabChange(any(), any()) } returns Unit
        every { FirebaseAnalyticsUtil.reportHomeButtonClick(any()) } returns Unit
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

        // Seeded before the activity exists: the opportunity list screen syncs on resume and needs
        // a user in place, and the dashboard reads the job back out of the same database.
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
     * The layout names colour roles rather than colours, and an unresolved `?attr/` fails silently
     * at runtime rather than at build time, so the resolved values are asserted directly.
     */
    @Test
    fun `the dashboard resolves its colour roles from ConnectTheme`() {
        val view = launch(progressResponse()).requireView()

        assertEquals(
            ContextCompat.getColor(activity, R.color.cool_gray_800),
            view.findViewById<TextView>(R.id.delivery_job_title).currentTextColor,
        )
        assertEquals(
            ContextCompat.getColor(activity, R.color.cool_gray_900),
            view.findViewById<TextView>(R.id.delivery_expiry_value).currentTextColor,
        )
        assertEquals(
            ContextCompat.getColor(activity, R.color.connect_green),
            view.findViewById<TextView>(R.id.delivery_chip_label).currentTextColor,
        )
        assertEquals(
            "progress card content colour comes through the themed attribute",
            ContextCompat.getColor(activity, R.color.connect_dark_grey),
            view.findViewById<TextView>(R.id.progress_card_bar_label).currentTextColor,
        )
    }

    @Test
    fun `visit progress reflects the deliveries returned by the server`() {
        val dashboard = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 2)))
        val view = dashboard.requireView()

        assertEquals(
            activity.getString(R.string.connect_delivery_visit_progress_title),
            view.findViewById<TextView>(R.id.progress_card_title).text.toString(),
        )
        assertEquals(
            activity.getString(R.string.connect_delivery_daily_visits),
            view.findViewById<TextView>(R.id.progress_card_bar_label).text.toString(),
        )
        assertEquals(
            "2 of ${ConnectJobTestData.MAX_DAILY_VISITS}",
            view.findViewById<TextView>(R.id.progress_card_bar_count).text.toString(),
        )

        val semiCircle = view.findViewById<SemiCircleProgressBar>(R.id.progress_card_semi_circle)
        assertEquals(2, semiCircle.current)
        assertEquals(ConnectJobTestData.MAX_VISITS, semiCircle.max)
        assertEquals(
            activity.getString(R.string.connect_delivery_total_visits_completed),
            semiCircle.descriptionText.toString(),
        )
    }

    @Test
    fun `a job without a daily limit shows only today's overall visit count`() {
        job = seedDeliveryJob(maxDailyVisits = ConnectJobRecord.NO_DAILY_LIMIT)
        val view = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 3))).requireView()
        val overallBar = view.findViewById<View>(R.id.progress_card_overall_bar)

        assertEquals(View.VISIBLE, overallBar.visibility)
        assertEquals(activity.getString(R.string.connect_visits_completed_today), overallBar.getLabelText())
        assertEquals("3", overallBar.getCountText())
        assertEquals(View.GONE, overallBar.findViewById<View>(R.id.progress_card_linear_bar).visibility)
        assertEquals(View.GONE, overallBar.findViewById<View>(R.id.progress_card_bar_caption).visibility)
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.progress_card_breakdown).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.progress_card_info_message).visibility)
    }

    @Test
    fun `a job with a daily limit shows the overall daily visits row`() {
        val view = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 2))).requireView()
        val overallBar = view.findViewById<View>(R.id.progress_card_overall_bar)

        assertEquals(View.VISIBLE, overallBar.visibility)
        assertEquals(
            activity.getString(R.string.connect_delivery_daily_visits),
            overallBar.findViewById<TextView>(R.id.progress_card_bar_label).text.toString(),
        )
    }

    @Test
    fun `each payment unit shows its own daily progress`() {
        val dashboard = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 2)))
        val max = ConnectJobTestData.PAYMENT_UNIT_MAX_DAILY

        assertEquals(ConnectJobTestData.PAYMENT_UNIT_COUNT, getPaymentUnitRows(dashboard).size)

        val first = getPaymentUnitRows(dashboard)[0]
        assertEquals("Unit 1", first.getLabelText())
        assertEquals("2 of $max completed today", first.getCountText())
        assertEquals(View.VISIBLE, first.findViewById<View>(R.id.progress_card_linear_bar).visibility)
        assertEquals(getRemainingTodayText(max - 2), first.getCaptionText())

        val second = getPaymentUnitRows(dashboard)[1]
        assertEquals("Unit 2", second.getLabelText())
        assertEquals("0 of $max completed today", second.getCountText())
        assertEquals(getRemainingTodayText(max), second.getCaptionText())
    }

    @Test
    fun `a payment unit without a daily limit shows only today's count`() {
        job = seedDeliveryJob(paymentUnitMaxDailies = listOf(ConnectJobTestData.PAYMENT_UNIT_MAX_DAILY, null))
        val dashboard =
            launch(
                progressResponse(
                    deliveries = deliveriesToday(unit = 1, count = 1) + deliveriesToday(unit = 2, count = 4, startId = 50),
                ),
            )
        val rows = getPaymentUnitRows(dashboard)
        val withDailyLimit = rows.single { it.getLabelText() == "Unit 1" }
        val withoutDailyLimit = rows.single { it.getLabelText() == "Unit 2" }

        assertEquals(View.VISIBLE, withDailyLimit.findViewById<View>(R.id.progress_card_linear_bar).visibility)

        assertEquals("4 completed today", withoutDailyLimit.getCountText())
        assertEquals(View.GONE, withoutDailyLimit.findViewById<View>(R.id.progress_card_linear_bar).visibility)
        assertEquals(activity.getString(R.string.connect_delivery_no_daily_visit_target), withoutDailyLimit.getCaptionText())
        assertEquals(
            View.GONE,
            dashboard.requireView().findViewById<View>(R.id.progress_card_info_message).visibility,
        )
    }

    @Test
    fun `a payment unit near its total limit lowers its daily limit to the visits it has left`() {
        val dashboard = launch(progressResponse(deliveries = deliveriesOnPastDays(unit = 1, count = 17)))
        val nearTotal = getPaymentUnitRows(dashboard)[0]

        assertEquals("0 of 3 completed today", nearTotal.getCountText())
        assertEquals(getRemainingTodayText(3), nearTotal.getCaptionText())
    }

    @Test
    fun `a payment unit with no visits left today shows today's count with no bar`() {
        val perUnitTotal = ConnectJobTestData.MAX_VISITS / ConnectJobTestData.PAYMENT_UNIT_COUNT
        val dashboard =
            launch(
                progressResponse(
                    deliveries =
                        deliveriesOnPastDays(unit = 1, count = perUnitTotal) +
                            deliveriesToday(unit = 1, count = 2, startId = 100),
                ),
            )
        val exhausted = getPaymentUnitRows(dashboard)[0]

        assertEquals("2 completed today", exhausted.getCountText())
        assertEquals(View.GONE, exhausted.findViewById<View>(R.id.progress_card_linear_bar).visibility)
        assertEquals(getRemainingTodayText(0), exhausted.getCaptionText())
    }

    @Test
    fun `a job near its total limit lowers its overall daily limit to the visits it has left`() {
        val view =
            launch(
                progressResponse(
                    deliveries =
                        deliveriesOnPastDays(unit = 1, count = 18) +
                            deliveriesOnPastDays(unit = 2, count = 18, startId = 100),
                ),
            ).requireView()
        val overallBar = view.findViewById<View>(R.id.progress_card_overall_bar)

        assertEquals("0 of 4", overallBar.getCountText())
        assertEquals(getRemainingTodayText(4), overallBar.getCaptionText())
    }

    @Test
    fun `a single payment unit shows no breakdown below the overall daily visits row`() {
        job = seedDeliveryJob(paymentUnitMaxDailies = listOf(ConnectJobTestData.PAYMENT_UNIT_MAX_DAILY))
        val view = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 1))).requireView()

        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.progress_card_overall_bar).visibility)
        assertEquals(View.GONE, view.findViewById<View>(R.id.progress_card_breakdown).visibility)
    }

    @Test
    fun `three payment units are all shown without a toggle`() {
        job = seedDeliveryJob(paymentUnitMaxDailies = listOf(2, 2, null))
        val dashboard = launch(progressResponse())

        assertEquals(3, getPaymentUnitRows(dashboard).size)
        assertEquals(View.GONE, getBreakdownToggle(dashboard).visibility)
    }

    @Test
    fun `more than three payment units collapse behind a toggle`() {
        job = seedDeliveryJob(paymentUnitMaxDailies = listOf(2, null, 2, null, 2))
        val dashboard = launch(progressResponse())
        val toggle = getBreakdownToggle(dashboard)

        assertEquals(listOf("Unit 1", "Unit 2", "Unit 3"), getPaymentUnitRows(dashboard).map { it.getLabelText() })
        assertEquals(View.VISIBLE, toggle.visibility)
        assertEquals("Show 2 more", toggle.text.toString())

        activity.runOnUiThread { toggle.performClick() }
        ShadowLooper.idleMainLooper()

        assertEquals(5, getPaymentUnitRows(dashboard).size)
        assertEquals("Show less", toggle.text.toString())
    }

    @Test
    fun `payment units are listed by their most recent visit with unvisited units last`() {
        job = seedDeliveryJob(paymentUnitMaxDailies = listOf(2, 2, 2, 2))
        val dashboard =
            launch(
                progressResponse(
                    deliveries =
                        listOf(
                            deliveryJson(id = 1, unit = 2, date = getDateDaysAgo(3)),
                            deliveryJson(id = 2, unit = 4, date = getDateDaysAgo(1)),
                        ),
                ),
            )
        val expectedOrder = listOf("Unit 4", "Unit 2", "Unit 1", "Unit 3")

        activity.runOnUiThread { getBreakdownToggle(dashboard).performClick() }
        ShadowLooper.idleMainLooper()

        assertEquals(expectedOrder, getPaymentUnitRows(dashboard).map { it.getLabelText() })
        assertEquals(expectedOrder, halfCards(dashboard).drop(1).map { it.titleText.toString() })
    }

    /**
     * The sync card is the in-page equivalent of the action bar's sync, so the click has to make the
     * same delivery-progress call and land its result on the figures.
     */
    @Test
    fun `tapping the sync card refreshes delivery progress`() {
        val dashboard = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 1)))
        val view = dashboard.requireView()
        val syncCard = view.findViewById<ConnectSyncStatusCard>(R.id.delivery_sync_card)

        assertTrue("The sync card invites a tap", syncCard.isClickable)

        val requestsBefore = deliveryProgressRequests
        deliveryProgressBody = progressResponse(deliveries = deliveriesToday(unit = 1, count = 3))
        activity.runOnUiThread { syncCard.performClick() }
        // The response is applied on the IO dispatcher before it reaches the main looper, so the
        // refreshed figures are waited for rather than assumed to have landed.
        idleUntil("The tapped sync never refreshed the delivery figures") {
            view.findViewById<SemiCircleProgressBar>(R.id.progress_card_semi_circle).current == 3
        }

        assertEquals("The tap asks for delivery progress", requestsBefore + 1, deliveryProgressRequests)
        assertEquals(
            "3 of ${ConnectJobTestData.MAX_DAILY_VISITS}",
            view.findViewById<TextView>(R.id.progress_card_bar_count).text.toString(),
        )
        assertEquals(3, view.findViewById<SemiCircleProgressBar>(R.id.progress_card_semi_circle).current)
        verify(exactly = 1) {
            FirebaseAnalyticsUtil.reportHomeButtonClick(AnalyticsParamValue.CONNECT_SYNC_CARD)
        }
    }

    @Test
    fun `tapping the task card opens the task and reports the tap`() {
        val dashboard =
            launch(
                progressResponse(
                    deliveries = deliveriesToday(unit = 1, count = 1),
                    assignedTasks = listOf(assignedTaskJson()),
                ),
            )
        val taskCard = dashboard.requireView().findViewById<View>(R.id.delivery_task_card)

        mockkObject(ConnectAppUtils)
        every { ConnectAppUtils.downloadApp(any(), any()) } returns true

        assertTrue("The pending task is shown", taskCard.isVisible)
        activity.runOnUiThread { taskCard.performClick() }
        ShadowLooper.idleMainLooper()

        verify(exactly = 1) {
            FirebaseAnalyticsUtil.reportHomeButtonClick(AnalyticsParamValue.CONNECT_TASK_CARD)
        }
        verify(exactly = 1) { ConnectAppUtils.downloadApp(any(), any()) }
    }

    @Test
    fun `the total earnings card comes first followed by a card per payment unit`() {
        val dashboard = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 2)))
        val cards = halfCards(dashboard)

        assertEquals(ConnectJobTestData.PAYMENT_UNIT_COUNT + 1, cards.size)
        assertEquals(
            activity.getString(R.string.connect_delivery_total_earnings),
            cards[0].titleText.toString(),
        )
        assertEquals("Unit 1", cards[1].titleText.toString())
        assertEquals("Unit 2", cards[2].titleText.toString())
    }

    @Test
    fun `payment units show their display name, falling back to their name`() {
        job = seedDeliveryJob(paymentUnitDisplayNames = mapOf(1 to "Household visit"))
        val dashboard = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 2)))
        val cards = halfCards(dashboard)

        assertEquals(listOf("Household visit", "Unit 2"), getPaymentUnitRows(dashboard).map { it.getLabelText() })
        assertEquals("Household visit", cards[1].titleText.toString())
        assertEquals("Unit 2", cards[2].titleText.toString())
    }

    @Test
    fun `payment unit cards count only their own deliveries`() {
        val dashboard =
            launch(
                progressResponse(
                    deliveries = deliveriesToday(unit = 1, count = 2) + deliveriesToday(unit = 2, count = 1, startId = 50),
                ),
            )
        val cards = halfCards(dashboard)

        assertEquals("2", cards.single { it.titleText.toString() == "Unit 1" }.valueText.toString())
        assertEquals("1", cards.single { it.titleText.toString() == "Unit 2" }.valueText.toString())
    }

    @Test
    fun `the total earnings card shows the accrued payment`() {
        val dashboard = launch(progressResponse(paymentAccrued = 1700))
        val earnings = halfCards(dashboard).first()

        assertEquals("₹1,700", earnings.valueText.toString())
        assertEquals(View.INVISIBLE, earnings.findViewById<View>(R.id.info_card_subtitle_text).visibility)
    }

    @Test
    fun `cards sit the same distance apart across a row as between rows`() {
        val dashboard = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 1)))
        val cards = halfCards(dashboard)
        val expectedGap = activity.resources.getDimensionPixelSize(R.dimen.connect_space_lg)

        assertEquals("gap across a row", expectedGap, cards[1].left - cards[0].right)
        assertEquals("gap between rows", expectedGap, cards[2].top - cards[0].bottom)
    }

    @Test
    fun `the cards are not clickable and tapping one navigates nowhere`() {
        val dashboard = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 1)))
        val unitCard = halfCards(dashboard)[1]

        assertFalse("Payment unit cards are read-only", unitCard.isClickable)

        activity.runOnUiThread { unitCard.performClick() }
        ShadowLooper.idleMainLooper()

        assertEquals(R.id.connect_opportunity_home_fragment, navController.currentDestination?.id)
    }

    @Test
    fun `no warning is shown while the worker can still earn`() {
        val dashboard = launch(progressResponse(deliveries = deliveriesToday(unit = 1, count = 1)))
        val view = dashboard.requireView()

        assertEquals(View.GONE, view.findViewById<View>(R.id.progress_card_info_message).visibility)
        assertEquals(accentColor(), halfCards(dashboard)[1].valueTextColor())
    }

    @Test
    fun `an ended job warns that the job has ended and grays the figures`() {
        val dashboard = launch(progressResponse(endDate = "2020-01-01"))
        val view = dashboard.requireView()

        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.progress_card_info_message).visibility)
        assertEquals(
            activity.getString(R.string.connect_progress_warning_ended),
            view.findViewById<TextView>(R.id.progress_card_info_text).text.toString(),
        )
        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.progress_card_info_icon).visibility)
        assertEquals(disabledColor(), halfCards(dashboard)[1].valueTextColor())
    }

    @Test
    fun `a suspended user grays the figures`() {
        val dashboard = launch(progressResponse(suspended = true))
        val view = dashboard.requireView()

        assertEquals(
            activity.getString(R.string.user_suspended),
            view.findViewById<TextView>(R.id.progress_card_info_text).text.toString(),
        )
        assertEquals(disabledColor(), halfCards(dashboard)[1].valueTextColor())
    }

    @Test
    fun `one unit at its daily limit grays only that unit's card`() {
        val dashboard =
            launch(
                progressResponse(
                    deliveries = deliveriesToday(unit = 1, count = ConnectJobTestData.PAYMENT_UNIT_MAX_DAILY),
                ),
            )
        val view = dashboard.requireView()
        val cards = halfCards(dashboard)

        assertEquals(View.VISIBLE, view.findViewById<View>(R.id.progress_card_info_message).visibility)
        assertTrue(
            "Warning should name the exhausted unit",
            view.findViewById<TextView>(R.id.progress_card_info_text).text.contains("Unit 1"),
        )
        assertEquals("total earnings", accentColor(), cards[0].valueTextColor())
        assertEquals("exhausted unit", disabledColor(), cards[1].valueTextColor())
        assertEquals("unit with visits left", accentColor(), cards[2].valueTextColor())
        assertEquals(
            "daily visit count on the progress card stays live",
            accentColor(),
            view.findViewById<TextView>(R.id.progress_card_bar_count).currentTextColor,
        )
    }

    @Test
    fun `a unit out of visits for good grays only that unit's card`() {
        val perUnitTotal = ConnectJobTestData.MAX_VISITS / ConnectJobTestData.PAYMENT_UNIT_COUNT
        val dashboard =
            launch(progressResponse(deliveries = deliveriesOnPastDays(unit = 1, count = perUnitTotal)))
        val cards = halfCards(dashboard)

        assertEquals(perUnitTotal.toString(), cards[1].valueText.toString())
        assertEquals("exhausted unit", disabledColor(), cards[1].valueTextColor())
        assertEquals("unit with visits left", accentColor(), cards[2].valueTextColor())
    }

    @Test
    fun `every unit at its daily limit grays the figures`() {
        val perUnit = ConnectJobTestData.PAYMENT_UNIT_MAX_DAILY
        val dashboard =
            launch(
                progressResponse(
                    deliveries =
                        deliveriesToday(unit = 1, count = perUnit) +
                            deliveriesToday(unit = 2, count = perUnit, startId = 50),
                ),
            )

        assertEquals(
            View.VISIBLE,
            dashboard.requireView().findViewById<View>(R.id.progress_card_info_message).visibility,
        )
        assertEquals(disabledColor(), halfCards(dashboard)[1].valueTextColor())
    }

    /**
     * Navigates to the delivery home tabs, answers the delivery-progress request the screen fires on
     * resume with [responseBody], and returns the dashboard tab once it has re-rendered.
     */
    private fun launch(responseBody: String): ConnectDeliveryDashboardFragment {
        deliveryProgressBody = responseBody

        activity.setActiveJob(job)
        activity.runOnUiThread {
            navController.navigate(R.id.connect_opportunity_home_fragment)
        }
        ShadowLooper.idleMainLooper()

        awaitDeliverySync()
        layOutHierarchy()

        val home = navHostFragment.opportunityHomeSurface<ConnectDeliveryHomeFragment>()
        val dashboard =
            home.childFragmentManager.fragments
                .filterIsInstance<ConnectDeliveryDashboardFragment>()
                .first()

        // The first pass instantiates the page; this one measures and positions the view it created,
        // so tests can assert on real bounds.
        layOutHierarchy()
        return dashboard
    }

    /**
     * The dashboard is a [androidx.viewpager2.widget.ViewPager2] page, so it is only instantiated
     * once the pager has been measured and laid out.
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

    /**
     * Answers by path so the opportunity-list sync the start destination fires cannot consume the
     * dashboard's response. An empty opportunities body is deliberate: a parsed empty list would
     * prune the seeded job out of the database.
     */
    private fun pathRoutingDispatcher(): Dispatcher =
        object : Dispatcher() {
            override fun dispatch(request: RecordedRequest): MockResponse {
                val body =
                    if (request.path?.endsWith(DELIVERY_PROGRESS_PATH) == true) {
                        deliveryProgressRequests++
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
        idleUntil("Delivery progress was never synced") { prefs.getLastSyncTime(syncKey) != null }
    }

    /**
     * Drains the main looper until [condition] holds, bounded so a response that never arrives
     * fails with [description] rather than hanging.
     */
    private fun idleUntil(
        description: String,
        condition: () -> Boolean,
    ) {
        val deadline = System.currentTimeMillis() + SYNC_TIMEOUT_MS

        while (!condition()) {
            if (System.currentTimeMillis() > deadline) {
                throw AssertionError("$description within ${SYNC_TIMEOUT_MS}ms")
            }
            ShadowLooper.idleMainLooper()
            Thread.sleep(POLL_INTERVAL_MS)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun halfCards(dashboard: ConnectDeliveryDashboardFragment): List<ConnectInfoHalfCard> {
        val grid = dashboard.requireView().findViewById<GridLayout>(R.id.delivery_progress_grid)
        return (0 until grid.childCount).map { index ->
            grid.getChildAt(index) as ConnectInfoHalfCard
        }
    }

    private fun getPaymentUnitRows(dashboard: ConnectDeliveryDashboardFragment): List<View> {
        val rows = dashboard.requireView().findViewById<ViewGroup>(R.id.progress_card_breakdown_rows)
        return (0 until rows.childCount).map { rows.getChildAt(it) }
    }

    private fun getBreakdownToggle(dashboard: ConnectDeliveryDashboardFragment): TextView =
        dashboard.requireView().findViewById(R.id.progress_card_breakdown_toggle)

    private fun View.getLabelText(): String = findViewById<TextView>(R.id.progress_card_bar_label).text.toString()

    private fun View.getCountText(): String = findViewById<TextView>(R.id.progress_card_bar_count).text.toString()

    private fun View.getCaptionText(): String = findViewById<TextView>(R.id.progress_card_bar_caption).text.toString()

    private fun getRemainingTodayText(remaining: Int): String =
        activity.resources.getQuantityString(R.plurals.connect_delivery_visits_remaining_today, remaining, remaining)

    private fun ConnectInfoHalfCard.valueTextColor(): Int = findViewById<TextView>(R.id.info_card_value_text).currentTextColor

    private fun accentColor(): Int =
        MaterialColors.getColor(activity.findViewById(android.R.id.content), com.google.android.material.R.attr.colorPrimary)

    private fun disabledColor(): Int = activity.themeColor(R.attr.connectOnSurfaceDisabled)

    private fun progressResponse(
        deliveries: List<String> = emptyList(),
        paymentAccrued: Int? = null,
        endDate: String? = null,
        suspended: Boolean = false,
        assignedTasks: List<String> = emptyList(),
    ): String {
        val fields =
            buildList {
                add(""""deliveries": [${deliveries.joinToString(",")}]""")
                if (assignedTasks.isNotEmpty()) add(""""assigned_tasks": [${assignedTasks.joinToString(",")}]""")
                paymentAccrued?.let { add(""""payment_accrued": $it""") }
                endDate?.let { add(""""end_date": "$it"""") }
                if (suspended) add(""""is_user_suspended": true""")
            }
        return "{${fields.joinToString(",")}}"
    }

    private fun assignedTaskJson(): String =
        JSONObject()
            .put("assigned_task_id", "task-1")
            .put("task_name", "Retake the visit")
            .put("status", ConnectTaskRecord.STATUS_ASSIGNED)
            .put("task_mode", "delivery")
            .put("due_date", "2027-07-24")
            .toString()

    private fun deliveriesToday(
        unit: Int,
        count: Int,
        startId: Int = 1,
    ): List<String> =
        (0 until count).map { index ->
            deliveryJson(id = startId + index, unit = unit, date = Date())
        }

    /** One visit per earlier day, so a unit reaches its total cap without hitting a daily cap. */
    private fun deliveriesOnPastDays(
        unit: Int,
        count: Int,
        startId: Int = 1,
    ): List<String> =
        (0 until count).map { index ->
            val date = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -(index + 1)) }.time
            deliveryJson(id = startId + index, unit = unit, date = date)
        }

    private fun deliveryJson(
        id: Int,
        unit: Int,
        date: Date,
    ): String =
        """
        {
            "id": $id,
            "visit_date": "${visitDateFormat.format(date)}",
            "status": "approved",
            "deliver_unit_name": "Unit $unit",
            "deliver_unit_slug": "unit-$unit",
            "entity_id": "entity-$id",
            "entity_name": "Entity $id",
            "reason": "",
            "deliver_unit_slug_id": "unit-$unit"
        }
        """.trimIndent()

    /**
     * Writes the opportunity through the real storage layer so the repository's cache read and the
     * dashboard both see the same record production would. The assessment is stored too: without
     * learning records the delivery home fires a learn-progress fetch that can outlive the test and
     * crash whichever test runs next.
     */
    private fun seedDeliveryJob(
        maxDailyVisits: Int = ConnectJobTestData.MAX_DAILY_VISITS,
        paymentUnitMaxDailies: List<Int?>? = null,
        paymentUnitDisplayNames: Map<Int, String> = emptyMap(),
    ): ConnectJobRecord {
        val seeded =
            ConnectJobTestData.job(paymentUnitDisplayNames = paymentUnitDisplayNames).apply {
                status = ConnectJobRecord.STATUS_DELIVERING
                setMaxDailyVisits(maxDailyVisits)
                paymentUnitMaxDailies?.let { paymentUnits = buildPaymentUnits(this, it) }
            }
        ConnectJobUtils.storeJobs(appContext, listOf(seeded), true)
        ConnectJobUtils.storeAssessments(appContext, seeded.assessments, ConnectJobTestData.JOB_UUID, true)
        return ConnectJobUtils.getCompositeJob(ConnectJobTestData.JOB_UUID)!!
    }

    private fun buildPaymentUnits(
        job: ConnectJobRecord,
        maxDailies: List<Int?>,
    ): List<ConnectPaymentUnitRecord> =
        maxDailies.mapIndexed { index, maxDaily ->
            val id = index + 1
            ConnectPaymentUnitRecord.fromJson(
                JSONObject().apply {
                    put("id", id)
                    put("payment_unit_id", "unit-$id")
                    put("name", "Unit $id")
                    put("max_total", ConnectJobTestData.MAX_VISITS / maxDailies.size)
                    maxDaily?.let { put("max_daily", it) }
                    put("amount", 25)
                },
                job,
            )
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
        user.updateConnectToken("test-token", tomorrow())
        ConnectUserDatabaseUtil.storeUser(user)
    }

    private fun tomorrow(): Date = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, 1) }.time

    private fun getDateDaysAgo(days: Int): Date = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -days) }.time

    private companion object {
        const val DELIVERY_PROGRESS_PATH = "/delivery_progress"
        const val SYNC_TIMEOUT_MS = 10_000L
        const val POLL_INTERVAL_MS = 20L
        const val SCREEN_WIDTH_PX = 1080
        const val SCREEN_HEIGHT_PX = 1920
    }
}
