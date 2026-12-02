package org.commcare.models.connect

data class ConnectDeliveryDetails(
    val unitUUID: String,
    val deliveryName: String,
    val approvedCount: Int,
    val maxTotal: Int,
) {
    val hasLimit: Boolean
        get() = maxTotal > 0

    val isLimitReached: Boolean
        get() = hasLimit && approvedCount >= maxTotal
}
