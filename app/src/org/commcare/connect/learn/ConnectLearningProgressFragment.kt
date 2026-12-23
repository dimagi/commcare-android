package org.commcare.connect.learn

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.ViewModelProvider
import org.commcare.AppUtils
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.connect.core.db.ConnectJobUtils
import org.commcare.connect.core.navigation.ConnectOpportunityNavigator
import org.commcare.connect.core.navigation.ConnectOpportunitySurface
import org.commcare.connect.core.navigation.ConnectSyncBannerHost
import org.commcare.connect.core.repository.ConnectRepository
import org.commcare.connect.core.repository.DataState
import org.commcare.connect.core.ui.ConnectActivity
import org.commcare.connect.core.ui.base.ConnectJobFragment
import org.commcare.connect.core.viewmodel.AppInstallState
import org.commcare.connect.core.viewmodel.ConnectAppSyncStatusViewModel
import org.commcare.connect.core.views.opportunitySyncCardState
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.FragmentConnectLearningProgressBinding
import org.commcare.fragments.RefreshableFragment
import org.commcare.fragments.extensions.hasLiveView
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.commcare.personalid.core.network.base.BaseApiHandler.PersonalIdOrConnectApiErrorCodes
import org.commcare.personalid.core.network.base.PersonalIdOrConnectApiErrorHandler
import org.commcare.personalid.core.session.PersonalIdSessionManager
import java.util.Date

class ConnectLearningProgressFragment :
    ConnectJobFragment<FragmentConnectLearningProgressBinding>(),
    RefreshableFragment,
    ConnectSyncBannerHost,
    ConnectOpportunitySurface {
    private lateinit var viewModel: ConnectLearningProgressViewModel
    private val appSyncStatus by lazy { ConnectAppSyncStatusViewModel.of(requireActivity()) }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        val view = super.onCreateView(inflater, container, savedInstanceState)

        requireActivity().title = job.title
        setWaitDialogEnabled(false)
        viewModel =
            ViewModelProvider(
                this,
                ViewModelProvider.AndroidViewModelFactory.getInstance(requireActivity().application),
            )[ConnectLearningProgressViewModel::class.java]

        updateLearningUI()
        observeLearningProgress()
        observeClaimJob()
        appSyncStatus.status.observe(viewLifecycleOwner) { informSyncStatus(syncStatus, isSynced) }
        return view
    }

    override fun onResume() {
        super.onResume()
        FirebaseAnalyticsUtil.reportScreenView("fragment_connect_learning_progress", javaClass.name)
        if (PersonalIdSessionManager.getInstance().isloggedIn()) {
            refresh(false)
        }
    }

    override fun refresh(forceRefresh: Boolean) {
        viewModel.loadLearningProgress(job, forceRefresh)
    }

    override fun onActiveJobRefreshed() {
        reloadActiveJob()
        updateLearningUI()
    }

    override fun informSyncStatus(
        lastSyncStatus: CharSequence,
        synced: Boolean,
    ) {
        binding.learnProgressView.bindSyncCard(
            opportunitySyncCardState(requireContext(), lastSyncStatus, synced, appSyncStatus.status.value),
        )
    }

    private fun observeLearningProgress() {
        observeDataState(
            viewModel.learningProgress,
            { cached -> publishRefreshedJob(cached) },
            { success -> publishRefreshedJob(success) },
        )
    }

    /** A refresh begun before the claim landed carries the pre-claim job, so once claimed it is dropped. */
    private fun publishRefreshedJob(refreshed: ConnectJobRecord) {
        if (viewModel.claimJob.value is DataState.Success) {
            return
        }
        setActiveJob(refreshed)
        updateLearningUI()
    }

    /** Read back from storage, since a refresh may have replaced the job instance the claim updated. */
    private fun publishClaimedJob() {
        setActiveJob(ConnectJobUtils.getCompositeJob(job.jobUUID))
    }

    override fun showSyncUpToDate(message: String): Boolean {
        if (!hasLiveView()) {
            return false
        }
        if (showLearningComplete) {
            binding.learnCompleteView.showSyncUpToDate(message)
        } else {
            binding.learnProgressView.showSyncUpToDate(message)
        }
        return true
    }

    /** Which of this screen's two views is showing: the completion summary, or learning still in progress. */
    private val showLearningComplete
        get() = job.getLearningPercentComplete(false) >= 100 && job.passedAssessment()

    private fun updateLearningUI() {
        binding.learnProgressView.visibility = if (showLearningComplete) View.GONE else View.VISIBLE
        binding.learnCompleteView.visibility = if (showLearningComplete) View.VISIBLE else View.GONE

        if (showLearningComplete) {
            binding.learnCompleteView.bind(
                job,
                job.latestLearningActivityDate ?: Date(),
                ConnectUserDatabaseUtil.getUser().name,
                { onDeliveryCtaClicked() },
            )
            if (viewModel.claimJob.value is DataState.Loading) {
                binding.learnCompleteView.isCtaEnabled = false
            }
        } else {
            binding.learnProgressView.bind(
                job,
                { launchApp(isLearning = true) },
                { (requireActivity() as ConnectActivity).sync() },
            )
        }
    }

    private fun onDeliveryCtaClicked() {
        binding.learnCompleteView.hideClaimFailure()
        binding.learnCompleteView.isCtaEnabled = false
        viewModel.claimJob(job)
    }

    private fun observeClaimJob() {
        viewModel.claimJob.observe(viewLifecycleOwner) { state ->
            when (state) {
                is DataState.Success -> {
                    FirebaseAnalyticsUtil.reportCccApiClaimJob(true)
                    if (hasLiveView()) {
                        publishClaimedJob()
                        if (AppUtils.isAppInstalled(job.deliveryAppInfo.appId)) {
                            ConnectOpportunityNavigator
                                .hostOf(this@ConnectLearningProgressFragment)
                                ?.onPhaseChanged()
                        } else {
                            launchApp(isLearning = false)
                        }
                    }
                }

                is DataState.Error -> {
                    FirebaseAnalyticsUtil.reportCccApiClaimJob(false)
                    if (hasLiveView()) {
                        binding.learnCompleteView.isCtaEnabled = true
                        binding.learnCompleteView.showClaimFailure(claimFailureMessage(state))
                    }
                }

                else -> {
                    Unit
                }
            }
        }
    }

    private fun claimFailureMessage(error: DataState.Error<Unit>): String =
        if (error.errorCode == PersonalIdOrConnectApiErrorCodes.BAD_REQUEST_ERROR) {
            getString(R.string.recovery_unable_to_claim_opportunity)
        } else {
            PersonalIdOrConnectApiErrorHandler.handle(requireContext(), error.errorCode, error.throwable)
        }

    override fun onAppInstallStateChanged(
        state: AppInstallState,
        isLearning: Boolean,
    ) {
        if (showLearningComplete) {
            binding.learnCompleteView.renderAppInstallState(state, isLearning, ::forgetInstallFailure)
            if (state is AppInstallState.Failed) {
                binding.learnCompleteView.isCtaEnabled = true
            }
        } else {
            binding.learnProgressView.renderAppInstallState(state, isLearning, ::forgetInstallFailure)
        }
    }

    override fun getEndpoint(): String = ConnectRepository.SYNC_KEY_LEARNING_PREFIX + job.jobUUID

    override fun inflateBinding(
        inflater: LayoutInflater,
        container: ViewGroup?,
    ): FragmentConnectLearningProgressBinding = FragmentConnectLearningProgressBinding.inflate(inflater, container, false)
}
