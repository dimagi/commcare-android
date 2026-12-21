package org.commcare.personalid.signup;

import android.os.Bundle;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import androidx.annotation.NonNull;
import androidx.biometric.BiometricManager;
import androidx.biometric.BiometricPrompt;
import androidx.lifecycle.ViewModelProvider;
import androidx.navigation.NavBackStackEntry;
import androidx.navigation.NavController;
import androidx.navigation.NavDirections;
import androidx.navigation.Navigation;

import org.commcare.activities.CommCareActivity;
import org.commcare.connect.ConnectConstants;
import org.commcare.connect.PersonalIdSessionManager;
import org.commcare.dalvik.R;
import org.commcare.dalvik.databinding.ScreenPersonalidVerifyBinding;
import org.commcare.fragments.personalId.BasePersonalIdFragment;
import org.commcare.fragments.personalId.PersonalIdWorkflow;
import org.commcare.google.services.analytics.AnalyticsParamValue;
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil;
import org.commcare.util.LogTypes;
import org.commcare.utils.BiometricsHelper;
import org.commcare.utils.EncryptionKeyProvider;
import org.javarosa.core.services.Logger;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Locale;

import static org.commcare.android.database.connect.models.PersonalIdSessionData.BIOMETRIC_TYPE;
import static org.commcare.android.database.connect.models.PersonalIdSessionData.PIN;
import static org.commcare.google.services.analytics.AnalyticsParamValue.CONTINUE_WITH_FINGERPRINT;
import static org.commcare.google.services.analytics.AnalyticsParamValue.CONTINUE_WITH_PIN;
import static org.commcare.personalid.PersonalIdUnlockerKt.BIOMETRIC_INVALIDATION_KEY;
import static org.commcare.utils.BiometricsHelper.isAnyBiometricConfigured;
import static org.commcare.views.ViewUtil.showSnackBarWithOk;

/**
 * Fragment that handles biometric or PIN verification for Connect ID authentication.
 */
public class PersonalIdBiometricConfigFragment extends BasePersonalIdFragment {
    private BiometricManager biometricManager;
    private BiometricPrompt.AuthenticationCallback biometricCallback;
    private ScreenPersonalidVerifyBinding binding;
    private PersonalIdSessionDataViewModel personalIdSessionDataViewModel;

    public PersonalIdBiometricConfigFragment() {
        // Required empty public constructor
    }

    @Override
    public void onSaveInstanceState(@NonNull Bundle outState) {
        super.onSaveInstanceState(outState);
    }

    @Override
    public void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        personalIdSessionDataViewModel = new ViewModelProvider(requireActivity()).get(
                PersonalIdSessionDataViewModel.class);
        BiometricsHelper.checkForValidSecurityType(personalIdSessionDataViewModel
                .getPersonalIdSessionData().getRequiredLock());
    }

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater, ViewGroup container, Bundle savedInstanceState) {
        binding = ScreenPersonalidVerifyBinding.inflate(inflater, container, false);
        biometricManager = getBiometricManager();
        biometricCallback = setupBiometricCallback();

        binding.connectVerifyFingerprintButton.setOnClickListener(v -> onFingerprintButtonClicked());
        binding.connectVerifyPinButton.setOnClickListener(v -> onPinButtonClicked());
        setTitle(R.string.connect_appbar_title_app_lock);
        return binding.getRoot();
    }

    @Override
    public void onResume() {
        super.onResume();
        updateUiBasedOnMinSecurityRequired();
    }

    private BiometricManager getBiometricManager() {
        return BiometricsHelper.getBiometricManager(requireActivity());
    }

    private BiometricPrompt.AuthenticationCallback setupBiometricCallback() {
        return new BiometricPrompt.AuthenticationCallback() {
            @Override
            public void onAuthenticationError(int errorCode, @NonNull CharSequence errString) {
                super.onAuthenticationError(errorCode, errString);
                Logger.exception("Biometric error", new Exception(String.format(Locale.getDefault(),
                        "Biometric error without PIN fallback: %s (%d)", errString, errorCode)));
                binding.errorTextView.setVisibility(View.VISIBLE);
                binding.errorTextView.setText(BiometricsHelper.getBiometricError(errorCode,requireContext()));
            }

            @Override
            public void onAuthenticationSucceeded(@NonNull BiometricPrompt.AuthenticationResult result) {
                super.onAuthenticationSucceeded(result);
                navigateForward(false);
                binding.errorTextView.setVisibility(View.GONE);
            }

            @Override
            public void onAuthenticationFailed() {
                super.onAuthenticationFailed();
                binding.errorTextView.setVisibility(View.GONE);
                Toast.makeText(requireActivity(), getString(R.string.personalid_authentication_failed), Toast.LENGTH_SHORT).show();
            }
        };
    }

    /**
     * Handles the biometric error message hide and show logic.
     * Logic 1: If error message is already displayed, check for the condition to hide the error message
     * Logic 2: If coming from biometric configuration screen, check for the condition to show the error message
     * @param fromBiometricSettingsActivity
     */
    private void handleBiometricErrorMessage(boolean fromBiometricSettingsActivity) {
        NavController navController = getNavController();
        NavBackStackEntry currentEntry = navController.getCurrentBackStackEntry();
        boolean isBiometricErrMessageShowing = currentEntry != null
                && currentEntry.getDestination().getId() == R.id.personalid_message_display
                && currentEntry.getArguments() != null
                && ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL == currentEntry.getArguments().getInt("callingClass");
        boolean isAnyBiometricConfigured = isAnyBiometricConfigured(requireContext(), biometricManager);
        String requiredLock = personalIdSessionDataViewModel.getPersonalIdSessionData().getRequiredLock();
        boolean isFingerprintConfigured = BiometricsHelper.isFingerprintConfigured(requireContext(), biometricManager);

        // Logic 1: Hiding error message: remove the error message by navigating up for the following 2 conditions:
        // 1. if any biometric/PIN is configured and if the minimum requirement is PIN.
        // 2. if the minimum requirement is biometric and biometric is configured.
        if (isAnyBiometricConfigured && isBiometricErrMessageShowing
                && (PIN.equals(requiredLock) || (BIOMETRIC_TYPE.equals(requiredLock) && isFingerprintConfigured))) {
            navController.navigateUp();
            // Logic 2: Showing the error message: if coming from the biometric configuration setting screen and the error message is not already displayed,
            // show for the following 2 conditions:
            // 1. if no biometric/PIN is configured.
            // 2. if the minimum requirement is biometric and biometric is not configured.
        } else if (fromBiometricSettingsActivity && !isBiometricErrMessageShowing
                && (!isAnyBiometricConfigured || (BIOMETRIC_TYPE.equals(requiredLock) && !isFingerprintConfigured))) {
            navigateForward(true);
        }
    }

    private void updateUiBasedOnMinSecurityRequired() {

        //  update the UI for biometric error message
        handleBiometricErrorMessage(false);

        BiometricsHelper.ConfigurationStatus fingerprintStatus = BiometricsHelper.checkFingerprintStatus(
                requireContext(), biometricManager);
        BiometricsHelper.ConfigurationStatus pinStatus = BiometricsHelper.checkPinStatus(requireContext(),
                biometricManager);

        boolean hasFingerprintHardware = fingerprintStatus != BiometricsHelper.ConfigurationStatus.NoHardware;

        String title;
        String message = "";
        String fingerprintButton = null;
        String pinButton = null;

        if (fingerprintStatus == BiometricsHelper.ConfigurationStatus.Configured) {    // Fingerprint is configured so works for both PIN and BIOMETRIC_TYPE
            message = getString(R.string.connect_verify_fingerprint_configured);
            fingerprintButton = getString(R.string.connect_verify_agree);
        } else {
            if(hasFingerprintHardware) {
                message = getString(R.string.connect_verify_message_fingerprint);
                fingerprintButton = getString(R.string.connect_verify_configure_fingerprint);
            }
            if (PIN.equals(personalIdSessionDataViewModel.getPersonalIdSessionData().getRequiredLock())) {
                message = hasFingerprintHardware ?
                        getString(R.string.connect_verify_message) :
                        getString(R.string.connect_verify_message_pin);
                pinButton = pinStatus == BiometricsHelper.ConfigurationStatus.Configured ?
                        getString(R.string.connect_verify_agree) :
                        getString(R.string.connect_verify_configure_pin);
            }
        }

        updateFingerprintSection(fingerprintButton);
        updatePinSection(pinButton);

        binding.connectVerifyOr.getRoot().setVisibility(
                (fingerprintButton != null && pinButton != null) ? View.VISIBLE : View.INVISIBLE);

        if(fingerprintButton != null && pinButton != null) {
            title = getString(R.string.connect_verify_title);
        } else if (fingerprintButton != null) {
            title = getString(R.string.connect_verify_use_fingerprint_long);
        } else if (pinButton != null) {
            title = getString(R.string.connect_verify_use_pin_long);
        } else {
            showNoBiometricHardwareError();
            return;
        }

        binding.connectVerifyTitle.setText(title);
        binding.connectVerifyMessage.setText(message);
    }

    private void updateFingerprintSection(String buttonText) {
        boolean visible = buttonText != null;
        binding.connectVerifyFingerprintContainer.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            binding.connectVerifyFingerprintButton.setText(buttonText);
        }
    }

    private void updatePinSection(String buttonText) {
        boolean visible = buttonText != null;
        binding.connectVerifyPinContainer.setVisibility(visible ? View.VISIBLE : View.GONE);
        if (visible) {
            binding.connectVerifyPinButton.setText(buttonText);
        }
    }

    private void onFingerprintButtonClicked() {
        FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(this.getClass().getSimpleName(),
                CONTINUE_WITH_FINGERPRINT, PersonalIdWorkflow.CONFIGURATION);
        BiometricsHelper.ConfigurationStatus status = BiometricsHelper.checkFingerprintStatus(getActivity(),
                biometricManager);

        switch(status) {
            case NotAvailable:
                showBiometricNotAvailableError();
                break;
            case NeedsUpdate:
                showBiometricNeedsUpdateError();
                break;
            case Configured:
                initiateBiometricAuthentication();
                return;
            case NotConfigured:
                if (!BiometricsHelper.configureFingerprint(getActivity())) {
                    navigateForward(true);
                }
                break;
        }
    }

    private void showNoBiometricHardwareError() {
        String message = BiometricsHelper.getNoBiometricHardwareError(requireActivity());
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_ABSENT);
        Logger.log(LogTypes.TYPE_MAINTENANCE, "No biometric hardware during biometric configuration");
        navigateToMessageDisplayForSecurityConfigurationFailure(message, false);
    }

    private void showBiometricNotAvailableError() {
        String message = BiometricsHelper.getBiometricHardwareUnavailableError(requireActivity());
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_UNAVAILABLE);
        Logger.log(LogTypes.TYPE_MAINTENANCE, "Biometric not available during biometric configuration");
        navigateToMessageDisplayForSecurityConfigurationFailure(message, true);
    }

    private void showBiometricNeedsUpdateError() {
        String message = BiometricsHelper.getBiometricNeedsUpdateError(requireActivity());
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.MIN_BIOMETRIC_NEEDS_UPDATE);
        Logger.log(LogTypes.TYPE_MAINTENANCE, "Biometric requires update during biometric configuration");
        navigateToMessageDisplayForSecurityConfigurationFailure(message, true);
    }

    private void initiateBiometricAuthentication() {
        BiometricsHelper.authenticateFingerprint(requireActivity(), biometricManager, biometricCallback,
                !BIOMETRIC_TYPE.equals(personalIdSessionDataViewModel.getPersonalIdSessionData().getRequiredLock()));
    }

    private void onPinButtonClicked() {
        FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(this.getClass().getSimpleName(),
                CONTINUE_WITH_PIN, PersonalIdWorkflow.CONFIGURATION);
        BiometricsHelper.ConfigurationStatus status = BiometricsHelper.checkPinStatus(getActivity(),
                biometricManager);

        switch(status) {
            case NotAvailable:
                showPinNotAvailableError();
                break;
            case NeedsUpdate:
                showPinNeedsUpdateError();
                break;
            case Configured:
                initiatePinAuthentication();
                return;
            case NotConfigured:
                if (!BiometricsHelper.configurePin(getActivity())) {
                    navigateForward(true);
                }
                break;
        }
    }

    private void showPinNotAvailableError() {
        String message = BiometricsHelper.getPinHardwareUnavailableError(requireActivity());
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_ABSENT);
        Logger.log(LogTypes.TYPE_MAINTENANCE, "PIN not available during biometric configuration");
        navigateToMessageDisplayForSecurityConfigurationFailure(message, true);
    }

    private void showPinNeedsUpdateError() {
        String message = BiometricsHelper.getPinNeedsUpdateError(requireActivity());
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.MIN_BIOMETRIC_PIN_NEEDS_UPDATE);
        Logger.log(LogTypes.TYPE_MAINTENANCE, "PIN requires update during biometric configuration");
        navigateToMessageDisplayForSecurityConfigurationFailure(message, true);
    }

    private void initiatePinAuthentication() {
        BiometricsHelper.authenticatePin(requireActivity(), biometricManager, biometricCallback);
    }

    public void handleFinishedPinActivity(int requestCode, int resultCode) {
        if (requestCode == ConnectConstants.CONFIGURE_BIOMETRIC_REQUEST_CODE) {
            handleBiometricErrorMessage(true);
        }
    }

    private void navigateForward(boolean enrollmentFailed) {
        if (enrollmentFailed) {
            FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.BIOMETRIC_ENROLLMENT_FAILED);
            navigateToBiometricEnrollmentFailed();
        } else {
            BiometricsHelper.ConfigurationStatus fingerprint = BiometricsHelper.checkFingerprintStatus(
                    getActivity(), biometricManager);
            BiometricsHelper.ConfigurationStatus pin = BiometricsHelper.checkPinStatus(getActivity(),
                    biometricManager);
            boolean isConfigured = fingerprint == BiometricsHelper.ConfigurationStatus.Configured ||
                    pin == BiometricsHelper.ConfigurationStatus.Configured;
            if (isConfigured) {
                storeBiometricInvalidationKey();
                if (Boolean.FALSE.equals(personalIdSessionDataViewModel.getPersonalIdSessionData().getDemoUser())) {
                    getNavController().navigate(navigateToOtpScreen());
                } else {
                    View view = getView();
                    if (view != null) {
                        showSnackBarWithOk(view, getString(R.string.connect_verify_skip_phone_number),
                                v -> getNavController().navigate(navigateToNameScreen()));
                    }
                }
            }
        }
    }

    /**
     * Generates a biometric linked key in Android Key Store if not already there
     */
    private void storeBiometricInvalidationKey() {
        CommCareActivity<?> activity = (CommCareActivity<?>) requireActivity();
        if(BiometricsHelper.isFingerprintConfigured(activity, biometricManager)) {
            new EncryptionKeyProvider(requireContext(), true, BIOMETRIC_INVALIDATION_KEY).getKeyForEncryption();
        }
    }

    private void navigateToBiometricEnrollmentFailed() {
        navigateToMessageDisplay(
                getString(R.string.connect_biometric_enroll_fail_title),
                getString(R.string.connect_biometric_enroll_fail_message),
                true,
                ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL,
                R.string.connect_biometric_enroll_fail_button);
    }

    private void navigateToMessageDisplayForSecurityConfigurationFailure(String errorMessage, boolean allowRetry) {
        int specifier = allowRetry ? ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_ISSUE_WARNING
                : ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_FAILED;

        navigateToMessageDisplay(
                getString(R.string.personalid_configuration_process_failed_title),
                errorMessage,
                false,
                specifier,
                R.string.ok);
    }

    private NavDirections navigateToOtpScreen() {
        return PersonalIdBiometricConfigFragmentDirections.actionPersonalidBiometricConfigToPersonalidOtpPage();
    }

    private NavDirections navigateToNameScreen() {
        return PersonalIdBiometricConfigFragmentDirections.actionPersonalidBiometricConfigToPersonalidName();
    }

    @Override
    protected void navigateToMessageDisplay(@NotNull String title, @Nullable String message, boolean isCancellable,
            int phase, int buttonText) {
        NavDirections navDirections = PersonalIdBiometricConfigFragmentDirections.actionPersonalidBiometricConfigToPersonalidMessage(
                title, message, phase, getString(buttonText), null).setIsCancellable(isCancellable);
        Navigation.findNavController(binding.getRoot()).navigate(navDirections);
    }
}
