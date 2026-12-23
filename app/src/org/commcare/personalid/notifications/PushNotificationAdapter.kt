package org.commcare.personalid.notifications

import android.content.res.ColorStateList
import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.core.content.ContextCompat
import androidx.core.view.isVisible
import androidx.recyclerview.widget.DiffUtil
import androidx.recyclerview.widget.ListAdapter
import androidx.recyclerview.widget.RecyclerView
import org.commcare.android.database.connect.models.PushNotificationRecord
import org.commcare.connect.core.utils.ConnectConstants.CCC_DEST_DELIVERY_PROGRESS
import org.commcare.connect.core.utils.ConnectConstants.CCC_DEST_LEARN_PROGRESS
import org.commcare.connect.core.utils.ConnectConstants.CCC_DEST_OPPORTUNITY_SUMMARY_PAGE
import org.commcare.connect.core.utils.ConnectConstants.CCC_DEST_PAYMENTS
import org.commcare.connect.core.utils.ConnectConstants.CCC_MESSAGE
import org.commcare.connect.core.utils.ConnectConstants.CCC_PAYMENT_INFO_CONFIRMATION
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ItemPushNotificationBinding
import org.commcare.personalid.core.utils.ConnectDateUtils.formatNotificationTime
import org.commcare.personalid.notifications.NotificationRecordDatabaseHelper.updateReadStatus
import org.commcare.utils.FirebaseMessagingUtil.hasCccAction

class PushNotificationAdapter(
    private val listener: OnNotificationClickListener,
) : ListAdapter<PushNotificationRecord, PushNotificationAdapter.PushNotificationViewHolder>(
        NotificationDiffCallback,
    ) {
    inner class PushNotificationViewHolder(
        val binding: ItemPushNotificationBinding,
    ) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): PushNotificationViewHolder {
        val binding =
            ItemPushNotificationBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false,
            )
        return PushNotificationViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: PushNotificationViewHolder,
        position: Int,
    ) {
        val item = getItem(position)
        with(holder.binding) {
            tvNotification.text = item.body
            val iconRes =
                when (item.action) {
                    CCC_DEST_PAYMENTS -> R.drawable.ic_dollar_payment_pn
                    CCC_MESSAGE -> R.drawable.ic_chat_bubble_outline
                    CCC_DEST_OPPORTUNITY_SUMMARY_PAGE -> R.drawable.ic_connect_new_opportunity
                    CCC_DEST_LEARN_PROGRESS -> R.drawable.ic_connect_learning
                    CCC_DEST_DELIVERY_PROGRESS -> R.drawable.ic_connect_delivery
                    else -> null
                }
            if (iconRes != null) {
                ivNotification.setImageResource(iconRes)
            } else {
                ivNotification.setImageDrawable(null)
            }
            ivNotification.imageTintList =
                if (item.action == CCC_MESSAGE) {
                    ColorStateList.valueOf(ContextCompat.getColor(root.context, R.color.black))
                } else {
                    null
                }

            val opensScreen = opensScreen(item)
            ivForwardArrow.isVisible = opensScreen

            tvTime.text = formatNotificationTime(this.clMain.context, item.createdDate)

            if (item.readStatus) {
                clMain.setBackgroundColor(
                    ContextCompat.getColor(clMain.context, R.color.connect_background_color),
                )
            } else {
                clMain.setBackgroundColor(
                    ContextCompat.getColor(clMain.context, R.color.white),
                )
            }

            clMain.setOnClickListener {
                item.readStatus = true
                notifyItemChanged(holder.adapterPosition)
                updateReadStatus(clMain.context, item.notificationId, true)
                listener.onNotificationClick(item)
            }
            clMain.isClickable = opensScreen
        }
    }

    interface OnNotificationClickListener {
        fun onNotificationClick(notificationRecord: PushNotificationRecord)
    }

    companion object NotificationDiffCallback : DiffUtil.ItemCallback<PushNotificationRecord>() {
        /** Whether tapping the notification opens a screen. */
        fun opensScreen(notification: PushNotificationRecord): Boolean =
            hasCccAction(notification.action) && notification.action != CCC_PAYMENT_INFO_CONFIRMATION

        override fun areItemsTheSame(
            oldItem: PushNotificationRecord,
            newItem: PushNotificationRecord,
        ): Boolean = oldItem.notificationId == newItem.notificationId

        override fun areContentsTheSame(
            oldItem: PushNotificationRecord,
            newItem: PushNotificationRecord,
        ): Boolean = oldItem.notificationId == newItem.notificationId
    }
}
