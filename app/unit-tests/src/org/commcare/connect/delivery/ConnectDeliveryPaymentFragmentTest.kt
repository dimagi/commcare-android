package org.commcare.connect.delivery

import android.os.Build
import android.view.View
import android.widget.TextView
import androidx.recyclerview.widget.RecyclerView
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.connect.core.db.ConnectJobTestData
import org.commcare.connect.core.network.ConnectMockApiServer
import org.commcare.connect.core.utils.ConnectMoneyUtils
import org.commcare.dalvik.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowDialog
import org.robolectric.shadows.ShadowLooper
import java.math.BigDecimal
import java.text.DateFormat
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * Robolectric tests for [ConnectDeliveryPaymentFragment], driven end to end: the job is seeded into
 * the real Connect database, payments arrive over the real networking stack from
 * [ConnectMockApiServer], and the summary tiles and payment rows are read through the Payments tab.
 */
@Config(application = CommCareTestApplication::class, sdk = [Build.VERSION_CODES.Q])
@RunWith(AndroidJUnit4::class)
class ConnectDeliveryPaymentFragmentTest : BaseConnectDeliveryTabTest() {
    private val paymentDateFormat = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US)

    @Test
    fun `the Earned and Transferred tiles show the accrued and total payment amounts with the currency symbol`() {
        val payments =
            launchPaymentsTab(
                paymentAccrued = 500,
                payments =
                    listOf(
                        buildPaymentJson(id = 1, amount = 100, daysAgo = 1, confirmed = false),
                        buildPaymentJson(id = 2, amount = 250, daysAgo = 2, confirmed = true),
                    ),
            )

        assertEquals(formatMoney(500), payments.getTileValueText(R.id.tilePaymentEarned))
        assertEquals(formatMoney(350), payments.getTileValueText(R.id.tilePaymentTransferred))
    }

    @Test
    fun `each payment row shows its amount with the currency symbol and its date`() {
        val paidDate = getDaysAgo(2)
        val rows =
            getPaymentRows(
                launchPaymentsTab(
                    payments = listOf(buildPaymentJson(id = 1, amount = 120, paidDate = paidDate, confirmed = false)),
                ),
            )

        assertEquals(1, rows.size)
        assertEquals(formatMoney(120), rows[0].getAmountText())
        assertEquals(formatPaymentDate(paidDate), rows[0].getTextOf(R.id.tvPaymentDate))
    }

    @Test
    fun `decimal payment amounts keep their fractional part in the rows and the Transferred total`() {
        val payments =
            launchPaymentsTab(
                payments =
                    listOf(
                        buildPaymentJson(id = 1, amount = BigDecimal("12.46"), daysAgo = 1, confirmed = false),
                        buildPaymentJson(id = 2, amount = BigDecimal("100.04"), daysAgo = 2, confirmed = false),
                    ),
            )

        assertEquals(
            listOf(formatMoney("12.46"), formatMoney("100.04")),
            getPaymentRows(payments).map { it.getAmountText() },
        )
        assertEquals(formatMoney("112.50"), payments.getTileValueText(R.id.tilePaymentTransferred))
    }

    @Test
    fun `unconfirmed payments are listed before confirmed payments`() {
        val rows =
            getPaymentRows(
                launchPaymentsTab(
                    payments =
                        listOf(
                            buildPaymentJson(id = 1, amount = 300, daysAgo = 1, confirmed = true),
                            buildPaymentJson(id = 2, amount = 100, daysAgo = 4, confirmed = false),
                            buildPaymentJson(id = 3, amount = 200, daysAgo = 2, confirmed = false),
                        ),
                ),
            )

        assertEquals(
            listOf(formatMoney(200), formatMoney(100), formatMoney(300)),
            rows.map { it.getAmountText() },
        )
    }

    @Test
    fun `an unconfirmed payment shows the Received button and the transferred status without a Revert button`() {
        val row =
            getPaymentRows(
                launchPaymentsTab(payments = listOf(buildPaymentJson(id = 1, amount = 100, daysAgo = 1, confirmed = false))),
            ).single()

        assertEquals(View.VISIBLE, row.findViewById<View>(R.id.btnConfirmReceived).visibility)
        assertEquals(View.GONE, row.findViewById<View>(R.id.btnRevertPayment).visibility)
        assertEquals(View.GONE, row.findViewById<View>(R.id.imgReceived).visibility)
        assertEquals(appContext.getString(R.string.connect_payment_transferred), row.getTextOf(R.id.tvPaymentStatus))
    }

    @Test
    fun `a confirmed payment inside its undo window shows the Revert button and the received status`() {
        val row =
            getPaymentRows(
                launchPaymentsTab(payments = listOf(buildPaymentJson(id = 1, amount = 100, daysAgo = 1, confirmed = true))),
            ).single()

        assertEquals(View.VISIBLE, row.findViewById<View>(R.id.btnRevertPayment).visibility)
        assertEquals(View.VISIBLE, row.findViewById<View>(R.id.imgReceived).visibility)
        assertEquals(View.GONE, row.findViewById<View>(R.id.btnConfirmReceived).visibility)
        assertEquals(appContext.getString(R.string.connect_payment_received), row.getTextOf(R.id.tvPaymentStatus))
    }

    @Test
    fun `tapping Received opens the confirmation dialog with that payment's amount`() {
        val paidDate = getDaysAgo(3)
        val rows =
            getPaymentRows(
                launchPaymentsTab(
                    payments =
                        listOf(
                            buildPaymentJson(id = 1, amount = 100, daysAgo = 1, confirmed = false),
                            buildPaymentJson(id = 2, amount = 275, paidDate = paidDate, confirmed = false),
                        ),
                ),
            )
        val tappedRow = rows.single { it.getAmountText() == formatMoney(275) }

        activity.runOnUiThread { tappedRow.findViewById<View>(R.id.btnConfirmReceived).performClick() }
        ShadowLooper.idleMainLooper()

        val dialog = ShadowDialog.getLatestDialog()
        assertTrue(dialog.isShowing)
        assertEquals(
            appContext.getString(R.string.connect_payment_confirm_transferred),
            dialog.findViewById<TextView>(R.id.tv_payment_confirmation_title).text.toString(),
        )
        assertEquals(formatMoney(275), dialog.findViewById<TextView>(R.id.tv_payment_amount).text.toString())
        assertEquals(formatPaymentDate(paidDate), dialog.findViewById<TextView>(R.id.tv_payment_date).text.toString())
    }

    private fun launchPaymentsTab(
        payments: List<String>,
        paymentAccrued: Int = 0,
    ): ConnectDeliveryPaymentFragment =
        launchDeliveryTab(
            ConnectDeliveryHomeFragment.TAB_PAYMENT,
            ConnectDeliveryPaymentFragment::class.java,
            buildDeliveryProgressJson(payments, paymentAccrued),
        )

    private fun getPaymentRows(paymentTab: ConnectDeliveryPaymentFragment): List<View> {
        val recycler = paymentTab.requireView().findViewById<RecyclerView>(R.id.rvPayments)
        return (0 until recycler.childCount).map { recycler.getChildAt(it) }
    }

    private fun ConnectDeliveryPaymentFragment.getTileValueText(tileId: Int): String =
        requireView()
            .findViewById<View>(tileId)
            .findViewById<TextView>(R.id.tvSummaryTileValue)
            .text
            .toString()

    private fun View.getTextOf(textViewId: Int): String = findViewById<TextView>(textViewId).text.toString()

    private fun View.getAmountText(): String = getTextOf(R.id.tvPaymentAmount)

    private fun formatMoney(amount: Int): String = ConnectMoneyUtils.moneyStringWithSymbol(ConnectJobTestData.CURRENCY, amount)

    private fun formatMoney(amount: String): String =
        ConnectMoneyUtils.moneyStringWithSymbol(ConnectJobTestData.CURRENCY, BigDecimal(amount))

    private fun formatPaymentDate(date: Date): String = DateFormat.getDateInstance(DateFormat.LONG, Locale.getDefault()).format(date)

    private fun getDaysAgo(days: Int): Date = Calendar.getInstance().apply { add(Calendar.DAY_OF_YEAR, -days) }.time

    private fun buildDeliveryProgressJson(
        payments: List<String>,
        paymentAccrued: Int,
    ): String = """{"payment_accrued": $paymentAccrued, "deliveries": [], "payments": [${payments.joinToString(",")}]}"""

    private fun buildPaymentJson(
        id: Int,
        amount: Number,
        confirmed: Boolean,
        daysAgo: Int = 1,
        paidDate: Date = getDaysAgo(daysAgo),
    ): String =
        """
        {
            "id": "$id",
            "payment_id": "payment-$id",
            "date_paid": "${paymentDateFormat.format(paidDate)}",
            "amount": "$amount",
            "confirmed": $confirmed
        }
        """.trimIndent()
}
