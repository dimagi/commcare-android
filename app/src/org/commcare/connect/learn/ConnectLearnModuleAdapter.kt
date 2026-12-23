package org.commcare.connect.learn

import android.view.LayoutInflater
import android.view.ViewGroup
import androidx.recyclerview.widget.RecyclerView
import org.commcare.android.database.connect.models.ConnectLearnModuleSummaryRecord
import org.commcare.dalvik.databinding.ItemConnectLearnModuleBinding
import org.commcare.personalid.core.utils.ConnectDateUtils

class ConnectLearnModuleAdapter(
    private val modules: List<ConnectLearnModuleSummaryRecord>,
) : RecyclerView.Adapter<ConnectLearnModuleAdapter.ModuleViewHolder>() {
    inner class ModuleViewHolder(
        val binding: ItemConnectLearnModuleBinding,
    ) : RecyclerView.ViewHolder(binding.root)

    override fun onCreateViewHolder(
        parent: ViewGroup,
        viewType: Int,
    ): ModuleViewHolder {
        val binding =
            ItemConnectLearnModuleBinding.inflate(
                LayoutInflater.from(parent.context),
                parent,
                false,
            )
        return ModuleViewHolder(binding)
    }

    override fun onBindViewHolder(
        holder: ModuleViewHolder,
        position: Int,
    ) {
        val module = modules[position]
        val context = holder.itemView.context
        with(holder.binding) {
            tvModuleName.text = "${position + 1}. ${module.name}"
            tvModuleEstimate.text =
                ConnectDateUtils.formatEstimatedTime(context.resources, module.timeEstimateMinutes)
        }
    }

    override fun getItemCount(): Int = modules.size
}
