package org.commcare.personalid.messaging

import android.content.Context
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.LinearLayout
import androidx.exifinterface.media.ExifInterface
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ViewConnectMessageAttachmentFileBinding
import org.commcare.dalvik.databinding.ViewConnectMessageAttachmentPendingBinding
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdMessageAttachmentsBinderTest {
    @get:Rule
    val cardSandbox = CardSandboxRule()

    private val context: Context = ContextThemeWrapper(ApplicationProvider.getApplicationContext(), R.style.ConnectTheme)
    private val container = LinearLayout(context)
    private val requestedDownloads = mutableListOf<String>()
    private val openedAttachments = mutableListOf<String>()
    private val openedImages = mutableListOf<Pair<String, View>>()
    private val binderListener =
        object : PersonalIdMessageAttachmentListener {
            override fun onMessageDownloadRequested(messageId: String) {
                requestedDownloads.add(messageId)
            }

            override fun onAttachmentOpenRequested(attachment: PersonalIdMessageAttachmentItem) {
                openedAttachments.add(attachment.attachmentId)
            }

            override fun onImageOpenRequested(
                attachment: PersonalIdMessageAttachmentItem,
                imageView: View,
            ) {
                openedImages.add(attachment.attachmentId to imageView)
            }
        }
    private val binder = PersonalIdMessageAttachmentsBinder(container, binderListener)

    @Test
    fun `no attachments hides the attachment block`() {
        binder.bind(emptyList(), MAX_WIDTH, MAX_HEIGHT)

        assertEquals(View.GONE, container.visibility)
    }

    @Test
    fun `downloaded audio shows the inline player and fills the bubble`() {
        val layout = binder.bind(listOf(available("audio", "audio/mpeg")), MAX_WIDTH, MAX_HEIGHT)

        assertTrue(container.getChildAt(0) is PersonalIdMessageAudioAttachmentView)
        assertTrue(layout.fillsBubbleWidth)
    }

    @Test
    fun `phone photo stored sideways is sized by its upright orientation`() {
        val photo = image("sideways-photo", storedWidth = 400, storedHeight = 300, ExifInterface.ORIENTATION_ROTATE_90)

        binder.bind(listOf(photo), MAX_WIDTH, MAX_HEIGHT)

        val size = container.getChildAt(0).layoutParams
        assertTrue("expected portrait, got ${size.width}x${size.height}", size.height > size.width)
    }

    @Test
    fun `photo without rotation keeps its stored orientation`() {
        val photo = image("upright-photo", storedWidth = 400, storedHeight = 300)

        binder.bind(listOf(photo), MAX_WIDTH, MAX_HEIGHT)

        val size = container.getChildAt(0).layoutParams
        assertTrue("expected landscape, got ${size.width}x${size.height}", size.width > size.height)
    }

    @Test
    fun `image large enough to see opens the viewer when tapped`() {
        val photo = image("tappable-photo", storedWidth = 400, storedHeight = 300)

        binder.bind(listOf(photo), MAX_WIDTH, MAX_HEIGHT)
        val imageView = container.getChildAt(0)
        imageView.performClick()

        assertEquals(listOf("tappable-photo" to imageView), openedImages)
        assertEquals(PersonalIdMessageImageViewerFragment.transitionNameFor("tappable-photo"), imageView.transitionName)
    }

    @Test
    fun `image smaller than the minimum size is shown at that size but cannot be opened`() {
        val minimumSize = context.resources.getDimensionPixelSize(R.dimen.connect_touch_target_min)
        val icon = image("tiny-icon", storedWidth = 16, storedHeight = 16)

        binder.bind(listOf(icon), MAX_WIDTH, MAX_HEIGHT)

        val view = container.getChildAt(0)
        assertEquals(minimumSize, view.layoutParams.width)
        assertFalse(view.hasOnClickListeners())
    }

    @Test
    fun `downloaded file of another type shows a chip that opens it`() {
        binder.bind(listOf(available("doc", "application/pdf")), MAX_WIDTH, MAX_HEIGHT)

        val chip = ViewConnectMessageAttachmentFileBinding.bind(container.getChildAt(0))
        assertEquals("doc.bin", chip.tvFileName.text.toString())
        chip.root.performClick()
        assertEquals(listOf("doc"), openedAttachments)
    }

    @Test
    fun `message waiting for download shows one download tile that requests the whole message`() {
        val tile = bindPendingTile(ConnectMessagingAttachmentState.WAITING)

        assertEquals(context.getString(R.string.connect_messaging_attachment_download), tile.tvLabel.text.toString())
        assertEquals(1, container.childCount)
        tile.root.performClick()
        assertEquals(listOf("message-1"), requestedDownloads)
    }

    @Test
    fun `message queued for automatic download shows the download tile until a download starts`() {
        val tile = bindPendingTile(ConnectMessagingAttachmentState.QUEUED)

        assertEquals(View.GONE, tile.progress.visibility)
        assertEquals(context.getString(R.string.connect_messaging_attachment_download), tile.tvLabel.text.toString())
        tile.root.performClick()
        assertEquals(listOf("message-1"), requestedDownloads)
    }

    @Test
    fun `failed message download offers a retry`() {
        val tile = bindPendingTile(ConnectMessagingAttachmentState.FAILED)

        assertEquals(context.getString(R.string.connect_messaging_attachment_download_failed), tile.tvLabel.text.toString())
        assertEquals(View.VISIBLE, tile.tvSecondaryLabel.visibility)
        tile.root.performClick()
        assertEquals(listOf("message-1"), requestedDownloads)
    }

    @Test
    fun `downloading or just tapped message shows progress and ignores taps`() {
        for (state in listOf(ConnectMessagingAttachmentState.DOWNLOADING, ConnectMessagingAttachmentState.REQUESTED)) {
            val tile = bindPendingTile(state)

            assertEquals(View.VISIBLE, tile.progress.visibility)
            assertEquals(View.GONE, tile.ivAction.visibility)
            assertFalse(tile.root.hasOnClickListeners())
        }
    }

    @Test
    fun `expired message says it is no longer available and ignores taps`() {
        val tile = bindPendingTile(ConnectMessagingAttachmentState.EXPIRED)

        assertEquals(context.getString(R.string.connect_messaging_attachment_expired), tile.tvLabel.text.toString())
        assertEquals(View.GONE, tile.ivAction.visibility)
        assertFalse(tile.root.hasOnClickListeners())
    }

    @Test
    fun `message too new for this app shows an update placeholder with no action`() {
        binder.bindUnsupportedMessage()
        val tile = ViewConnectMessageAttachmentPendingBinding.bind(container.getChildAt(0))

        assertEquals(context.getString(R.string.connect_messaging_update_app_notice), tile.tvLabel.text.toString())
        assertEquals(View.GONE, tile.flAction.visibility)
        assertFalse(tile.root.hasOnClickListeners())
    }

    @Test
    fun `S10 S17 card on a device that cannot sandbox it shows the device notice instead of its files`() {
        val tile = bindCard(cardsSupported = false, "index.html", "data.json")

        assertEquals(context.getString(R.string.connect_messaging_card_unsupported_device), tile.tvLabel.text.toString())
        assertEquals(1, container.childCount)
        assertEquals(View.GONE, tile.flAction.visibility)
    }

    @Test
    fun `S17 card without index html says it cannot be shown instead of listing its files`() {
        val tile = bindCard(cardsSupported = true, "card.html", "style.css")

        assertEquals(context.getString(R.string.connect_messaging_card_missing_entry), tile.tvLabel.text.toString())
        assertEquals(1, container.childCount)
    }

    @Test
    fun `S11 card whose renderer stopped earlier is not loaded again`() {
        // Its own id: a stopped card stays stopped for the rest of the test run
        PersonalIdMessageCardSupport.markStopped(STOPPED_CARD_MESSAGE_ID)

        val tile = bindCard(cardsSupported = true, "index.html", messageId = STOPPED_CARD_MESSAGE_ID)

        assertEquals(context.getString(R.string.connect_messaging_card_stopped), tile.tvLabel.text.toString())
    }

    @Test
    fun `S17 a card is shown as one card, never as its files`() {
        val card = showCard(CARD_MESSAGE_ID, WINDOW_HEIGHT)

        assertEquals(1, container.childCount)
        assertEquals(card, container.getChildAt(0))
        assertEquals(
            200,
            cardSandbox.started
                .single()
                .loader
                .respond("https://$CARD_MESSAGE_ID.invalid/data.json", "GET")
                .statusCode,
        )
    }

    @Test
    fun `the same card at the same width is kept on rebind and takes the current cap`() {
        val card = showCard(CARD_MESSAGE_ID, windowHeight = 100)
        assertEquals(60, card.inlineHeightPx)

        val again = showCard(CARD_MESSAGE_ID, windowHeight = 200)

        assertEquals(card, again)
        assertEquals(1, cardSandbox.started.size)
        assertEquals(120, again.inlineHeightPx)
    }

    @Test
    fun `S15 another message in the row destroys the old card's WebView`() {
        showCard(CARD_MESSAGE_ID, WINDOW_HEIGHT)
        val first = cardSandbox.started.single().webView

        showCard(OTHER_CARD_MESSAGE_ID, WINDOW_HEIGHT)

        assertTrue(shadowOf(first).wasDestroyCalled())
        assertEquals(2, cardSandbox.started.size)
    }

    @Test
    fun `S15 releasing the row destroys its card's WebView`() {
        showCard(CARD_MESSAGE_ID, WINDOW_HEIGHT)

        cardBinder.release()

        assertTrue(shadowOf(cardSandbox.started.single().webView).wasDestroyCalled())
        assertEquals(0, container.childCount)
    }

    @Test
    fun `S16 cards pause and resume with the chat`() {
        showCard(CARD_MESSAGE_ID, WINDOW_HEIGHT)
        val webView = cardSandbox.started.single().webView

        cardBinder.setCardsActive(false)
        assertTrue(shadowOf(webView).wasOnPauseCalled())

        cardBinder.setCardsActive(true)
        assertTrue(shadowOf(webView).wasOnResumeCalled())
    }

    @Test
    fun `S11 a card that stops is replaced by its notice, and its row hears the narrower layout`() {
        val layouts = mutableListOf<PersonalIdMessageAttachmentsBinder.Layout>()
        cardBinder.layoutChangeListener = PersonalIdMessageAttachmentsBinder.LayoutChangeListener { layouts += it }
        showCard(CARD_MESSAGE_ID_TO_STOP, WINDOW_HEIGHT)

        val card = cardSandbox.started.single()

        card.callbacks.onStopped()

        val tile = ViewConnectMessageAttachmentPendingBinding.bind(container.getChildAt(0))
        assertEquals(context.getString(R.string.connect_messaging_card_stopped), tile.tvLabel.text.toString())
        assertFalse(layouts.single().fillsBubbleWidth)
    }

    private val cardBinder by lazy { PersonalIdMessageAttachmentsBinder(container, binderListener) { true } }

    private fun showCard(
        messageId: String,
        windowHeight: Int,
    ): PersonalIdMessageCardView {
        cardBinder.bindCard(messageId, cardFiles("index.html", "data.json"), MAX_WIDTH, windowHeight)
        return container.getChildAt(0) as PersonalIdMessageCardView
    }

    private fun cardFiles(vararg names: String) =
        names.map { name ->
            val file = File(context.cacheDir, "card-$name").apply { writeText(name) }
            PersonalIdMessageAttachmentItem(
                name,
                name,
                "application/octet-stream",
                file.length(),
                ConnectMessagingAttachmentState.AVAILABLE,
                file,
            )
        }

    private fun bindCard(
        cardsSupported: Boolean,
        vararg names: String,
        messageId: String = CARD_MESSAGE_ID,
    ): ViewConnectMessageAttachmentPendingBinding {
        val noticeBinder = PersonalIdMessageAttachmentsBinder(container, binderListener) { cardsSupported }
        noticeBinder.bindCard(messageId, cardFiles(*names), MAX_WIDTH, WINDOW_HEIGHT)
        return ViewConnectMessageAttachmentPendingBinding.bind(container.getChildAt(0))
    }

    private fun bindPendingTile(state: ConnectMessagingAttachmentState): ViewConnectMessageAttachmentPendingBinding {
        binder.bindPendingMessage("message-1", state)
        return ViewConnectMessageAttachmentPendingBinding.bind(container.getChildAt(0))
    }

    private fun available(
        attachmentId: String,
        mimeType: String,
    ): PersonalIdMessageAttachmentItem {
        val file = File(context.cacheDir, attachmentId).apply { writeBytes(byteArrayOf(1, 2, 3)) }
        return PersonalIdMessageAttachmentItem(
            attachmentId,
            "$attachmentId.bin",
            mimeType,
            3,
            ConnectMessagingAttachmentState.AVAILABLE,
            file,
        )
    }

    private fun image(
        attachmentId: String,
        storedWidth: Int,
        storedHeight: Int,
        exifOrientation: Int = ExifInterface.ORIENTATION_NORMAL,
    ): PersonalIdMessageAttachmentItem {
        val file =
            PersonalIdMessageTestImages.writePng(File(context.cacheDir, attachmentId), storedWidth, storedHeight, exifOrientation)
        return PersonalIdMessageAttachmentItem(
            attachmentId,
            "$attachmentId.png",
            "image/png",
            file.length(),
            ConnectMessagingAttachmentState.AVAILABLE,
            file,
        )
    }

    private companion object {
        const val MAX_WIDTH = 344
        const val MAX_HEIGHT = 361
        const val WINDOW_HEIGHT = 1800
        const val CARD_MESSAGE_ID = "5b1c0d2e-0000-4000-8000-0000000000c1"
        const val OTHER_CARD_MESSAGE_ID = "5b1c0d2e-0000-4000-8000-0000000000c2"
        const val CARD_MESSAGE_ID_TO_STOP = "5b1c0d2e-0000-4000-8000-0000000000c3"
        const val STOPPED_CARD_MESSAGE_ID = "5b1c0d2e-0000-4000-8000-0000000000c5"
    }
}
