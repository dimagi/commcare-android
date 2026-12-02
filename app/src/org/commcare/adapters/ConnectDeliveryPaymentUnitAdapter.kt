package org.commcare.adapters

import android.content.Context
import android.view.LayoutInflater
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
            btnViewDetails.setOnClickListener { onPaymentUnitClicked(details) }
        }
    }

    private fun formatDeliveryCount(
        context: Context,
        details: ConnectDeliveryDetails,
    ): String =
        if (details.hasLimit) {
            context.getString(R.string.connect_delivery_count_of_max, details.approvedCount, details.maxTotal)
        } else {
            details.approvedCount.toString()
        }

    override fun getItemCount(): Int = paymentUnits.size

    fun updateData(newData: List<ConnectDeliveryDetails>) {
        paymentUnits.clear()
        paymentUnits.addAll(newData)
        notifyDataSetChanged()
    }
}
