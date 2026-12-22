package org.commcare.fragments.connect

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.recyclerview.widget.LinearLayoutManager
import org.commcare.adapters.ConnectDeliveryPaymentUnitAdapter
import org.commcare.connect.ConnectOpportunityHomeFragmentDirections
import org.commcare.connect.ConnectOpportunityNavigator
import org.commcare.dalvik.databinding.FragmentConnectDeliveryVisitsBinding
import org.commcare.fragments.RefreshableTab
import org.commcare.models.connect.ConnectDeliveryDetails
import org.commcare.models.connect.ConnectDeliveryVisitStatusCounts

/**
 * Visits tab of a delivery opportunity: one card per payment unit, each opening that unit's visit
 * list.
 */
class ConnectDeliveryVisitsFragment :
    ConnectJobFragment<FragmentConnectDeliveryVisitsBinding>(),
    RefreshableTab {
    private val adapter = ConnectDeliveryPaymentUnitAdapter { navigateToDeliveries(it.unitUUID) }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = super.onCreateView(inflater, container, savedInstanceState)
        binding.rvPaymentUnits.layoutManager = LinearLayoutManager(context)
        binding.rvPaymentUnits.adapter = adapter
        updateView()
        return view
    }

    override fun updateView() {
        reloadActiveJob()
        adapter.updateData(deliveryProgress())
    }

    private fun deliveryProgress(): List<ConnectDeliveryDetails> {
        val deliveriesByPaymentUnit = job.deliveries.groupBy { it.slugUUID }
        val paymentUnitsAtLimit = job.paymentUnitsAtLimit

        return job.paymentUnitsByMostRecentVisit.map { unit ->
            val deliveries = deliveriesByPaymentUnit[unit.unitUUID].orEmpty()
            ConnectDeliveryDetails(
                unitUUID = unit.unitUUID,
                deliveryName = unit.displayName,
                visitCounts = ConnectDeliveryVisitStatusCounts.countVisits(deliveries),
                maxTotal = unit.maxTotal,
                isLimitReached = unit.unitUUID in paymentUnitsAtLimit,
            )
        }
    }

    /** Opens the visits detail through the page hosting this tab. */
    private fun navigateToDeliveries(unitUuid: String) {
        ConnectOpportunityNavigator.hostOf(this)?.navigateFromOpportunityHost(
            ConnectOpportunityHomeFragmentDirections
                .actionConnectOpportunityHomeFragmentToConnectDeliveryVisitsDetailFragment(unitUuid),
        )
    }

    override fun inflateBinding(
        inflater: LayoutInflater,
        container: ViewGroup?,
    ): FragmentConnectDeliveryVisitsBinding = FragmentConnectDeliveryVisitsBinding.inflate(inflater, container, false)

    companion object {
        fun newInstance() = ConnectDeliveryVisitsFragment()
    }
}
