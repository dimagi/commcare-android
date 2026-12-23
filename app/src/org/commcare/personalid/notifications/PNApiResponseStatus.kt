package org.commcare.personalid.notifications

import org.commcare.connect.network.base.BaseApiHandler.PersonalIdOrConnectApiErrorCodes

data class PNApiResponseStatus(
    val success: Boolean,
    val retry: Boolean,
)
