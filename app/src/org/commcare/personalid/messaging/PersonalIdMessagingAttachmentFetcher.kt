package org.commcare.personalid.messaging

import java.io.IOException

fun interface PersonalIdMessagingAttachmentFetcher {
    @Throws(IOException::class)
    fun fetch(
        messageId: String,
        attachmentId: String,
        expectedSize: Long,
    ): ConnectMessagingAttachmentFetchResponse
}

class ConnectMessagingAttachmentFetchResponse(
    val statusCode: Int,
    val body: ByteArray?,
)
