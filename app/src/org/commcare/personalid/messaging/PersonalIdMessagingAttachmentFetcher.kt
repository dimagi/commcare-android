package org.commcare.personalid.messaging

import java.io.IOException

fun interface PersonalIdMessagingAttachmentFetcher {
    @Throws(IOException::class)
    fun fetch(
        messageId: String,
        attachmentId: String,
        expectedSize: Long,
    ): PersonalIdMessagingAttachmentFetchResponse
}

class PersonalIdMessagingAttachmentFetchResponse(
    val statusCode: Int,
    val body: ByteArray?,
)
