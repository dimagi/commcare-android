package org.commcare.connect.core.ui;

import android.os.Bundle;
import android.os.Handler;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.activity.OnBackPressedCallback;
import androidx.annotation.NonNull;
import androidx.annotation.Nullable;
import androidx.fragment.app.Fragment;
import androidx.navigation.NavController;
import androidx.navigation.NavOptions;
import androidx.navigation.Navigation;

import org.commcare.activities.CommCareActivity;
import org.commcare.activities.DispatchActivity;
import org.commcare.android.database.connect.models.ConnectJobRecord;
import org.commcare.connect.core.db.ConnectJobUtils;
import org.commcare.connect.core.repository.ConnectRepository;
import org.commcare.connect.core.utils.ConnectConstants;
import org.commcare.connect.delivery.ConnectDeliveryHomeFragment;
import org.commcare.connect.opportunity.ConnectOpportunityHomeState;
import org.commcare.dalvik.R;
import org.commcare.dalvik.databinding.FragmentConnectUnlockBinding;
import org.commcare.google.services.analytics.AnalyticsParamValue;
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil;
import org.commcare.personalid.core.auth.PersonalIdUnlocker;
import org.commcare.personalid.core.auth.UnlockPolicy;
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil;
import org.javarosa.core.services.Logger;

import static org.commcare.connect.core.utils.ConnectConstants.OPPORTUNITY_UUID;
import static org.commcare.connect.core.utils.ConnectConstants.REDIRECT_ACTION;

public class ConnectUnlockFragment extends Fragment {
    private FragmentConnectUnlockBinding binding;
    private String redirectionAction = "";
    private boolean fromOppInviteLink = false;
    private boolean fromStartupRouting = false;
    private boolean openedFromNotificationOrInvite = false;
    private String requestedOpportunityUuid = null;

    public ConnectUnlockFragment() {
        // Required empty public constructor
    }

    @Override
    public void onCreate(@Nullable Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
    }

    @Override
    public View onCreateView(
            @NonNull LayoutInflater inflater,
            ViewGroup container,
            Bundle savedInstanceState
    ) {
        requireActivity().setTitle(R.string.connect_title);

        if (getArguments() != null) {
            redirectionAction = getArguments().getString(REDIRECT_ACTION);
            fromOppInviteLink = getArguments().getBoolean(
                    ConnectConstants.FROM_SMS_INVITE_LINK,
                    false
            );
            fromStartupRouting = getArguments().getBoolean(
                    ConnectConstants.FROM_STARTUP_ROUTING,
                    false
            );
            openedFromNotificationOrInvite = getArguments().getBoolean(
                    ConnectConstants.OPENED_FROM_NOTIFICATION_OR_INVITE,
                    false
            );
            requestedOpportunityUuid = getArguments().getString(OPPORTUNITY_UUID);
        }

        binding = FragmentConnectUnlockBinding.inflate(inflater, container, false);
        binding.getRoot().setBackgroundColor(getResources().getColor(R.color.white));
        boolean showStartupLogo = fromStartupRouting || openedFromNotificationOrInvite;
        binding.startupLogo.setVisibility(showStartupLogo ? View.VISIBLE : View.GONE);
        if (requireActivity() instanceof ConnectActivity connectActivity) {
            connectActivity.setWaitDialogEnabled(false);
        }

        return binding.getRoot();
    }

    private final Runnable unlockRunnable = () -> PersonalIdUnlocker.INSTANCE.unlock(
            (CommCareActivity<?>) requireActivity(),
            UnlockPolicy.SESSION_WITH_TIME_THRESHOLD,
            getUnlockSource(),
            (success, error) -> {
                if (success && fromStartupRouting) {
                    setFragmentRedirection();
                } else if (success) {
                    retrieveOpportunities();
                } else if ((fromStartupRouting || openedFromNotificationOrInvite)
                        && PersonalIdUnlocker.PROMPT_DISMISSED.equals(error)) {
                    showUnlockAgainOffer();
                } else if (fromStartupRouting || openedFromNotificationOrInvite) {
                    returnToStartupRoutingWithUnlockDeclined();
                } else {
                    requireActivity().finish();
                }
            }
    );


    @Override
    public void onViewCreated(@NonNull View view, @Nullable Bundle savedInstanceState) {
        super.onViewCreated(view, savedInstanceState);
        binding.unlockAgainButton.setOnClickListener(v -> {
            reportOfferEvent(AnalyticsParamValue.USER_PROMPT_ACTION_ACCEPT);
            binding.unlockAgainOffer.setVisibility(View.GONE);
            exitWithUnlockDeclined.setEnabled(false);
            unlockRunnable.run();
        });
        binding.unlockNotNowButton.setOnClickListener(v -> {
            reportOfferEvent(AnalyticsParamValue.USER_PROMPT_ACTION_SKIP);
            PersonalIdUnlocker.declineForSession();
            returnToStartupRoutingWithUnlockDeclined();
        });
        requireActivity().getOnBackPressedDispatcher().addCallback(
                getViewLifecycleOwner(), exitWithUnlockDeclined);
        new Handler().post(unlockRunnable);
    }

    private final OnBackPressedCallback exitWithUnlockDeclined = new OnBackPressedCallback(false) {
        @Override
        public void handleOnBackPressed() {
            reportOfferEvent(AnalyticsParamValue.USER_PROMPT_ACTION_CANCEL);
            PersonalIdUnlocker.declineForSession();
            requireActivity().finishAffinity();
        }
    };

    private void showUnlockAgainOffer() {
        binding.unlockAgainOffer.setVisibility(View.VISIBLE);
        exitWithUnlockDeclined.setEnabled(true);
        reportOfferEvent(AnalyticsParamValue.USER_PROMPT_ACTION_SHOWN);
    }

    private void reportOfferEvent(String action) {
        FirebaseAnalyticsUtil.reportUserPromptEvent(
                AnalyticsParamValue.USER_PROMPT_TYPE_PERSONAL_ID_UNLOCK, action, getUnlockSource());
    }

    private String getUnlockSource() {
        if (fromStartupRouting) {
            return AnalyticsParamValue.UNLOCK_SOURCE_STARTUP;
        }
        return openedFromNotificationOrInvite ?
                AnalyticsParamValue.UNLOCK_SOURCE_NOTIFICATION_OR_INVITE :
                AnalyticsParamValue.UNLOCK_SOURCE_OTHER;
    }

    private void returnToStartupRoutingWithUnlockDeclined() {
        startActivity(DispatchActivity.buildUnlockDeclinedRestartIntent(requireContext()));
        requireActivity().finish();
    }

    private void retrieveOpportunities() {
        binding.loadingIndicator.setVisibility(View.VISIBLE);
        ConnectRepository.getInstance().retrieveOpportunitiesForJava(
                (success, error) -> {
                    if (!isAdded()) return;
                    binding.loadingIndicator.setVisibility(View.GONE);
                    if (success && !ConnectJobUtils.getCompositeJobs(
                            ConnectJobRecord.STATUS_ALL_JOBS, null).isEmpty()) {
                        ConnectUserDatabaseUtil.turnOnConnectAccess();
                    }
                    tryToLoadInvitedOpp(success);
                    setFragmentRedirection();
                }
        );
    }

    private void tryToLoadInvitedOpp(boolean refreshSucceeded) {
        ConnectJobRecord requested = ConnectJobUtils.getCompositeJob(requestedOpportunityUuid);
        if (requested == null) {
            String failure = refreshSucceeded ?
                    AnalyticsParamValue.OPP_INVITE_LINK_OPPORTUNITY_NOT_FOUND :
                    AnalyticsParamValue.OPP_INVITE_LINK_NETWORK_FAILURE;
            handleOppInviteLinkFailure(failure);
        } else {
            FirebaseAnalyticsUtil.reportExternalAppLaunchEvent(
                    getOppInviteSource(), true, null);
            ((ConnectActivity) requireActivity()).setActiveJob(requested);
            redirectionAction = ConnectJobUtils.resolveGenericOpportunityDestination(
                    redirectionAction, requested, null);
        }
    }

    private void handleOppInviteLinkFailure(String analyticsOutcome) {
        FirebaseAnalyticsUtil.reportExternalAppLaunchEvent(
                getOppInviteSource(), false, analyticsOutcome);
        Toast.makeText(requireContext(),
                R.string.connect_sms_invite_opportunity_not_found,
                Toast.LENGTH_LONG).show();

        //Clear the redirection action so we navigate to the jobs list
        redirectionAction = "";
    }

    private String getOppInviteSource() {
        return fromOppInviteLink ?
                AnalyticsParamValue.OPP_INVITE_LINK :
                AnalyticsParamValue.OPP_INVITE_PUSH_NOTIFICATION;
    }

    /** Resolves the redirection action to a destination fragment and navigates to it. */
    private void setFragmentRedirection() {
        Logger.log("ConnectUnlockFragment", "Redirecting after unlock fragment");
        Bundle bundle = new Bundle();

        int fragmentId;
        if (redirectionAction.equals(ConnectConstants.CCC_DEST_OPPORTUNITY_SUMMARY_PAGE)
                || redirectionAction.equals(ConnectConstants.CCC_DEST_LEARN_PROGRESS)
                || redirectionAction.equals(ConnectConstants.CCC_DEST_DELIVERY_PROGRESS)) {
            fragmentId = R.id.connect_opportunity_home_fragment;
            bundle.putInt(ConnectDeliveryHomeFragment.TAB_POSITION,
                    ConnectDeliveryHomeFragment.TAB_DASHBOARD);
        } else if (redirectionAction.equals(ConnectConstants.CCC_DEST_PAYMENTS)) {
            fragmentId = R.id.connect_opportunity_home_fragment;
            bundle.putInt(ConnectDeliveryHomeFragment.TAB_POSITION,
                    ConnectDeliveryHomeFragment.TAB_PAYMENT);
        } else {
            //Default case
            fragmentId = R.id.connect_jobs_list_fragment;
        }

        NavController navController = Navigation.findNavController(binding.getRoot());
        navController.popBackStack();
        NavOptions options = new NavOptions.Builder()
                .setPopUpTo(navController.getGraph().getStartDestinationId(), true, true)
                .build();

        if (fromStartupRouting && fragmentId == R.id.connect_opportunity_home_fragment && isActiveJobAtIntro()) {
            navController.navigate(R.id.connect_jobs_list_fragment, null, options);
            navController.navigate(fragmentId, bundle);
        } else {
            navController.navigate(fragmentId, bundle, options);
        }
    }

    private boolean isActiveJobAtIntro() {
        ConnectJobRecord job = ((ConnectActivity) requireActivity()).getActiveJob();
        return job != null && ConnectOpportunityHomeState.isIntro(job);
    }
}
