package org.commcare.connect.delivery

import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.TextView
import androidx.core.view.isVisible
import androidx.fragment.app.Fragment
import androidx.fragment.app.FragmentManager
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.ViewModelProvider
import androidx.viewpager2.adapter.FragmentStateAdapter
import androidx.viewpager2.widget.ViewPager2
import com.google.android.material.tabs.TabLayoutMediator
import org.commcare.AppUtils
import org.commcare.activities.CommonBaseActivity
import org.commcare.connect.core.db.ConnectTaskUtils
import org.commcare.connect.core.navigation.ConnectOpportunitySurface
import org.commcare.connect.core.navigation.ConnectSyncBannerHost
import org.commcare.connect.core.repository.ConnectRepository
import org.commcare.connect.core.repository.DataState
import org.commcare.connect.core.ui.base.ConnectJobFragment
import org.commcare.connect.core.viewmodel.AppInstallState
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.FragmentConnectDeliveryHomeBinding
import org.commcare.fragments.RefreshableFragment
import org.commcare.fragments.RefreshableTab
import org.commcare.fragments.extensions.hasLiveView
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil

/**
 * Shell hosting the delivery opportunity tabs (Dashboard, Payment, Visits, More) and the bottom
 * launch CTA. Individual tab content lives in the child fragments.
 */
class ConnectDeliveryHomeFragment :
    ConnectJobFragment<FragmentConnectDeliveryHomeBinding>(),
    RefreshableFragment,
    ConnectSyncBannerHost,
    ConnectOpportunitySurface {
    /**
     * This screen's tab strip sits under the toolbar, so the loading and status bars go below the tabs.
     */
    override val loadingBarViewId = R.id.tab_network_loading
    override val statusBarContainerViewId = R.id.tab_status_bar

    private data class TabItem(
        val titleRes: Int,
        val analyticsKey: String,
        val fragmentFactory: () -> Fragment,
        val visible: Boolean = true,
    )

    private val tabs =
        listOf(
            TabItem(
                R.string.connect_dashboard,
                AnalyticsParamValue.CONNECT_TAB_DASHBOARD,
                { ConnectDeliveryDashboardFragment.newInstance() },
            ),
            TabItem(
                R.string.connect_payment,
                AnalyticsParamValue.CONNECT_TAB_PAYMENT,
                { ConnectDeliveryPaymentFragment.newInstance() },
            ),
            TabItem(
                R.string.connect_visits,
                AnalyticsParamValue.CONNECT_TAB_VISITS,
                { ConnectDeliveryVisitsFragment.newInstance() },
            ),
            TabItem(
                R.string.connect_more,
                AnalyticsParamValue.CONNECT_TAB_MORE,
                { ConnectDeliveryMoreFragment.newInstance() },
            ),
        )

    private val visibleTabs get() = tabs.filter { it.visible }

    private val moreTabPosition get() = visibleTabs.indexOfFirst { it.titleRes == R.string.connect_more }

    /** True until this device has synced the learn records the Revisit Learning card reads. */
    private val learningRecordsMissing get() = job.latestLearningActivityDate == null

    private lateinit var viewModel: ConnectDeliveryHomeViewModel
    private lateinit var pagerAdapter: DeliveryViewStateAdapter
    private var initialTabPosition = TAB_DASHBOARD
    private var currentTabPosition = TAB_DASHBOARD
    private var connectivityCallback: ConnectivityManager.NetworkCallback? = null

    private var networkOnline = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = super.onCreateView(inflater, container, savedInstanceState)
        updateActionBarTitle()

        arguments?.let { initialTabPosition = it.getInt(TAB_POSITION, TAB_DASHBOARD) }

        setWaitDialogEnabled(false)
        viewModel =
            ViewModelProvider(
                this,
                ViewModelProvider.AndroidViewModelFactory.getInstance(requireActivity().application),
            )[ConnectDeliveryHomeViewModel::class.java]

        setupTabViewPager()
        binding.connectDeliveryCtaBar.setOnCtaClickListener { launchApp(isLearning = false) }
        updateCtaBarButton()

        observeDeliveryAndLearningProgress()
        observeConnectivity()
        return view
    }

    private fun setupTabViewPager() {
        pagerAdapter = DeliveryViewStateAdapter(childFragmentManager, lifecycle, visibleTabs.map { it.fragmentFactory })

        val viewPager = binding.connectDeliveryHomeViewPager
        viewPager.adapter = pagerAdapter

        val tabLayout = binding.connectDeliveryHomeTabs
        TabLayoutMediator(tabLayout, viewPager) { tab, position ->
            tab.setCustomView(R.layout.view_connect_tab_label)
            tab.setText(visibleTabs[position].titleRes)
        }.attach()

        if (initialTabPosition in visibleTabs.indices) {
            currentTabPosition = initialTabPosition
            viewPager.setCurrentItem(initialTabPosition, false)
        }
        updateCtaBarEnabled()

        viewPager.registerOnPageChangeCallback(
            object : ViewPager2.OnPageChangeCallback() {
                override fun onPageSelected(position: Int) {
                    if (position == currentTabPosition) {
                        return
                    }
                    currentTabPosition = position
                    tabLayout.getTabAt(position)?.text?.let {
                        FirebaseAnalyticsUtil.reportConnectTabChange(it.toString(), visibleTabs[position].analyticsKey)
                    }
                }
            },
        )
    }

    /**
     * Work that can no longer earn anything has nothing to launch for, so the bar is disabled
     * whether or not the app is installed. A pending task only blocks the bar once the app is
     * there to clear it in, otherwise the user is stranded with no way to download.
     */
    private fun updateCtaBarEnabled() {
        val pendingTasks = ConnectTaskUtils.getPendingTasksForJob(requireContext(), job.jobUUID)
        binding.connectDeliveryCtaBar.isCtaEnabled =
            if (AppUtils.isAppInstalled(job.deliveryAppInfo.appId)) {
                job.canWorkFurther(pendingTasks)
            } else {
                !job.isFurtherWorkBlocked
            }
    }

    private fun updateMoreTabBadge() {
        val tab = binding.connectDeliveryHomeTabs.getTabAt(moreTabPosition) ?: return
        val badge = tab.customView?.findViewById<TextView>(R.id.tab_badge) ?: return
        val pendingTasks = ConnectTaskUtils.getPendingTasksForJob(requireContext(), job.jobUUID).size

        badge.isVisible = pendingTasks > 0
        badge.text = pendingTasks.toString()
    }

    /**
     * The tabs read the opportunity back off the activity, and the repository hands back a fresh
     * instance each sync, so the refreshed job has to be published there and not just kept here.
     */
    private fun observeDeliveryAndLearningProgress() {
        observeDataState(
            viewModel.deliveryProgress,
            { cached ->
                setActiveJob(cached)
                refreshTabs()
            },
            { success ->
                setActiveJob(success)
                refreshTabs()
                loadLearningProgressIfMissing()
            },
        )
        // Observed directly: the user did not ask for this fetch, so it must not show them loading
        // bars or sync errors.
        viewModel.learningProgress.observe(viewLifecycleOwner) { state ->
            if (state is DataState.Success) {
                job.learnings = state.data.learnings
                job.assessments = state.data.assessments
                if (job.latestLearningActivityDate != null) {
                    refreshTabs()
                }
            }
        }
    }

    private fun updateCtaBarButton() {
        val installed = AppUtils.isAppInstalled(job.deliveryAppInfo.appId)
        binding.connectDeliveryCtaBar.apply {
            if (installed) {
                subtitleText = getString(R.string.connect_delivery_continue_visits_subtitle)
                buttonText = getString(R.string.connect_delivery_start)
            } else {
                subtitleText = getString(R.string.connect_download_delivery)
                buttonText = getString(R.string.connect_opportunity_footer_download_app)
            }
        }
    }

    private fun refreshTabs() {
        updateCtaBarButton()
        updateCtaBarEnabled()
        updateMoreTabBadge()
        childFragmentManager.fragments.forEach { fragment ->
            if (fragment.view != null && fragment is RefreshableTab) {
                fragment.updateView()
            }
        }
    }

    override fun refresh(forceRefresh: Boolean) {
        viewModel.loadDeliveryProgress(job, forceRefresh)
    }

    override fun showSyncUpToDate(message: String): Boolean {
        if (!hasLiveView()) {
            return false
        }
        binding.connectDeliveryCtaBar.showSyncUpToDate(message)
        return true
    }

    override fun onActiveJobRefreshed() {
        reloadActiveJob()
        updateActionBarTitle()
        refreshTabs()
    }

    /** Delivery is synced here rather than per tab, so the status has to reach the tabs showing it. */
    override fun informSyncStatus(
        lastSyncStatus: CharSequence,
        synced: Boolean,
    ) {
        childFragmentManager.fragments.forEach { fragment ->
            if (fragment.view != null && fragment is ConnectDeliveryDashboardFragment) {
                fragment.updateSyncStatus(lastSyncStatus, synced)
            }
        }
    }

    /**
     * Learning finished before delivery began, so its records are fetched only for a device that is
     * missing them, and only once delivery progress has landed: both write the opportunity row, and
     * running them together lets one revert the other's fields.
     */
    private fun loadLearningProgressIfMissing() {
        if (learningRecordsMissing) {
            viewModel.loadLearningProgress(job)
        }
    }

    private fun observeConnectivity() {
        val connectivityManager = requireContext().getSystemService(ConnectivityManager::class.java) ?: return
        val callback =
            object : ConnectivityManager.NetworkCallback() {
                override fun onCapabilitiesChanged(
                    network: Network,
                    capabilities: NetworkCapabilities,
                ) {
                    val hasInternet = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
                    val isValidated = capabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                    onConnectivityChanged(hasInternet && isValidated)
                }

                override fun onLost(network: Network) = onConnectivityChanged(false)
            }
        connectivityManager.registerDefaultNetworkCallback(callback)
        connectivityCallback = callback
    }

    private fun onConnectivityChanged(isOnline: Boolean) {
        if (isOnline == networkOnline) {
            return
        }

        networkOnline = isOnline

        view?.post {
            if (!isAdded) {
                return@post
            }

            refreshTabs()
            if (isOnline && learningRecordsMissing) {
                // Re-runs delivery rather than the learn fetch, so the two never write the
                // opportunity simultaneously; its success is what asks for the learn records.
                refresh(false)
            }
        }
    }

    override fun onDestroyView() {
        connectivityCallback?.let {
            requireContext().getSystemService(ConnectivityManager::class.java)?.unregisterNetworkCallback(it)
        }
        connectivityCallback = null
        super.onDestroyView()
    }

    override fun onResume() {
        super.onResume()
        FirebaseAnalyticsUtil.reportScreenView("fragment_connect_delivery_home", javaClass.name)
        updateActionBarTitle()
        refresh(false)
    }

    private fun updateActionBarTitle() {
        (requireActivity() as CommonBaseActivity)
            .setActionBarTitle(job.title, getString(R.string.connect_progress_delivery))
    }

    /** A delivery app still being downloaded takes over the launch bar the user started it from. */
    override fun onAppInstallStateChanged(
        state: AppInstallState,
        isLearning: Boolean,
    ) {
        binding.connectDeliveryCtaBar.renderAppInstallState(state, isLearning, ::forgetInstallFailure)
        updateCtaBarEnabled()
    }

    override fun getEndpoint(): String = ConnectRepository.SYNC_KEY_DELIVERY_PREFIX + job.jobUUID

    override fun inflateBinding(
        inflater: LayoutInflater,
        container: ViewGroup?,
    ): FragmentConnectDeliveryHomeBinding = FragmentConnectDeliveryHomeBinding.inflate(inflater, container, false)

    private class DeliveryViewStateAdapter(
        fm: FragmentManager,
        lifecycle: Lifecycle,
        private val fragmentFactories: List<() -> Fragment>,
    ) : FragmentStateAdapter(fm, lifecycle) {
        override fun getItemCount() = fragmentFactories.size

        override fun createFragment(position: Int) = fragmentFactories[position]()
    }

    companion object {
        const val TAB_POSITION = "tab_position"
        const val TAB_DASHBOARD = 0
        const val TAB_PAYMENT = 1
        const val TAB_VISITS = 2
        const val TAB_MORE = 3

        @JvmStatic
        fun newInstance() = ConnectDeliveryHomeFragment()
    }
}
