package org.commcare.personalid.notifications

data class PNApiResponseStatus(
    val success: Boolean,
    val retry: Boolean,
)
