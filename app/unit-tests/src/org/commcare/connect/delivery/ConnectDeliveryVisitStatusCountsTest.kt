package org.commcare.connect.delivery

import org.commcare.android.database.connect.models.ConnectJobDeliveryRecord
import org.junit.Assert.assertEquals
import org.junit.Test

class ConnectDeliveryVisitStatusCountsTest {
    @Test
    fun `approved, pending and rejected visits are each counted`() {
        val counts =
            ConnectDeliveryVisitStatusCounts.countVisits(
                buildDeliveries(status = "approved", count = 2) +
                    buildDeliveries(status = "pending", count = 1) +
                    buildDeliveries(status = "rejected", count = 4),
            )

        assertEquals(ConnectDeliveryVisitStatusCounts(approvedCount = 2, pendingCount = 1, rejectedCount = 4), counts)
    }

    @Test
    fun `statuses are matched regardless of case`() {
        val counts =
            ConnectDeliveryVisitStatusCounts.countVisits(
                buildDeliveries(status = "Approved", count = 1) + buildDeliveries(status = "REJECTED", count = 1),
            )

        assertEquals(ConnectDeliveryVisitStatusCounts(approvedCount = 1, pendingCount = 0, rejectedCount = 1), counts)
    }

    @Test
    fun `visits with other statuses or no status are not counted`() {
        val counts =
            ConnectDeliveryVisitStatusCounts.countVisits(
                buildDeliveries(status = "approved", count = 1) +
                    buildDeliveries(status = "over_limit", count = 2) +
                    buildDeliveries(status = null, count = 1),
            )

        assertEquals(ConnectDeliveryVisitStatusCounts(approvedCount = 1, pendingCount = 0, rejectedCount = 0), counts)
    }

    @Test
    fun `no visits give zero counts`() {
        assertEquals(
            ConnectDeliveryVisitStatusCounts(approvedCount = 0, pendingCount = 0, rejectedCount = 0),
            ConnectDeliveryVisitStatusCounts.countVisits(emptyList()),
        )
    }

    private fun buildDeliveries(
        status: String?,
        count: Int,
    ): List<ConnectJobDeliveryRecord> = List(count) { ConnectJobDeliveryRecord().apply { setStatus(status) } }
}
