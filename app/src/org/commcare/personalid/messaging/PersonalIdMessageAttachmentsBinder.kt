package org.commcare.personalid.messaging

import android.text.format.Formatter
import android.util.LruCache
import android.view.Gravity
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.LinearLayout
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.bumptech.glide.Glide
import com.bumptech.glide.load.engine.DiskCacheStrategy
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ViewConnectMessageAttachmentFileBinding
import org.commcare.dalvik.databinding.ViewConnectMessageAttachmentImageBinding
import org.commcare.dalvik.databinding.ViewConnectMessageAttachmentPendingBinding
import java.io.File

class PersonalIdMessageAttachmentsBinder(
    private val container: LinearLayout,
    private val listener: PersonalIdMessageAttachmentListener,
    private val cardsSupported: () -> Boolean,
) {
    constructor(container: LinearLayout, listener: PersonalIdMessageAttachmentListener) :
        this(container, listener, PersonalIdMessageCardSupport::isDeviceSupported)

    class Layout(
        val fillsBubbleWidth: Boolean,
        val contentWidth: Int,
    )

    /** Hears that a card shown here stopped and was replaced by its notice, which needs a different layout. */
    fun interface LayoutChangeListener {
        fun onLayoutChanged(layout: Layout)
    }

    var layoutChangeListener: LayoutChangeListener? = null

    private val context = container.context
    private val inflater = LayoutInflater.from(context)

    private val cardListener =
        object : PersonalIdMessageCardView.Listener {
            override fun onCardStopped(messageId: String) {
                val layout = bindNotice(R.string.connect_messaging_card_stopped)
                layoutChangeListener?.onLayoutChanged(layout)
            }

            override fun onCardOpenRequested(messageId: String) {
                listener.onCardOpenRequested(messageId)
            }
        }

    fun bindPendingMessage(
        messageId: String,
        pendingState: ConnectMessagingAttachmentState,
    ): Layout = bindTile(createPendingView(messageId, pendingState))

    fun bindUnsupportedMessage(): Layout = bindNotice(R.string.connect_messaging_update_app_notice)

    /** A tile with a sentence and no action, in place of the attachments. */
    fun bindNotice(
        @StringRes notice: Int,
    ): Layout {
        val binding = ViewConnectMessageAttachmentPendingBinding.inflate(inflater, container, false)
        binding.flAction.visibility = View.GONE
        binding.tvLabel.setText(notice)
        return bindTile(binding.root)
    }

    /**
     * A `card-html` message: its attachments shown as one sandboxed card, or a notice when they
     * cannot be (rich-messaging spec 12, sections 4 and 8). Never the attachment list.
     */
    fun bindCard(
        messageId: String,
        attachments: List<PersonalIdMessageAttachmentItem>,
        maxMediaWidth: Int,
        windowHeight: Int,
    ): Layout {
        val notice = PersonalIdMessageCardSupport.unavailableNotice(messageId, attachments.map { it.name }, cardsSupported())
        if (notice != null) {
            return bindNotice(notice)
        }
        val width = PersonalIdMessageCardSizer.widthPx(maxMediaWidth, context.resources.displayMetrics.density)
        val maxHeight = PersonalIdMessageCardSizer.maxInlineHeightPx(windowHeight)
        val shown = container.getChildAt(0) as? PersonalIdMessageCardView
        if (container.childCount == 1 && shown != null && shown.isShowing(messageId) && shown.cardWidthPx == width) {
            // Same card at the same width: keep its page, and only take the current cap
            shown.setMaxInlineHeight(maxHeight)
            return Layout(true, width)
        }
        clear()
        val card = PersonalIdMessageCardView(context)
        val files = attachments.mapNotNull { attachment -> attachment.file?.let { attachment.name to it } }.toMap()
        if (!card.showInline(messageId, files, width, maxHeight, cardListener)) {
            card.destroy()
            return bindNotice(R.string.connect_messaging_card_unsupported_device)
        }
        container.visibility = View.VISIBLE
        container.addView(card, LinearLayout.LayoutParams(width, card.inlineHeightPx).apply { gravity = Gravity.CENTER_HORIZONTAL })
        return Layout(true, width)
    }

    /** Pauses or resumes any card shown, as the chat pauses and resumes. */
    fun setCardsActive(active: Boolean) {
        for (index in 0 until container.childCount) {
            (container.getChildAt(index) as? PersonalIdMessageCardView)?.setActive(active)
        }
    }

    /** Destroys any card's WebView, for when this row is recycled or the chat goes away. */
    fun release() {
        clear()
    }

    private fun clear() {
        for (index in 0 until container.childCount) {
            (container.getChildAt(index) as? PersonalIdMessageCardView)?.destroy()
        }
        container.removeAllViews()
    }

    private fun bindTile(tile: View): Layout {
        clear()
        container.visibility = View.VISIBLE
        container.addView(tile)
        return Layout(false, context.resources.getDimensionPixelSize(R.dimen.connect_message_pending_tile_width))
    }

    fun bind(
        attachments: List<PersonalIdMessageAttachmentItem>,
        maxMediaWidth: Int,
        maxMediaHeight: Int,
    ): Layout {
        clear()
        container.visibility = if (attachments.isEmpty()) View.GONE else View.VISIBLE
        var fillsBubbleWidth = false
        var contentWidth = 0
        attachments.forEachIndexed { index, attachment ->
            val view: View
            val width: Int
            val imageSize = attachment.file?.takeIf { attachment.isImage }?.let { imageSize(attachment.attachmentId, it) }
            when {
                imageSize != null -> {
                    val pixelsPerDp = context.resources.displayMetrics.density
                    val minimumSize = context.resources.getDimensionPixelSize(R.dimen.connect_touch_target_min)
                    val fitted =
                        PersonalIdMessageMediaSizer.fitImage(
                            imageSize.width,
                            imageSize.height,
                            maxMediaWidth,
                            maxMediaHeight,
                            pixelsPerDp,
                            minimumSize,
                        )
                    val opensViewer =
                        PersonalIdMessageMediaSizer.isLargeEnoughToOpen(imageSize.width, imageSize.height, pixelsPerDp, minimumSize)
                    view = createImageView(attachment, fitted, opensViewer)
                    width = fitted.width
                }

                attachment.file != null && attachment.isAudio -> {
                    view = PersonalIdMessageAudioAttachmentView(context).apply { bind(attachment) }
                    width = maxMediaWidth
                    fillsBubbleWidth = true
                }

                else -> {
                    view = createFileView(attachment)
                    width = maxMediaWidth
                }
            }
            contentWidth = maxOf(contentWidth, width)
            container.addView(view, layoutParamsFor(view, index))
        }
        return Layout(fillsBubbleWidth, contentWidth)
    }

    private fun layoutParamsFor(
        view: View,
        index: Int,
    ): LinearLayout.LayoutParams {
        val params =
            view.layoutParams?.let { LinearLayout.LayoutParams(it) }
                ?: LinearLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT)
        params.gravity = Gravity.CENTER_HORIZONTAL
        if (view is PersonalIdMessageAudioAttachmentView) {
            params.width = ViewGroup.LayoutParams.MATCH_PARENT
        }
        if (index > 0) {
            params.topMargin = context.resources.getDimensionPixelSize(R.dimen.connect_space_sm)
        }
        return params
    }

    private fun createImageView(
        attachment: PersonalIdMessageAttachmentItem,
        size: PersonalIdMessageMediaSizer.Size,
        opensViewer: Boolean,
    ): View {
        val binding = ViewConnectMessageAttachmentImageBinding.inflate(inflater, container, false)
        val imageView = binding.root
        imageView.layoutParams = ViewGroup.LayoutParams(size.width, size.height)
        imageView.contentDescription = attachment.name
        imageView.transitionName = PersonalIdMessageImageViewerFragment.transitionNameFor(attachment.attachmentId)
        Glide
            .with(imageView)
            .load(attachment.file)
            .override(size.width, size.height)
            .diskCacheStrategy(DiskCacheStrategy.NONE)
            .into(imageView)
        if (opensViewer) {
            imageView.setOnClickListener { listener.onImageOpenRequested(attachment, imageView) }
        }
        return imageView
    }

    private fun createFileView(attachment: PersonalIdMessageAttachmentItem): View {
        val binding = ViewConnectMessageAttachmentFileBinding.inflate(inflater, container, false)
        binding.tvFileName.text = attachment.name
        binding.tvFileSize.text = Formatter.formatShortFileSize(context, attachment.sizeBytes)
        binding.root.setOnClickListener { listener.onAttachmentOpenRequested(attachment) }
        return binding.root
    }

    private fun createPendingView(
        messageId: String,
        pendingState: ConnectMessagingAttachmentState,
    ): View {
        val binding = ViewConnectMessageAttachmentPendingBinding.inflate(inflater, container, false)
        binding.tvLabel.setTextColor(ContextCompat.getColor(context, R.color.white))
        binding.tvSecondaryLabel.visibility = View.GONE
        binding.progress.visibility = View.GONE
        binding.ivAction.visibility = View.VISIBLE
        val canRequestDownload: Boolean
        when (pendingState) {
            ConnectMessagingAttachmentState.REQUESTED, ConnectMessagingAttachmentState.DOWNLOADING -> {
                binding.ivAction.visibility = View.GONE
                binding.progress.visibility = View.VISIBLE
                binding.tvLabel.setText(R.string.connect_messaging_attachment_downloading)
                canRequestDownload = false
            }

            ConnectMessagingAttachmentState.FAILED -> {
                binding.ivAction.setImageResource(R.drawable.ic_connect_message_retry)
                binding.tvLabel.setText(R.string.connect_messaging_attachment_download_failed)
                binding.tvLabel.setTextColor(ContextCompat.getColor(context, R.color.connect_red_light))
                binding.tvSecondaryLabel.visibility = View.VISIBLE
                canRequestDownload = true
            }

            ConnectMessagingAttachmentState.EXPIRED -> {
                binding.ivAction.visibility = View.GONE
                binding.tvLabel.setText(R.string.connect_messaging_attachment_expired)
                canRequestDownload = false
            }

            ConnectMessagingAttachmentState.WAITING,
            ConnectMessagingAttachmentState.QUEUED,
            ConnectMessagingAttachmentState.AVAILABLE,
            -> {
                binding.ivAction.setImageResource(R.drawable.ic_connect_message_download)
                binding.tvLabel.setText(R.string.connect_messaging_attachment_download)
                canRequestDownload = pendingState != ConnectMessagingAttachmentState.AVAILABLE
            }
        }
        if (canRequestDownload) {
            binding.root.setOnClickListener { listener.onMessageDownloadRequested(messageId) }
        }
        return binding.root
    }

    private fun imageSize(
        attachmentId: String,
        file: File,
    ): PersonalIdMessageMediaSizer.Size? {
        imageSizes.get(attachmentId)?.let { return it }
        return PersonalIdMessageImageDimensions.read(file)?.also { imageSizes.put(attachmentId, it) }
    }

    private companion object {
        const val IMAGE_SIZE_CACHE_ENTRIES = 200
        val imageSizes = LruCache<String, PersonalIdMessageMediaSizer.Size>(IMAGE_SIZE_CACHE_ENTRIES)
    }
}
