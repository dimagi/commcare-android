package org.commcare.models.connect

data class ConnectDeliveryDetails(
    val unitUUID: String,
    val deliveryName: String,
    val approvedCount: Int,
    val maxTotal: Int,
    val isLimitReached: Boolean,
) {
    val hasLimit: Boolean
        get() = maxTotal > 0
}
