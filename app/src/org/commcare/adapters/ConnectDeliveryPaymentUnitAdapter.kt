package org.commcare.adapters

import android.content.Context
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import com.google.android.material.color.MaterialColors
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ConnectDeliveryProgressItemBinding
import org.commcare.models.connect.ConnectDeliveryDetails
import androidx.appcompat.R as AppCompatR

class ConnectDeliveryPaymentUnitAdapter(
    private val onPaymentUnitClicked: (ConnectDeliveryDetails) -> Unit,
) : RecyclerView.Adapter<ConnectDeliveryPaymentUnitAdapter.PaymentUnitViewHolder>() {
    private val paymentUnits = mutableListOf<ConnectDeliveryDetails>()

    class PaymentUnitViewHolder(
        val binding: ConnectDeliveryProgressItemBinding,
    ) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): PaymentUnitViewHolder {
        val binding =
            ConnectDeliveryProgressItemBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false,
            )
        return PaymentUnitViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: PaymentUnitViewHolder,
        position: Int,
    ) {
        val details = paymentUnits[position]
        val countColorAttr = if (details.isLimitReached) R.attr.connectOnSurfaceVariant else AppCompatR.attr.colorPrimary
        with(holder.binding) {
            tvDeliveryTitle.text = details.deliveryName
            tvDeliveryCount.text = formatDeliveryCount(root.context, details)
            tvDeliveryCount.setTextColor(MaterialColors.getColor(root, countColorAttr))

            val visitCounts = details.visitCounts
            tvApprovedCount.text = visitCounts.approvedCount.toString()
            tvPendingCount.text = visitCounts.pendingCount.toString()
            tvRejectedCount.text = visitCounts.rejectedCount.toString()

            val openPaymentUnitVisits = View.OnClickListener { onPaymentUnitClicked(details) }
            root.setOnClickListener(openPaymentUnitVisits)
            btnViewDetails.setOnClickListener(openPaymentUnitVisits)
        }
    }

    private fun formatDeliveryCount(
        context: Context,
        details: ConnectDeliveryDetails,
    ): String {
        val approvedCount = details.visitCounts.approvedCount
        return if (details.hasLimit) {
            context.getString(R.string.connect_delivery_count_of_max, approvedCount, details.maxTotal)
        } else {
            approvedCount.toString()
        }
    }

    override fun getItemCount(): Int = paymentUnits.size

    fun updateData(newData: List<ConnectDeliveryDetails>) {
        paymentUnits.clear()
        paymentUnits.addAll(newData)
        notifyDataSetChanged()
    }
}
