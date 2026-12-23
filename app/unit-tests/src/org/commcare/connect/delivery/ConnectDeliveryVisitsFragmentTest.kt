package org.commcare.connect.delivery

import android.os.Build
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.connect.core.db.ConnectJobTestData
import org.commcare.connect.core.network.ConnectMockApiServer
import org.commcare.dalvik.R
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Robolectric tests for [ConnectDeliveryVisitsFragment], driven end to end: the job is seeded into
 * the real Connect database, deliveries arrive over the real networking stack from
 * [ConnectMockApiServer], and the payment unit cards are read through the tab they live in — down to
 * tapping one and asserting the visits it opens.
 */
@Config(application = CommCareTestApplication::class, sdk = [Build.VERSION_CODES.Q])
@RunWith(AndroidJUnit4::class)
class ConnectDeliveryVisitsFragmentTest : BaseConnectDeliveryTabTest() {
    private val visitDateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss.SSS", Locale.US)

    /** Each unit's own cap, so a unit can be exhausted without ending the job. */
    private val perUnitTotal = ConnectJobTestData.MAX_VISITS / ConnectJobTestData.PAYMENT_UNIT_COUNT

    @Test
    fun `a card is shown for each payment unit`() {
        val cards = launchPaymentUnitCards(buildApprovedDeliveriesJson(unit = 1, count = 2))

        assertEquals(ConnectJobTestData.PAYMENT_UNIT_COUNT, cards.size)
        assertEquals("Unit 1", cards[0].getTitleText())
        assertEquals("Unit 2", cards[1].getTitleText())
    }

    @Test
    fun `cards are listed by their payment unit's most recent visit with unvisited payment units last`() {
        val cards = launchPaymentUnitCards(buildApprovedDeliveriesJson(unit = 2, count = 1))

        assertEquals(listOf("Unit 2", "Unit 1"), cards.map { it.getTitleText() })
    }

    @Test
    fun `cards and the visits they open show the payment unit's display name, falling back to its name`() {
        job = seedDeliveryJob(paymentUnitDisplayNames = mapOf(2 to "Household visit"))
        val cards = launchPaymentUnitCards(buildApprovedDeliveriesJson(unit = 1, count = 2))

        assertEquals(listOf("Unit 1", "Household visit"), cards.map { it.getTitleText() })

        tapView(cards.findCardWithTitle("Household visit"))

        assertEquals(
            appContext.getString(R.string.connect_visit_type_title, "Household visit"),
            activity.supportActionBar?.title,
        )
    }

    @Test
    fun `a card shows its payment unit's approved count out of its limit`() {
        val card = launchPaymentUnitCards(buildApprovedDeliveriesJson(unit = 1, count = 2))[0]

        assertEquals("2/$perUnitTotal", card.getCountText())
    }

    @Test
    fun `a payment unit without a limit shows only its approved count`() {
        job = seedDeliveryJob { it.paymentUnits.single { unit -> unit.unitUUID == "unit-2" }.maxTotal = 0 }

        val cards = launchPaymentUnitCards(buildApprovedDeliveriesJson(unit = 2, count = 3))

        assertEquals("3", cards.findCardWithTitle("Unit 2").getCountText())
        assertEquals("0/$perUnitTotal", cards.findCardWithTitle("Unit 1").getCountText())
    }

    @Test
    fun `each card counts only its own payment unit's deliveries`() {
        val cards =
            launchPaymentUnitCards(
                buildApprovedDeliveriesJson(unit = 1, count = 2) +
                    buildApprovedDeliveriesJson(unit = 2, count = 3, startId = 50),
            )

        assertEquals("2/$perUnitTotal", cards.findCardWithTitle("Unit 1").getCountText())
        assertEquals("3/$perUnitTotal", cards.findCardWithTitle("Unit 2").getCountText())
    }

    @Test
    fun `only approved deliveries count toward a payment unit's progress`() {
        val card =
            launchPaymentUnitCards(
                buildApprovedDeliveriesJson(unit = 1, count = 2) +
                    buildDeliveriesJson(unit = 1, count = 4, status = "rejected", startId = 20) +
                    buildDeliveriesJson(unit = 1, count = 3, status = "pending", startId = 30),
            )[0]

        assertEquals("2/$perUnitTotal", card.getCountText())
    }

    @Test
    fun `a payment unit that has reached its limit shows its full count`() {
        val card = launchPaymentUnitCards(buildApprovedDeliveriesJson(unit = 1, count = perUnitTotal))[0]

        assertEquals("$perUnitTotal/$perUnitTotal", card.getCountText())
    }

    @Test
    fun `a card shows its payment unit's total approved, pending and rejected counts`() {
        val cards =
            launchPaymentUnitCards(
                buildApprovedDeliveriesJson(unit = 1, count = 2) +
                    buildDeliveriesJson(unit = 1, count = 3, status = "pending", startId = 10) +
                    buildDeliveriesJson(unit = 1, count = 1, status = "rejected", startId = 20) +
                    buildDeliveriesJson(unit = 2, count = 4, status = "rejected", startId = 30),
            )

        assertEquals("2/3/1", cards.findCardWithTitle("Unit 1").getVisitCountsText())
        assertEquals("0/0/4", cards.findCardWithTitle("Unit 2").getVisitCountsText())
    }

    @Test
    fun `a payment unit with no visits shows zero counts`() {
        val card =
            launchPaymentUnitCards(buildApprovedDeliveriesJson(unit = 1, count = 2))
                .findCardWithTitle("Unit 2")

        assertEquals("0/0/0", card.getVisitCountsText())
    }

    /**
     * Also covers the hosting: this tab sits two levels down inside Opportunity Home, so the current
     * destination is that page rather than a delivery home the generated action could start from.
     */
    @Test
    fun `tapping a card opens that payment unit's visits and lists only its own deliveries`() {
        val cards =
            launchPaymentUnitCards(
                buildApprovedDeliveriesJson(unit = 1, count = 2) +
                    buildApprovedDeliveriesJson(unit = 2, count = 3, startId = 50),
            )

        tapView(cards.findCardWithTitle("Unit 2"))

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
    fun `tapping View Details opens that payment unit's visits and lists only its own deliveries`() {
        val cards =
            launchPaymentUnitCards(
                buildApprovedDeliveriesJson(unit = 1, count = 2) +
                    buildApprovedDeliveriesJson(unit = 2, count = 3, startId = 50),
            )

        tapViewDetails(cards.findCardWithTitle("Unit 2"))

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
        measureAndLayOutHierarchy()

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
        tapView(launchPaymentUnitCards(deliveries)[index])
    }

    private fun launchPaymentUnitCards(deliveries: List<String>): List<View> =
        getPaymentUnitCards(launchVisitsTab(buildDeliveryProgressJson(deliveries = deliveries)))

    private fun tapView(view: View) {
        activity.runOnUiThread { view.performClick() }
        ShadowLooper.idleMainLooper()
        measureAndLayOutHierarchy()
    }

    private fun tapViewDetails(card: View) {
        tapView(card.findViewById(R.id.btnViewDetails))
    }

    private fun getDetailView(): View =
        (navHostFragment.childFragmentManager.primaryNavigationFragment as ConnectDeliveryVisitsDetailFragment)
            .requireView()

    private fun getDetailEmptyView(): TextView = getDetailView().findViewById(R.id.delivery_list_empty)

    private fun launchVisitsTab(responseBody: String): ConnectDeliveryVisitsFragment =
        launchDeliveryTab(
            ConnectDeliveryHomeFragment.TAB_VISITS,
            ConnectDeliveryVisitsFragment::class.java,
            responseBody,
        )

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

    /** The card's visit counts as "approved/pending/rejected". */
    private fun View.getVisitCountsText(): String {
        val approved = findViewById<TextView>(R.id.tvApprovedCount).text
        val pending = findViewById<TextView>(R.id.tvPendingCount).text
        val rejected = findViewById<TextView>(R.id.tvRejectedCount).text
        return "$approved/$pending/$rejected"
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
}
