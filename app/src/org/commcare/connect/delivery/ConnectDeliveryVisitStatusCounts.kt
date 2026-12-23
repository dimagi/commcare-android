package org.commcare.connect.delivery

import org.commcare.android.database.connect.models.ConnectJobDeliveryRecord
import org.commcare.connect.core.utils.ConnectConstants
import java.util.Locale

data class ConnectDeliveryVisitStatusCounts(
    val approvedCount: Int,
    val pendingCount: Int,
    val rejectedCount: Int,
) {
    companion object {
        /**
         * Returns how many of [deliveries] are approved, pending and rejected, matching status case-insensitively.
         * Visits with any other status or no status are not counted.
         */
        fun countVisits(deliveries: List<ConnectJobDeliveryRecord>): ConnectDeliveryVisitStatusCounts {
            val statusCounts = deliveries.groupingBy { it.status?.lowercase(Locale.ENGLISH) }.eachCount()
            return ConnectDeliveryVisitStatusCounts(
                approvedCount = statusCounts[ConnectConstants.DELIVERY_STATUS_APPROVED] ?: 0,
                pendingCount = statusCounts[ConnectConstants.DELIVERY_STATUS_PENDING] ?: 0,
                rejectedCount = statusCounts[ConnectConstants.DELIVERY_STATUS_REJECTED] ?: 0,
            )
        }
    }
}
