package org.commcare.fragments.connect

import android.os.Bundle
import android.view.LayoutInflater
import android.view.Menu
import android.view.MenuInflater
import android.view.MenuItem
import android.view.View
import android.view.ViewGroup
import androidx.core.view.MenuProvider
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavDirections
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.connect.ConnectDateUtils
import org.commcare.connect.ConnectMoneyUtils
import org.commcare.connect.ConnectOpportunityHomeFragmentDirections
import org.commcare.connect.ConnectOpportunityNavigator
import org.commcare.connect.ConnectOpportunitySurface
import org.commcare.connect.database.ConnectJobUtils
import org.commcare.connect.network.base.PersonalIdOrConnectApiErrorHandler
import org.commcare.connect.repository.DataState
import org.commcare.connect.viewmodel.AppInstallState
import org.commcare.connect.viewmodel.ConnectJobIntroViewModel
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.FragmentConnectJobIntroBinding
import org.commcare.fragments.extensions.hasLiveView
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.navdrawer.BaseDrawerActivity
import java.text.DateFormat

/**
 * Fragment for showing detailed info about an available job
 *
 */
class ConnectJobIntroFragment :
    ConnectJobFragment<FragmentConnectJobIntroBinding>(),
    ConnectOpportunitySurface {
    private lateinit var viewModel: ConnectJobIntroViewModel

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = super.onCreateView(inflater, container, savedInstanceState)
        requireActivity().title = job.title
        hideSyncMenuItem()

        (requireActivity() as BaseDrawerActivity<*>).setUpIndicator(R.drawable.ic_connect_close)

        viewModel =
            ViewModelProvider(
                this,
                ViewModelProvider.AndroidViewModelFactory.getInstance(requireActivity().application),
            )[ConnectJobIntroViewModel::class.java]

        observeStartLearning()
        binding.connectIntroCtaBar.setOnCtaClickListener { startLearning() }
        bindJob()

        return view
    }

    override fun onActiveJobRefreshed() {
        reloadActiveJob()
        requireActivity().title = job.title
        bindJob()
    }

    private fun bindJob() {
        binding.tvJobTitle.text = job.title
        binding.tvJobDescription.text = job.shortDescription
        binding.tvExpiryValue.text =
            ConnectDateUtils.formatDate(job.projectEndDate, DateFormat.SHORT)
        binding.tvMaxEarningsValue.text =
            ConnectMoneyUtils.moneyStringWithSymbol(job.currency, job.totalBudget)
        populateLearnCard()
        populateDeliveryCards()
    }

    override fun onResume() {
        super.onResume()
        FirebaseAnalyticsUtil.reportScreenView("fragment_connect_job_intro", javaClass.name)
    }

    override fun onDestroyView() {
        super.onDestroyView()
        (requireActivity() as BaseDrawerActivity<*>).setUpIndicator(null)
    }

    private fun hideSyncMenuItem() {
        requireActivity().addMenuProvider(
            object : MenuProvider {
                override fun onCreateMenu(
                    menu: Menu,
                    menuInflater: MenuInflater,
                ) = Unit

                override fun onPrepareMenu(menu: Menu) {
                    menu.findItem(R.id.action_sync)?.isVisible = false
                }

                override fun onMenuItemSelected(menuItem: MenuItem) = false
            },
            viewLifecycleOwner,
        )
    }

    private fun observeStartLearning() {
        viewModel.startLearning.observe(viewLifecycleOwner) { state ->
            when (state) {
                is DataState.Loading -> {
                    // The app download follows this call straight away, so the bottom CTA bar stays
                    // busy across both.
                    showLoading()
                    binding.connectIntroCtaBar.showInstallProgress(
                        0,
                        getString(R.string.connect_starting_learning),
                    )
                }

                is DataState.Success -> {
                    hideLoading()
                    reportApiCall(true)

                    job.status = ConnectJobRecord.STATUS_LEARNING
                    ConnectJobUtils.updateStoredJob(job.jobUUID) { stored ->
                        stored.status = ConnectJobRecord.STATUS_LEARNING
                    }

                    if (!hasLiveView()) return@observe
                    hideError()

                    launchApp(isLearning = true)
                }

                is DataState.Error -> {
                    reportApiCall(false)
                    if (!hasLiveView()) return@observe
                    hideLoading()
                    binding.connectIntroCtaBar.clearInstallProgress()
                    val error =
                        PersonalIdOrConnectApiErrorHandler.handle(
                            requireActivity(),
                            state.errorCode,
                            state.throwable,
                        )
                    if (PersonalIdOrConnectApiErrorHandler.isNetworkError(state.errorCode)) {
                        showError(getString(R.string.failed_to_start_learning))
                    } else {
                        navigateToMessageDisplayDialog(
                            getString(R.string.error),
                            error,
                            false,
                            R.string.ok,
                        )
                    }
                }

                else -> {}
            }
        }
    }

    private fun populateLearnCard() {
        val modules = job.learnAppInfo.learnModules
        val totalHours = modules.sumOf { it.timeEstimate }

        binding.cardLearnModules.valueText = modules.size.toString()
        binding.cardLearnModules.titleText =
            resources.getQuantityString(
                R.plurals.connect_opportunity_learn_modules_label,
                modules.size,
            )
        binding.cardLearnModules.subtitleText =
            resources.getQuantityString(
                R.plurals.connect_opportunity_estimated_hours,
                totalHours,
                totalHours,
            )
        binding.cardLearnModules.onCardClick = {
            navigateFromOpportunityHost(
                ConnectOpportunityHomeFragmentDirections
                    .actionConnectOpportunityHomeFragmentToConnectLearnModulesBottomSheet(),
            )
        }
    }

    private fun populateDeliveryCards() {
        binding.cardMaxVisits.valueText = job.maxPossibleVisits.toString()
        binding.cardMaxVisits.subtitleText =
            if (job.hasDailyLimit()) getString(R.string.connect_opportunity_visits_per_day, job.maxDailyVisits) else null

        binding.cardDays.valueText = job.daysRemaining.toString()

        binding.cardMaxEarnings.valueText =
            ConnectMoneyUtils.moneyStringWithSymbol(job.currency, job.totalBudget)
        binding.cardMaxEarnings.subtitleText =
            resources.getQuantityString(
                R.plurals.connect_opportunity_payment_units,
                job.paymentUnits.size,
                job.paymentUnits.size,
            )
    }

    /** Once learning has started, the CTA left up by a failed learn install retries that install. */
    private fun startLearning() {
        if (job.status == ConnectJobRecord.STATUS_LEARNING) {
            launchApp(isLearning = true)
            return
        }
        viewModel.startLearning(job.jobUUID)
    }

    /** The learn app downloads into the same bar the user pressed to start learning. */
    override fun onAppInstallStateChanged(
        state: AppInstallState,
        isLearning: Boolean,
    ) = binding.connectIntroCtaBar.renderAppInstallState(state, isLearning, ::forgetInstallFailure)

    private fun reportApiCall(success: Boolean) {
        FirebaseAnalyticsUtil.reportCccApiStartLearning(success)
    }

    override fun inflateBinding(
        inflater: LayoutInflater,
        container: ViewGroup?,
    ): FragmentConnectJobIntroBinding = FragmentConnectJobIntroBinding.inflate(inflater, container, false)

    private fun navigateToMessageDisplayDialog(
        title: String,
        message: String,
        isCancellable: Boolean,
        buttonText: Int,
    ) {
        navigateFromOpportunityHost(
            ConnectOpportunityHomeFragmentDirections
                .actionConnectOpportunityHomeFragmentToPersonalidMessageDisplayDialog(
                    title,
                    message,
                    getString(buttonText),
                    null,
                ).setIsCancellable(isCancellable),
        )
    }

    /** Runs [directions] through the host page, so its already-navigated-away guard applies. */
    private fun navigateFromOpportunityHost(directions: NavDirections) {
        ConnectOpportunityNavigator.hostOf(this)?.navigateFromOpportunityHost(directions)
    }
}
