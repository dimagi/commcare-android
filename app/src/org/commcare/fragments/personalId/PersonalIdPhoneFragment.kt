package org.commcare.fragments.personalId

import android.Manifest
import android.app.Activity
import android.content.DialogInterface
import android.location.Location
import android.os.Bundle
import android.text.method.LinkMovementMethod
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import android.widget.Toast
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AppCompatActivity
import androidx.core.widget.doOnTextChanged
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavDirections
import androidx.navigation.Navigation
import com.google.android.gms.auth.api.identity.Identity
import com.google.android.gms.common.ConnectionResult
import com.google.android.gms.common.GoogleApiAvailability
import com.google.android.gms.common.api.ApiException
import com.google.android.gms.common.api.ResolvableApiException
import com.google.android.play.core.integrity.StandardIntegrityManager.StandardIntegrityToken
import com.google.android.play.core.integrity.model.IntegrityDialogResponseCode.DIALOG_SUCCESSFUL
import com.google.android.play.core.integrity.model.IntegrityDialogTypeCode
import org.commcare.activities.CommCareActivity
import org.commcare.activities.connect.viewmodel.PersonalIdSessionDataViewModel
import org.commcare.android.database.connect.models.PersonalIdSessionData
import org.commcare.android.integrity.IntegrityTokenApiRequestHelper
import org.commcare.android.integrity.IntegrityTokenViewModel
import org.commcare.android.logging.ReportingUtils
import org.commcare.connect.ConnectConstants
import org.commcare.connect.ConnectConstants.NETWORK_ACTIVITY_ID
import org.commcare.connect.network.base.BaseApiHandler.PersonalIdApiSubErrorCodes
import org.commcare.connect.network.base.BaseApiHandler.PersonalIdOrConnectApiErrorCodes
import org.commcare.connect.network.base.PersonalIdOrConnectApiErrorHandler
import org.commcare.connect.network.personalId.PersonalIdApiHandler
import org.commcare.dalvik.BuildConfig
import org.commcare.dalvik.R
import org.commcare.dalvik.databinding.ScreenPersonalidPhonenoBinding
import org.commcare.fragments.extensions.hasLiveView
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.location.CommCareLocationController
import org.commcare.location.CommCareLocationControllerFactory
import org.commcare.location.CommCareLocationListener
import org.commcare.location.LocationRequestFailureHandler
import org.commcare.util.LogTypes
import org.commcare.utils.DeviceIdentifier
import org.commcare.utils.GeoUtils
import org.commcare.utils.KeyboardHelper
import org.commcare.utils.Permissions
import org.commcare.utils.PhoneNumberHelper
import org.javarosa.core.services.Logger

class PersonalIdPhoneFragment :
    BasePersonalIdFragment(),
    CommCareLocationListener {
    private lateinit var binding: ScreenPersonalidPhonenoBinding
    private lateinit var phoneNumberHelper: PhoneNumberHelper
    private lateinit var personalIdSessionDataViewModel: PersonalIdSessionDataViewModel
    private lateinit var integrityTokenApiRequestHelper: IntegrityTokenApiRequestHelper
    private lateinit var locationController: CommCareLocationController
    private lateinit var locationPermissionLauncher: ActivityResultLauncher<Array<String>>
    private lateinit var resolutionLauncher: ActivityResultLauncher<IntentSenderRequest>
    private lateinit var playServicesResolutionLauncher: ActivityResultLauncher<IntentSenderRequest>
    private var shouldShowPhoneHintDialog = true
    private var phone: String? = null
    private var location: Location? = null
    private var playServicesError: String? = null
    private var isRequestInProgress = false

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = ScreenPersonalidPhonenoBinding.inflate(inflater, container, false)
        phoneNumberHelper = PhoneNumberHelper.getInstance(requireActivity())
        setTitle(R.string.connect_registration_title)
        personalIdSessionDataViewModel =
            ViewModelProvider(requireActivity())[PersonalIdSessionDataViewModel::class.java]
        locationController = CommCareLocationControllerFactory.getLocationController(requireActivity(), this)
        integrityTokenApiRequestHelper = IntegrityTokenApiRequestHelper(viewLifecycleOwner)
        initializeUi()
        registerLaunchers()
        return binding.root
    }

    override fun onViewCreated(
        view: View,
        savedInstanceState: Bundle?,
    ) {
        super.onViewCreated(view, savedInstanceState)
        checkGooglePlayServices()
    }

    override fun onResume() {
        super.onResume()
        if (!isOnPermissionErrorScreen()) {
            locationController.start()
        }
    }

    override fun onPause() {
        super.onPause()
        locationController.stop()
    }

    override fun onDestroyView() {
        super.onDestroyView()
        locationController.destroy()
        destroyKeyboardScrollListener(binding.scrollView)
    }

    private fun setLocationToolTip(location: Location?) {
        val locationFound = location != null
        binding.groupTooltip.visibility = View.VISIBLE
        binding.ivLocation.setImageResource(
            if (locationFound) R.drawable.ic_place else R.drawable.ic_connect_delivery_rejected,
        )
        binding.tvLocation.setText(
            if (locationFound) R.string.personalid_using_your_location else R.string.personalid_no_location_found,
        )
        binding.tooltipText.movementMethod = LinkMovementMethod.getInstance()
        binding.tooltipText.setText(
            if (locationFound) {
                R.string.personalid_tooltip_location_success_message
            } else {
                R.string.personalid_tooltip_location_failure_message
            },
        )
    }

    private fun checkGooglePlayServices() {
        val googleApiAvailability = GoogleApiAvailability.getInstance()
        val status = googleApiAvailability.isGooglePlayServicesAvailable(requireActivity())
        if (status == ConnectionResult.SUCCESS) {
            return
        }
        val error = "play_services_$status"
        playServicesError = error
        Logger.log(LogTypes.TYPE_MAINTENANCE, "Google Play Services issue:$error")
        if (googleApiAvailability.isUserResolvableError(status)) {
            googleApiAvailability.showErrorDialogFragment(
                requireActivity(),
                status,
                playServicesResolutionLauncher,
            ) { onConfigurationFailure(error, getString(R.string.play_service_update_error)) }
        } else {
            onConfigurationFailure(error, getString(R.string.play_service_update_error))
        }
    }

    private fun initializeUi() {
        if (binding.countryCode.text
                .toString()
                .isEmpty()
        ) {
            binding.countryCode.setText(phoneNumberHelper.defaultCountryCode)
        }
        binding.checkText.movementMethod = LinkMovementMethod.getInstance()
        setupKeyboardScrollListener(binding.scrollView)
        setupListeners()
        setUpEnterKeyAction(binding.connectPrimaryPhoneInput)
        updateContinueButtonState()
    }

    private fun setupListeners() {
        binding.ivLocationInfo.setOnClickListener {
            binding.groupTooltipInfo.visibility =
                if (binding.groupTooltipInfo.visibility == View.VISIBLE) View.GONE else View.VISIBLE
        }
        binding.firstLayout.setOnClickListener {
            if (binding.groupTooltipInfo.visibility == View.VISIBLE) {
                binding.groupTooltipInfo.visibility = View.GONE
            }
        }
        binding.connectConsentCheck.setOnClickListener { updateContinueButtonState() }
        binding.personalidPhoneContinueButton.setOnClickListener { onContinueClicked() }

        val phoneHintLauncher = registerPhoneHintLauncher()
        val focusChangeListener =
            View.OnFocusChangeListener { _, hasFocus ->
                if (hasFocus && shouldShowPhoneHintDialog) {
                    PhoneNumberHelper.requestPhoneNumberHint(phoneHintLauncher, requireActivity())
                    shouldShowPhoneHintDialog = false
                }
            }

        binding.connectPrimaryPhoneInput.doOnTextChanged { _, _, _, _ -> updateContinueButtonState() }
        binding.countryCode.addTextChangedListener(phoneNumberHelper.getCountryCodeWatcher(binding.countryCode))
        binding.connectPrimaryPhoneInput.onFocusChangeListener = focusChangeListener
        binding.countryCode.onFocusChangeListener = focusChangeListener
    }

    private fun registerPhoneHintLauncher(): ActivityResultLauncher<IntentSenderRequest> =
        registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
            val data = result.data
            if (result.resultCode == Activity.RESULT_OK && data != null) {
                try {
                    displayPhoneNumber(Identity.getSignInClient(requireActivity()).getPhoneNumberFromIntent(data))
                } catch (e: ApiException) {
                    Toast.makeText(context, R.string.error_occured, Toast.LENGTH_SHORT).show()
                }
            } else {
                requireActivity().currentFocus?.let { KeyboardHelper.showKeyboardOnInput(requireActivity(), it) }
            }
        }

    override fun keyboardEnterPressed() {
        if (allowedToContinue()) {
            onContinueClicked()
        } else {
            KeyboardHelper.hideVirtualKeyboard(requireActivity())
        }
    }

    private fun updateContinueButtonState() {
        if (!isRequestInProgress) {
            enableContinueButton(allowedToContinue())
        }
    }

    private fun allowedToContinue(): Boolean {
        val enteredPhone = buildEnteredPhoneNumber()
        phone = enteredPhone
        return phoneNumberHelper.isValidPhoneNumber(enteredPhone) &&
            binding.connectConsentCheck.isChecked &&
            location != null
    }

    private fun buildEnteredPhoneNumber(): String =
        PhoneNumberHelper.buildPhoneNumber(
            binding.countryCode.text.toString(),
            binding.connectPrimaryPhoneInput.text.toString(),
        )

    private fun displayPhoneNumber(fullPhoneNumber: String?) {
        if (fullPhoneNumber.isNullOrEmpty()) return

        val countryCode = phoneNumberHelper.getCountryCode(fullPhoneNumber)
        val nationalNumber = phoneNumberHelper.getNationalNumber(fullPhoneNumber)
        if (countryCode != -1 && nationalNumber != -1L) {
            binding.connectPrimaryPhoneInput.setText(nationalNumber.toString())
            binding.countryCode.setText(phoneNumberHelper.formatCountryCode(countryCode))
        }
    }

    private fun onContinueClicked() {
        FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(
            javaClass.simpleName,
            null,
            PersonalIdWorkflow.CONFIGURATION,
        )
        enableContinueButton(false)
        startConfigurationRequest()
    }

    private fun enableContinueButton(isEnabled: Boolean) {
        binding.personalidPhoneContinueButton.isEnabled = isEnabled
    }

    private fun startConfigurationRequest() {
        setRequestProgressState(true)
        clearError()
        val enteredPhone = buildEnteredPhoneNumber()
        phone = enteredPhone

        val body =
            hashMapOf(
                "phone_number" to enteredPhone,
                "application_id" to requireContext().packageName,
                "gps_location" to GeoUtils.locationToString(location),
                "cc_device_id" to ReportingUtils.getDeviceId(),
            )
        DeviceIdentifier.getDeviceModel()?.let { body["device"] = it }

        fetchIntegrityTokenAndStartConfiguration(body)
    }

    private fun fetchIntegrityTokenAndStartConfiguration(body: HashMap<String, String>) {
        integrityTokenApiRequestHelper.withIntegrityToken(
            body,
            object : IntegrityTokenViewModel.IntegrityTokenCallback {
                override fun onTokenReceived(
                    requestHash: String,
                    integrityTokenResponse: StandardIntegrityToken,
                ) {
                    makeStartConfigurationCall(requestHash, body, integrityTokenResponse)
                }

                override fun onTokenFailure(exception: Exception) {
                    val errorCode = IntegrityTokenApiRequestHelper.getCodeForException(exception)
                    FirebaseAnalyticsUtil.reportPersonalIdConfigurationIntegritySubmission(errorCode)
                    makeStartConfigurationCall(null, body, null)
                }
            },
        )
    }

    private fun makeStartConfigurationCall(
        requestHash: String?,
        body: HashMap<String, String>,
        integrityTokenResponse: StandardIntegrityToken?,
    ) {
        val token = integrityTokenResponse?.token() ?: ""

        // Create the session data before the API call so that failure subcodes can be recorded on it.
        val newSessionData = PersonalIdSessionData()
        personalIdSessionDataViewModel.personalIdSessionData = newSessionData

        object : PersonalIdApiHandler<PersonalIdSessionData>() {
            override fun onSuccess(sessionData: PersonalIdSessionData) {
                if (!hasLiveView()) {
                    return
                }
                setRequestProgressState(false)
                val currentSessionData = personalIdSessionDataViewModel.personalIdSessionData
                currentSessionData.phoneNumber = phone

                FirebaseAnalyticsUtil.flagPersonalIDDemoUser(sessionData.demoUser)

                if (currentSessionData.token != null) {
                    onConfigurationSuccess()
                } else {
                    // The API returned success but with a failure code
                    val failureCode = currentSessionData.sessionFailureCode
                    Logger.log(LogTypes.TYPE_MAINTENANCE, "Start Config API failed with $failureCode")
                    onConfigurationFailure(
                        failureCode.toString(),
                        getString(R.string.personalid_configuration_process_failed_subtitle),
                    )
                }
            }

            override fun onFailure(
                failureCode: PersonalIdOrConnectApiErrorCodes,
                t: Throwable?,
            ) {
                if (!hasLiveView()) {
                    return
                }
                setRequestProgressState(false)
                if (handleCommonSignupFailures(failureCode)) {
                    return
                }

                val subCode = personalIdSessionDataViewModel.personalIdSessionData.sessionFailureSubcode
                when (failureCode) {
                    PersonalIdOrConnectApiErrorCodes.FORBIDDEN_ERROR -> {
                        onIntegrityConfigurationError()
                    }

                    PersonalIdOrConnectApiErrorCodes.INTEGRITY_ERROR -> {
                        handleIntegritySubError(integrityTokenResponse, subCode)
                    }

                    PersonalIdOrConnectApiErrorCodes.MISSING_DATA_ERROR -> {
                        handleMissingDataError(failureCode, t, subCode, token)
                    }

                    else -> {
                        navigateFailure(failureCode, t)
                    }
                }
            }
        }.makeStartConfigurationCall(requireActivity(), body, token, requestHash ?: "", newSessionData)
    }

    private fun handleMissingDataError(
        failureCode: PersonalIdOrConnectApiErrorCodes,
        t: Throwable?,
        subCode: String?,
        token: String,
    ) {
        if (subCode == PersonalIdApiSubErrorCodes.INTEGRITY_HEADERS.name) {
            val reason =
                if (token.isNotEmpty()) {
                    "Missing integrity headers even when token is present"
                } else {
                    "Missing integrity headers due to an empty token"
                }
            Logger.exception("Missing Data error related to Integrity check headers", Exception(reason))
            onIntegrityConfigurationError()
        } else {
            Logger.exception(
                "Personal ID start configuration failed",
                Exception("Missing Data error with subcode $subCode"),
            )
            navigateFailure(failureCode, t)
        }
    }

    private fun setRequestProgressState(inProgress: Boolean) {
        isRequestInProgress = inProgress
        val commCareActivity = activity as? CommCareActivity<*> ?: return
        commCareActivity.runOnUiThread {
            if (inProgress) {
                commCareActivity.showProgressDialogIfNeeded(NETWORK_ACTIVITY_ID)
            } else {
                commCareActivity.dismissProgressDialogForTask(NETWORK_ACTIVITY_ID)
            }
        }
    }

    private fun onIntegrityConfigurationError() {
        onConfigurationFailure(
            AnalyticsParamValue.START_CONFIGURATION_INTEGRITY_CHECK_FAILURE,
            getString(R.string.personalid_configuration_process_failed_subtitle),
        )
    }

    private fun handleIntegritySubError(
        tokenResponse: StandardIntegrityToken?,
        subError: String?,
    ) {
        val subErrorCode = PersonalIdApiSubErrorCodes.entries.firstOrNull { it.name == subError }
        if (subErrorCode == PersonalIdApiSubErrorCodes.UNLICENSED_APP_ERROR && tokenResponse != null) {
            showIntegrityCheckDialog(tokenResponse, IntegrityDialogTypeCode.GET_LICENSED, subErrorCode.name)
        } else {
            onConfigurationFailure(
                subError.toString(),
                getString(R.string.personalid_configuration_process_failed_subtitle),
            )
        }
    }

    private fun showIntegrityCheckDialog(
        tokenResponse: StandardIntegrityToken,
        codeType: Int,
        subError: String,
    ) {
        tokenResponse
            .showDialog(requireActivity(), codeType)
            .addOnSuccessListener { result ->
                if (result == DIALOG_SUCCESSFUL) {
                    // Let the user retry the integrity token check
                    enableContinueButton(true)
                } else {
                    handleIntegrityFailure(subError, "User has cancelled the integrity dialog $result")
                }
            }.addOnFailureListener { e ->
                handleIntegrityFailure(subError, "Integrity dialog failed to launch ${e.message}")
            }
    }

    private fun handleIntegrityFailure(
        subError: String,
        logMessage: String,
    ) {
        Logger.log(LogTypes.TYPE_MAINTENANCE, logMessage)
        enableContinueButton(false)
        onConfigurationFailure(subError, getString(R.string.personalid_configuration_process_failed_subtitle))
    }

    private fun onConfigurationSuccess() {
        val directions =
            if (BuildConfig.IS_QA_AUTOMATION) {
                PersonalIdPhoneFragmentDirections.actionPersonalidPhoneFragmentToPersonalidName()
            } else {
                PersonalIdPhoneFragmentDirections.actionPersonalidPhoneFragmentToPersonalidBiometricConfig()
            }
        Navigation.findNavController(binding.personalidPhoneContinueButton).navigate(directions)
    }

    private fun navigateFailure(
        failureCode: PersonalIdOrConnectApiErrorCodes,
        t: Throwable?,
    ) {
        showError(PersonalIdOrConnectApiErrorHandler.handle(requireActivity(), failureCode, t))
        if (failureCode.shouldAllowRetry()) {
            enableContinueButton(true)
        }
    }

    private fun clearError() {
        binding.personalidPhoneError.visibility = View.GONE
        binding.personalidPhoneError.text = ""
    }

    private fun showError(error: String) {
        binding.personalidPhoneError.visibility = View.VISIBLE
        binding.personalidPhoneError.text = error
    }

    override fun onLocationResult(result: Location) {
        location = result
        setLocationToolTip(result)
        updateContinueButtonState()
    }

    override fun onLocationRequestFailure(failure: CommCareLocationListener.Failure) {
        LocationRequestFailureHandler.handleFailure(
            failure,
            object : LocationRequestFailureHandler.LocationResolutionCallback {
                override fun onResolvableException(exception: ResolvableApiException) {
                    try {
                        resolutionLauncher.launch(IntentSenderRequest.Builder(exception.resolution).build())
                    } catch (e: Exception) {
                        navigateToLocationServiceError()
                    }
                }

                override fun onNonResolvableFailure() {
                    handleNoLocationServiceProviders()
                }
            },
        )
    }

    private fun handleNoLocationServiceProviders() {
        val onCancelListener =
            DialogInterface.OnCancelListener {
                location = null
                navigateToLocationServiceError()
            }
        val onChangeListener =
            DialogInterface.OnClickListener { dialog, which ->
                when (which) {
                    DialogInterface.BUTTON_POSITIVE -> {
                        GeoUtils.goToProperLocationSettingsScreen(requireActivity())
                    }

                    DialogInterface.BUTTON_NEGATIVE -> {
                        location = null
                        navigateToLocationServiceError()
                    }
                }
                dialog.dismiss()
            }
        GeoUtils.showNoGpsDialog(requireActivity() as AppCompatActivity, onChangeListener, onCancelListener)
    }

    override fun onLocationRequestStart() = Unit

    private fun isOnPermissionErrorScreen(): Boolean =
        Navigation.findNavController(requireView()).currentDestination?.id == R.id.personalid_message_display

    private fun registerLaunchers() {
        locationPermissionLauncher =
            registerForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
                val allPermissionsGranted = !Permissions.missingAppPermission(requireActivity(), REQUIRED_PERMISSIONS)
                if (allPermissionsGranted) {
                    locationController.start()
                } else {
                    navigateToPermissionErrorMessageDisplay(R.string.personalid_grant_location_permission)
                }
            }

        resolutionLauncher =
            registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
                setLocationToolTip(location)
                if (result.resultCode != Activity.RESULT_OK) {
                    navigateToLocationServiceError()
                }
            }

        playServicesResolutionLauncher =
            registerForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { result ->
                if (result.resultCode != Activity.RESULT_OK) {
                    onConfigurationFailure(
                        playServicesError.toString(),
                        getString(R.string.play_service_update_error),
                    )
                }
            }
    }

    override fun navigateToMessageDisplay(
        title: String,
        message: String?,
        isCancellable: Boolean,
        phase: Int,
        buttonText: Int,
    ) {
        val navDirections: NavDirections =
            PersonalIdPhoneFragmentDirections
                .actionPersonalidPhoneFragmentToPersonalidMessageDisplay(
                    title,
                    message.orEmpty(),
                    phase,
                    getString(buttonText),
                    null,
                ).setIsCancellable(isCancellable)
        Navigation.findNavController(binding.personalidPhoneContinueButton).navigate(navDirections)
    }

    private fun navigateToLocationServiceError() {
        navigateToPermissionErrorMessageDisplay(R.string.personalid_grant_location_service)
    }

    private fun navigateToPermissionErrorMessageDisplay(buttonText: Int) {
        if (!isOnPermissionErrorScreen()) {
            navigateToMessageDisplay(
                getString(R.string.personalid_grant_location_service),
                getString(R.string.personalid_location_permission_error),
                true,
                ConnectConstants.PERSONALID_LOCATION_PERMISSION_FAILURE,
                buttonText,
            )
        }
    }

    override fun missingPermissions() {
        if (!Permissions.shouldShowPermissionRationale(requireActivity(), REQUIRED_PERMISSIONS)) {
            locationPermissionLauncher.launch(REQUIRED_PERMISSIONS)
        }
    }

    override fun onLocationServiceChange(locationServiceEnabled: Boolean) {
        if (!locationServiceEnabled) {
            location = null
            setLocationToolTip(null)
            updateContinueButtonState()
        }
    }

    companion object {
        private val REQUIRED_PERMISSIONS =
            arrayOf(Manifest.permission.ACCESS_COARSE_LOCATION, Manifest.permission.ACCESS_FINE_LOCATION)
    }
}
