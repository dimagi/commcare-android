package org.commcare.personalid.signup

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.Toast
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavDirections
import androidx.navigation.findNavController
import org.commcare.activities.CommCareActivity
import org.commcare.android.database.connect.models.PersonalIdSessionData.Companion.BIOMETRIC_TYPE
import org.commcare.android.database.connect.models.PersonalIdSessionData.Companion.PIN
import org.commcare.connect.ConnectConstants
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ScreenPersonalidVerifyBinding
import org.commcare.fragments.personalId.BasePersonalIdFragment
import org.commcare.fragments.personalId.PersonalIdWorkflow
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.BIOMETRIC_INVALIDATION_KEY
import org.commcare.util.LogTypes
import org.commcare.utils.BiometricsHelper
import org.commcare.utils.BiometricsHelper.ConfigurationStatus
import org.commcare.utils.EncryptionKeyProvider
import org.commcare.views.ViewUtil.showSnackBarWithOk
import org.javarosa.core.services.Logger
import java.util.Locale

/**
 * Fragment that handles biometric or PIN verification for Connect ID authentication.
 */
open class PersonalIdBiometricConfigFragment : BasePersonalIdFragment() {
    private lateinit var biometricManager: BiometricManager
    private lateinit var biometricCallback: BiometricPrompt.AuthenticationCallback
    private lateinit var binding: ScreenPersonalidVerifyBinding
    private lateinit var personalIdSessionDataViewModel: PersonalIdSessionDataViewModel

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        personalIdSessionDataViewModel =
            ViewModelProvider(requireActivity())[PersonalIdSessionDataViewModel::class.java]
        BiometricsHelper.checkForValidSecurityType(getRequiredLock())
    }

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = ScreenPersonalidVerifyBinding.inflate(inflater, container, false)
        biometricManager = BiometricsHelper.getBiometricManager(requireActivity())
        biometricCallback = createBiometricCallback()

        binding.connectVerifyFingerprintButton.setOnClickListener { onFingerprintButtonClicked() }
        binding.connectVerifyPinButton.setOnClickListener { onPinButtonClicked() }
        setTitle(R.string.connect_appbar_title_app_lock)
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        updateUiBasedOnMinSecurityRequired()
    }

    private fun getRequiredLock(): String? = personalIdSessionDataViewModel.personalIdSessionData.requiredLock

    private fun createBiometricCallback() =
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationError(
                errorCode: Int,
                errString: CharSequence,
            ) {
                super.onAuthenticationError(errorCode, errString)
                Logger.exception(
                    "Biometric error",
                    Exception(
                        String.format(
                            Locale.getDefault(),
                            "Biometric error without PIN fallback: %s (%d)",
                            errString,
                            errorCode,
                        ),
                    ),
                )
                binding.errorTextView.isVisible = true
                binding.errorTextView.text = BiometricsHelper.getBiometricError(errorCode, requireContext())
            }

            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                navigateForward(false)
                binding.errorTextView.isVisible = false
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                binding.errorTextView.isVisible = false
                Toast
                    .makeText(
                        requireActivity(),
                        getString(R.string.personalid_authentication_failed),
                        Toast.LENGTH_SHORT,
                    ).show()
            }
        }

    /**
     * Closes the enrollment failure screen once the required lock is set up, or opens it when
     * returning from system settings without one.
     */
    private fun handleBiometricErrorMessage(fromBiometricSettingsActivity: Boolean) {
        val navController = getNavController()
        val currentEntry = navController.currentBackStackEntry
        val isBiometricErrMessageShowing =
            currentEntry != null &&
                currentEntry.destination.id == R.id.personalid_message_display &&
                currentEntry.arguments?.getInt("callingClass") == ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL
        val isAnyBiometricConfigured = BiometricsHelper.isAnyBiometricConfigured(requireContext(), biometricManager)
        val requiredLock = getRequiredLock()
        val isFingerprintConfigured = BiometricsHelper.isFingerprintConfigured(requireContext(), biometricManager)

        if (isAnyBiometricConfigured &&
            isBiometricErrMessageShowing &&
            (PIN == requiredLock || (BIOMETRIC_TYPE == requiredLock && isFingerprintConfigured))
        ) {
            navController.navigateUp()
        } else if (fromBiometricSettingsActivity &&
            !isBiometricErrMessageShowing &&
            (!isAnyBiometricConfigured || (BIOMETRIC_TYPE == requiredLock && !isFingerprintConfigured))
        ) {
            navigateForward(true)
        }
    }

    private fun updateUiBasedOnMinSecurityRequired() {
        handleBiometricErrorMessage(false)

        val fingerprintStatus = BiometricsHelper.checkFingerprintStatus(requireContext(), biometricManager)
        val pinStatus = BiometricsHelper.checkPinStatus(requireContext(), biometricManager)
        val hasFingerprintHardware = fingerprintStatus != ConfigurationStatus.NoHardware

        var message = ""
        var fingerprintButton: String? = null
        var pinButton: String? = null

        if (fingerprintStatus == ConfigurationStatus.Configured) {
            // Fingerprint is configured, so it satisfies both PIN and BIOMETRIC_TYPE
            message = getString(R.string.connect_verify_fingerprint_configured)
            fingerprintButton = getString(R.string.connect_verify_agree)
        } else {
            if (hasFingerprintHardware) {
                message = getString(R.string.connect_verify_message_fingerprint)
                fingerprintButton = getString(R.string.connect_verify_configure_fingerprint)
            }
            if (PIN == getRequiredLock()) {
                message =
                    getString(
                        if (hasFingerprintHardware) R.string.connect_verify_message else R.string.connect_verify_message_pin,
                    )
                pinButton =
                    getString(
                        if (pinStatus == ConfigurationStatus.Configured) {
                            R.string.connect_verify_agree
                        } else {
                            R.string.connect_verify_configure_pin
                        },
                    )
            }
        }

        updateButtonSection(binding.connectVerifyFingerprintContainer, binding.connectVerifyFingerprintButton, fingerprintButton)
        updateButtonSection(binding.connectVerifyPinContainer, binding.connectVerifyPinButton, pinButton)
        binding.connectVerifyOr.root.isInvisible = fingerprintButton == null || pinButton == null

        val title =
            when {
                fingerprintButton != null && pinButton != null -> {
                    getString(R.string.connect_verify_title)
                }

                fingerprintButton != null -> {
                    getString(R.string.connect_verify_use_fingerprint_long)
                }

                pinButton != null -> {
                    getString(R.string.connect_verify_use_pin_long)
                }

                else -> {
                    showNoBiometricHardwareError()
                    return
                }
            }

        binding.connectVerifyTitle.text = title
        binding.connectVerifyMessage.text = message
    }

    private fun updateButtonSection(
        container: View,
        button: Button,
        buttonText: String?,
    ) {
        container.isVisible = buttonText != null
        if (buttonText != null) {
            button.text = buttonText
        }
    }

    private fun onFingerprintButtonClicked() {
        FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(
            javaClass.simpleName,
            AnalyticsParamValue.CONTINUE_WITH_FINGERPRINT,
            PersonalIdWorkflow.CONFIGURATION,
        )
        when (BiometricsHelper.checkFingerprintStatus(activity, biometricManager)) {
            ConfigurationStatus.NotAvailable -> {
                showBiometricNotAvailableError()
            }

            ConfigurationStatus.NeedsUpdate -> {
                showBiometricNeedsUpdateError()
            }

            ConfigurationStatus.Configured -> {
                initiateBiometricAuthentication()
            }

            ConfigurationStatus.NotConfigured -> {
                if (!BiometricsHelper.configureFingerprint(activity)) {
                    navigateForward(true)
                }
            }

            ConfigurationStatus.NoHardware -> {
                Unit
            }
        }
    }

    private fun showNoBiometricHardwareError() {
        val message = BiometricsHelper.getNoBiometricHardwareError(requireActivity())
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_ABSENT)
        Logger.log(LogTypes.TYPE_MAINTENANCE, "No biometric hardware during biometric configuration")
        navigateToMessageDisplayForSecurityConfigurationFailure(message, false)
    }

    private fun showBiometricNotAvailableError() {
        val message = BiometricsHelper.getBiometricHardwareUnavailableError(requireActivity())
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_UNAVAILABLE)
        Logger.log(LogTypes.TYPE_MAINTENANCE, "Biometric not available during biometric configuration")
        navigateToMessageDisplayForSecurityConfigurationFailure(message, true)
    }

    private fun showBiometricNeedsUpdateError() {
        val message = BiometricsHelper.getBiometricNeedsUpdateError(requireActivity())
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.MIN_BIOMETRIC_NEEDS_UPDATE)
        Logger.log(LogTypes.TYPE_MAINTENANCE, "Biometric requires update during biometric configuration")
        navigateToMessageDisplayForSecurityConfigurationFailure(message, true)
    }

    private fun initiateBiometricAuthentication() {
        BiometricsHelper.authenticateFingerprint(
            requireActivity(),
            biometricManager,
            biometricCallback,
            BIOMETRIC_TYPE != getRequiredLock(),
        )
    }

    private fun onPinButtonClicked() {
        FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(
            javaClass.simpleName,
            AnalyticsParamValue.CONTINUE_WITH_PIN,
            PersonalIdWorkflow.CONFIGURATION,
        )
        when (BiometricsHelper.checkPinStatus(activity, biometricManager)) {
            ConfigurationStatus.NotAvailable -> {
                showPinNotAvailableError()
            }

            ConfigurationStatus.NeedsUpdate -> {
                showPinNeedsUpdateError()
            }

            ConfigurationStatus.Configured -> {
                initiatePinAuthentication()
            }

            ConfigurationStatus.NotConfigured -> {
                if (!BiometricsHelper.configurePin(activity)) {
                    navigateForward(true)
                }
            }

            ConfigurationStatus.NoHardware -> {
                Unit
            }
        }
    }

    private fun showPinNotAvailableError() {
        val message = BiometricsHelper.getPinHardwareUnavailableError(requireActivity())
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_ABSENT)
        Logger.log(LogTypes.TYPE_MAINTENANCE, "PIN not available during biometric configuration")
        navigateToMessageDisplayForSecurityConfigurationFailure(message, true)
    }

    private fun showPinNeedsUpdateError() {
        val message = BiometricsHelper.getPinNeedsUpdateError(requireActivity())
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.MIN_BIOMETRIC_PIN_NEEDS_UPDATE)
        Logger.log(LogTypes.TYPE_MAINTENANCE, "PIN requires update during biometric configuration")
        navigateToMessageDisplayForSecurityConfigurationFailure(message, true)
    }

    private fun initiatePinAuthentication() {
        BiometricsHelper.authenticatePin(requireActivity(), biometricManager, biometricCallback)
    }

    fun handleFinishedPinActivity(
        requestCode: Int,
        resultCode: Int,
    ) {
        if (requestCode == ConnectConstants.CONFIGURE_BIOMETRIC_REQUEST_CODE) {
            handleBiometricErrorMessage(true)
        }
    }

    private fun navigateForward(enrollmentFailed: Boolean) {
        if (enrollmentFailed) {
            FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.BIOMETRIC_ENROLLMENT_FAILED)
            navigateToBiometricEnrollmentFailed()
            return
        }

        val isConfigured =
            BiometricsHelper.checkFingerprintStatus(activity, biometricManager) == ConfigurationStatus.Configured ||
                BiometricsHelper.checkPinStatus(activity, biometricManager) == ConfigurationStatus.Configured
        if (!isConfigured) return

        storeBiometricInvalidationKey()
        if (!personalIdSessionDataViewModel.personalIdSessionData.demoUser) {
            getNavController().navigate(navigateToOtpScreen())
        } else {
            view?.let {
                showSnackBarWithOk(it, getString(R.string.connect_verify_skip_phone_number)) {
                    getNavController().navigate(navigateToNameScreen())
                }
            }
        }
    }

    /**
     * Generates a biometric linked key in Android Key Store if not already there
     */
    private fun storeBiometricInvalidationKey() {
        val activity = requireActivity() as CommCareActivity<*>
        if (BiometricsHelper.isFingerprintConfigured(activity, biometricManager)) {
            EncryptionKeyProvider(requireContext(), true, BIOMETRIC_INVALIDATION_KEY).getKeyForEncryption()
        }
    }

    private fun navigateToBiometricEnrollmentFailed() {
        navigateToMessageDisplay(
            getString(R.string.connect_biometric_enroll_fail_title),
            getString(R.string.connect_biometric_enroll_fail_message),
            true,
            ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL,
            R.string.connect_biometric_enroll_fail_button,
        )
    }

    private fun navigateToMessageDisplayForSecurityConfigurationFailure(
        errorMessage: String,
        allowRetry: Boolean,
    ) {
        val specifier =
            if (allowRetry) {
                ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_ISSUE_WARNING
            } else {
                ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_FAILED
            }

        navigateToMessageDisplay(
            getString(R.string.personalid_configuration_process_failed_title),
            errorMessage,
            false,
            specifier,
            R.string.ok,
        )
    }

    private fun navigateToOtpScreen(): NavDirections =
        PersonalIdBiometricConfigFragmentDirections.actionPersonalidBiometricConfigToPersonalidOtpPage()

    private fun navigateToNameScreen(): NavDirections =
        PersonalIdBiometricConfigFragmentDirections.actionPersonalidBiometricConfigToPersonalidName()

    override fun navigateToMessageDisplay(
        title: String,
        message: String?,
        isCancellable: Boolean,
        phase: Int,
        buttonText: Int,
    ) {
        val navDirections =
            PersonalIdBiometricConfigFragmentDirections
                .actionPersonalidBiometricConfigToPersonalidMessage(
                    title,
                    requireNotNull(message),
                    phase,
                    getString(buttonText),
                    null,
                ).setIsCancellable(isCancellable)
        binding.root.findNavController().navigate(navDirections)
    }
}
