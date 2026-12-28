package org.commcare.personalid.messaging

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentRecord
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState
import org.commcare.android.database.connect.models.ConnectMessagingChannelRecord
import org.commcare.android.database.connect.models.ConnectMessagingMessageRecord
import org.commcare.dalvik.R
import org.commcare.personalid.core.db.ConnectDatabaseHelper
import org.commcare.personalid.core.network.parser.NotificationTestUtil
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.util.Date

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdMessagingChannelPreviewTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private lateinit var channel: ConnectMessagingChannelRecord

    @Before
    fun setUp() {
        channel =
            ConnectMessagingChannelRecord().apply {
                channelId = CHANNEL_ID
                channelCreated = Date()
                consented = true
                channelSource = ""
                keyUrl = ""
                key = NotificationTestUtil.TEST_ENCRYPTION_KEY
                channelName = ""
            }
        PersonalIdMessagingDatabaseHelper.storeMessagingChannel(context, channel)
    }

    @After
    fun tearDown() {
        ConnectDatabaseHelper.teardown()
    }

    @Test
    fun `rich message still downloading is previewed as a media message to download`() {
        storeRichMessageWithAttachment(ConnectMessagingAttachmentState.QUEUED)

        assertEquals(context.getString(R.string.connect_messaging_preview_pending_download), previewText())
    }

    @Test
    fun `downloaded rich message is previewed by its text`() {
        storeRichMessageWithAttachment(ConnectMessagingAttachmentState.AVAILABLE)

        assertEquals("Site visit notes", previewText())
    }

    @Test
    fun `rich message is previewed by its rich text rather than its content`() {
        storeRichMessage(content = "Plain fallback", richText = "Site visit notes")

        assertEquals("Site visit notes", previewText())
    }

    @Test
    fun `rich message without rich text is previewed by its content`() {
        storeRichMessage(content = "Site visit notes", richText = null)

        assertEquals("Site visit notes", previewText())
    }

    @Test
    fun `message too new for this app is previewed as needing an update`() {
        storeRichMessage(content = "Placeholder from the server", richText = null, version = 3)

        assertEquals(context.getString(R.string.connect_messaging_preview_update_app), previewText())
    }

    @Test
    fun `message in a format this app does not know is previewed as needing an update`() {
        storeRichMessage(content = "Placeholder from the server", richText = null, format = "card-quiz")

        assertEquals(context.getString(R.string.connect_messaging_preview_update_app), previewText())
    }

    private fun previewText() =
        PersonalIdMessagingDatabaseHelper
            .getMessagingChannels(context)
            .single { it.channelId == CHANNEL_ID }
            .preview
            .toString()

    private fun storeRichMessage(
        content: String,
        richText: String?,
        version: Int = 2,
        format: String? = null,
    ) {
        val json =
            JSONObject(
                NotificationTestUtil.createRichMessagingNotification(
                    "notification-1",
                    MESSAGE_ID,
                    CHANNEL_ID,
                    content = content,
                    version = version,
                    richText = richText,
                    format = format,
                ),
            )
        val message = ConnectMessagingMessageRecord.fromJson(json, listOf(channel))!!
        PersonalIdMessagingDatabaseHelper.storeMessagingMessage(context, message)
    }

    private fun storeRichMessageWithAttachment(state: ConnectMessagingAttachmentState) {
        storeRichMessage(content = "Site visit notes", richText = null)
        PersonalIdMessagingAttachmentDatabaseHelper.save(
            ConnectMessagingAttachmentRecord().apply {
                attachmentId = "attachment-1"
                messageId = MESSAGE_ID
                name = "map.png"
                type = "image/png"
                size = 100
                downloadState = state
            },
        )
    }

    private companion object {
        const val CHANNEL_ID = "channel-1"
        const val MESSAGE_ID = "message-1"
    }
}
