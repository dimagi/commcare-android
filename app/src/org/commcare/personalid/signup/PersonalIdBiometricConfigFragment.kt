package org.commcare.personalid.signup

import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Button
import android.widget.Toast
import androidx.annotation.StringRes
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.core.view.isInvisible
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.findNavController
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ScreenPersonalidVerifyBinding
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.auth.BIOMETRIC_INVALIDATION_KEY
import org.commcare.personalid.core.auth.BiometricsHelper
import org.commcare.personalid.core.auth.BiometricsHelper.ConfigurationStatus
import org.commcare.personalid.core.model.PersonalIdSessionData.Companion.BIOMETRIC_TYPE
import org.commcare.personalid.core.model.PersonalIdSessionData.Companion.PIN
import org.commcare.personalid.core.ui.PersonalIdWorkflow
import org.commcare.personalid.core.ui.base.BasePersonalIdFragment
import org.commcare.util.LogTypes
import org.commcare.utils.EncryptionKeyProvider
import org.commcare.views.ViewUtil.showSnackBarWithOk
import org.javarosa.core.services.Logger

/**
 * PersonalID sign-up step that has the user set up, then confirm, the fingerprint or device PIN
 * the server requires.
 */
open class PersonalIdBiometricConfigFragment : BasePersonalIdFragment() {
    private lateinit var biometricManager: BiometricManager
    private lateinit var biometricCallback: BiometricPrompt.AuthenticationCallback
    private lateinit var binding: ScreenPersonalidVerifyBinding
    private lateinit var personalIdSessionDataViewModel: PersonalIdSessionDataViewModel

    private val requiredLock: String?
        get() = personalIdSessionDataViewModel.personalIdSessionData.requiredLock

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        personalIdSessionDataViewModel =
            ViewModelProvider(requireActivity())[PersonalIdSessionDataViewModel::class.java]
        BiometricsHelper.checkForValidSecurityType(requiredLock)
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

    private fun createBiometricCallback() =
        object : BiometricPrompt.AuthenticationCallback() {
            override fun onAuthenticationError(
                errorCode: Int,
                errString: CharSequence,
            ) {
                super.onAuthenticationError(errorCode, errString)
                Logger.exception(
                    "Biometric error",
                    Exception("Biometric error without PIN fallback: $errString ($errorCode)"),
                )
                binding.errorTextView.isVisible = true
                binding.errorTextView.text = BiometricsHelper.getBiometricError(errorCode, requireContext())
            }

            override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                super.onAuthenticationSucceeded(result)
                continueAfterAuthentication()
                binding.errorTextView.isVisible = false
            }

            override fun onAuthenticationFailed() {
                super.onAuthenticationFailed()
                binding.errorTextView.isVisible = false
                Toast.makeText(requireActivity(), R.string.personalid_authentication_failed, Toast.LENGTH_SHORT).show()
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
            currentEntry?.destination?.id == R.id.personalid_message_display &&
                currentEntry?.arguments?.let { PersonalIdMessageFragmentArgs.fromBundle(it).callingClass } ==
                ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL
        val isRequiredLockConfigured =
            if (requiredLock == PIN) {
                BiometricsHelper.isAnyBiometricConfigured(requireContext(), biometricManager)
            } else {
                BiometricsHelper.isFingerprintConfigured(requireContext(), biometricManager)
            }

        when {
            isBiometricErrMessageShowing && isRequiredLockConfigured -> {
                navController.navigateUp()
            }

            fromBiometricSettingsActivity && !isBiometricErrMessageShowing && !isRequiredLockConfigured -> {
                showEnrollmentFailure()
            }
        }
    }

    private fun updateUiBasedOnMinSecurityRequired() {
        handleBiometricErrorMessage(fromBiometricSettingsActivity = false)

        val fingerprintStatus = BiometricsHelper.checkFingerprintStatus(requireContext(), biometricManager)
        val pinStatus = BiometricsHelper.checkPinStatus(requireContext(), biometricManager)
        val isFingerprintConfigured = fingerprintStatus == ConfigurationStatus.Configured
        val hasFingerprintHardware = fingerprintStatus != ConfigurationStatus.NoHardware
        // A configured fingerprint satisfies both PIN and BIOMETRIC_TYPE, so PIN is only offered without one
        val offerPin = !isFingerprintConfigured && requiredLock == PIN

        val fingerprintButtonText =
            when {
                isFingerprintConfigured -> R.string.connect_verify_agree
                hasFingerprintHardware -> R.string.connect_verify_configure_fingerprint
                else -> null
            }
        val pinButtonText =
            when {
                !offerPin -> null
                pinStatus == ConfigurationStatus.Configured -> R.string.connect_verify_agree
                else -> R.string.connect_verify_configure_pin
            }

        updateButtonSection(binding.connectVerifyFingerprintContainer, binding.connectVerifyFingerprintButton, fingerprintButtonText)
        updateButtonSection(binding.connectVerifyPinContainer, binding.connectVerifyPinButton, pinButtonText)
        binding.connectVerifyOr.root.isInvisible = fingerprintButtonText == null || pinButtonText == null

        if (fingerprintButtonText == null && pinButtonText == null) {
            showNoBiometricHardwareError()
            return
        }

        val title =
            when {
                fingerprintButtonText == null -> R.string.connect_verify_use_pin_long
                pinButtonText == null -> R.string.connect_verify_use_fingerprint_long
                else -> R.string.connect_verify_title
            }
        val message =
            when {
                isFingerprintConfigured -> R.string.connect_verify_fingerprint_configured
                offerPin && hasFingerprintHardware -> R.string.connect_verify_message
                offerPin -> R.string.connect_verify_message_pin
                else -> R.string.connect_verify_message_fingerprint
            }

        binding.connectVerifyTitle.setText(title)
        binding.connectVerifyMessage.setText(message)
    }

    private fun updateButtonSection(
        container: View,
        button: Button,
        @StringRes buttonText: Int?,
    ) {
        container.isVisible = buttonText != null
        buttonText?.let { button.setText(it) }
    }

    private fun onFingerprintButtonClicked() {
        FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(
            javaClass.simpleName,
            AnalyticsParamValue.CONTINUE_WITH_FINGERPRINT,
            PersonalIdWorkflow.CONFIGURATION,
        )
        when (BiometricsHelper.checkFingerprintStatus(activity, biometricManager)) {
            ConfigurationStatus.NotAvailable -> {
                reportConfigurationFailure(
                    AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_UNAVAILABLE,
                    "Biometric not available during biometric configuration",
                    BiometricsHelper.getBiometricHardwareUnavailableError(requireActivity()),
                    allowRetry = true,
                )
            }

            ConfigurationStatus.NeedsUpdate -> {
                reportConfigurationFailure(
                    AnalyticsParamValue.MIN_BIOMETRIC_NEEDS_UPDATE,
                    "Biometric requires update during biometric configuration",
                    BiometricsHelper.getBiometricNeedsUpdateError(requireActivity()),
                    allowRetry = true,
                )
            }

            ConfigurationStatus.Configured -> {
                BiometricsHelper.authenticateFingerprint(
                    requireActivity(),
                    biometricManager,
                    biometricCallback,
                    requiredLock != BIOMETRIC_TYPE,
                )
            }

            ConfigurationStatus.NotConfigured -> {
                if (!BiometricsHelper.configureFingerprint(activity)) {
                    showEnrollmentFailure()
                }
            }

            ConfigurationStatus.NoHardware -> {}
        }
    }

    private fun onPinButtonClicked() {
        FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(
            javaClass.simpleName,
            AnalyticsParamValue.CONTINUE_WITH_PIN,
            PersonalIdWorkflow.CONFIGURATION,
        )
        when (BiometricsHelper.checkPinStatus(activity, biometricManager)) {
            ConfigurationStatus.NotAvailable -> {
                reportConfigurationFailure(
                    AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_ABSENT,
                    "PIN not available during biometric configuration",
                    BiometricsHelper.getPinHardwareUnavailableError(requireActivity()),
                    allowRetry = true,
                )
            }

            ConfigurationStatus.NeedsUpdate -> {
                reportConfigurationFailure(
                    AnalyticsParamValue.MIN_BIOMETRIC_PIN_NEEDS_UPDATE,
                    "PIN requires update during biometric configuration",
                    BiometricsHelper.getPinNeedsUpdateError(requireActivity()),
                    allowRetry = true,
                )
            }

            ConfigurationStatus.Configured -> {
                BiometricsHelper.authenticatePin(requireActivity(), biometricManager, biometricCallback)
            }

            ConfigurationStatus.NotConfigured -> {
                if (!BiometricsHelper.configurePin(activity)) {
                    showEnrollmentFailure()
                }
            }

            ConfigurationStatus.NoHardware -> {}
        }
    }

    private fun showNoBiometricHardwareError() {
        if (getNavController().currentDestination?.id != R.id.personalid_biometric_config) return

        reportConfigurationFailure(
            AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_ABSENT,
            "No biometric hardware during biometric configuration",
            BiometricsHelper.getNoBiometricHardwareError(requireActivity()),
            allowRetry = false,
        )
    }

    private fun reportConfigurationFailure(
        failureCause: String,
        logMessage: String,
        errorMessage: String,
        allowRetry: Boolean,
    ) {
        Logger.log(LogTypes.TYPE_MAINTENANCE, logMessage)
        onConfigurationFailure(
            failureCause,
            errorMessage,
            if (allowRetry) {
                ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_ISSUE_WARNING
            } else {
                ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_FAILED
            },
        )
    }

    /**
     * Called on return from the system's fingerprint or PIN enrollment screen. [resultCode] is
     * ignored because that screen can report RESULT_CANCELED even after the user enrolls.
     */
    fun handleFinishedPinActivity(
        requestCode: Int,
        resultCode: Int,
    ) {
        if (requestCode == ConnectConstants.CONFIGURE_BIOMETRIC_REQUEST_CODE) {
            handleBiometricErrorMessage(fromBiometricSettingsActivity = true)
        }
    }

    private fun showEnrollmentFailure() {
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(AnalyticsParamValue.BIOMETRIC_ENROLLMENT_FAILED)
        navigateToMessageDisplay(
            getString(R.string.connect_biometric_enroll_fail_title),
            getString(R.string.connect_biometric_enroll_fail_message),
            isCancellable = true,
            ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL,
            R.string.connect_biometric_enroll_fail_button,
        )
    }

    private fun continueAfterAuthentication() {
        if (!BiometricsHelper.isAnyBiometricConfigured(requireContext(), biometricManager)) return

        storeBiometricInvalidationKey()
        if (personalIdSessionDataViewModel.personalIdSessionData.demoUser) {
            view?.let {
                showSnackBarWithOk(it, getString(R.string.connect_verify_skip_phone_number)) {
                    getNavController().navigate(
                        PersonalIdBiometricConfigFragmentDirections.actionPersonalidBiometricConfigToPersonalidName(),
                    )
                }
            }
        } else {
            getNavController().navigate(
                PersonalIdBiometricConfigFragmentDirections.actionPersonalidBiometricConfigToPersonalidOtpPage(),
            )
        }
    }

    /**
     * Generates a biometric linked key in Android Key Store if not already there
     */
    private fun storeBiometricInvalidationKey() {
        if (BiometricsHelper.isFingerprintConfigured(requireContext(), biometricManager)) {
            EncryptionKeyProvider(requireContext(), true, BIOMETRIC_INVALIDATION_KEY).getKeyForEncryption()
        }
    }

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
