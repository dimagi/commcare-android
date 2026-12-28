package org.commcare.connect.delivery

data class ConnectDeliveryDetails(
    val unitUUID: String,
    val deliveryName: String,
    val visitCounts: ConnectDeliveryVisitStatusCounts,
    val maxTotal: Int,
    val isLimitReached: Boolean,
) {
    val hasLimit: Boolean
        get() = maxTotal > 0
}
