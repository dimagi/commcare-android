package org.commcare.personalid.messaging

import android.content.Context
import android.view.View
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentRecord
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState
import java.io.File

data class PersonalIdMessageAttachmentItem(
    val attachmentId: String,
    val name: String,
    val mimeType: String,
    val sizeBytes: Long,
    val state: ConnectMessagingAttachmentState,
    val file: File?,
) {
    val isImage: Boolean
        get() = mimeType.startsWith("image/")

    val isAudio: Boolean
        get() = mimeType.startsWith("audio/")

    companion object {
        @JvmStatic
        fun fromRecord(
            context: Context,
            record: ConnectMessagingAttachmentRecord,
        ): PersonalIdMessageAttachmentItem {
            val state = record.downloadState
            return PersonalIdMessageAttachmentItem(
                attachmentId = record.attachmentId,
                name = record.name,
                mimeType = record.type,
                sizeBytes = record.size,
                state = state,
                file =
                    if (state == ConnectMessagingAttachmentState.AVAILABLE) {
                        PersonalIdMessagingAttachmentFileStore.fileFor(context, record.attachmentId)
                    } else {
                        null
                    },
            )
        }
    }
}

interface PersonalIdMessageAttachmentListener {
    fun onMessageDownloadRequested(messageId: String)

    fun onAttachmentOpenRequested(attachment: PersonalIdMessageAttachmentItem)

    fun onImageOpenRequested(
        attachment: PersonalIdMessageAttachmentItem,
        imageView: View,
    )

    /** A `card-html` message cut off at its height cap asked to be shown full screen. */
    fun onCardOpenRequested(messageId: String) {}
}
