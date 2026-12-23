package org.commcare.personalid.signup

import android.os.Bundle
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.findNavController
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.dalvik.R
import org.commcare.fragments.extensions.hasLiveView
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.commcare.personalid.core.model.PersonalIdSessionData
import org.commcare.personalid.core.network.PersonalIdApiHandler
import org.commcare.personalid.core.network.base.PersonalIdOrConnectApiErrorHandler
import org.commcare.personalid.core.session.PersonalIdUserPreferences
import org.commcare.personalid.core.ui.EmailWorkFlow
import org.commcare.personalid.core.ui.base.BasePersonalIdEmailVerificationFragment

/**
 * Fragment for email verification during PersonalID configuration workflows - registration, recovery, and forgot backup code.
 */
class PersonalIdConfigurationEmailVerificationFragment : BasePersonalIdEmailVerificationFragment() {
    private var personalIdSessionData: PersonalIdSessionData? = null

    private fun args() = PersonalIdConfigurationEmailVerificationFragmentArgs.fromBundle(requireArguments())

    override fun resolveEmail(): String = args().email

    override fun displayEmail(): String = args().email

    override fun emailForApiCall(): String? = if (workflow == EmailWorkFlow.FORGOT_BACKUP_CODE_RECOVERY) null else super.emailForApiCall()

    override fun resolveWorkflow(): EmailWorkFlow = args().workflow

    override fun resolveEmailOtpRequestCount(): Int = args().emailOtpRequestCount

    override fun onCreate(savedInstanceState: Bundle?) {
        personalIdSessionData =
            ViewModelProvider(requireActivity())
                .get(PersonalIdSessionDataViewModel::class.java)
                .personalIdSessionData
        super.onCreate(savedInstanceState)
    }

    override fun getSessionData(): PersonalIdSessionData? = personalIdSessionData

    // Only offer to skip where we have somewhere to send the user next.
    override fun canSkipEmailVerification(): Boolean = workflow == EmailWorkFlow.REGISTRATION || workflow == EmailWorkFlow.RECOVERY

    override fun doVerifyOtpRequest(otp: String) {
        if (workflow == EmailWorkFlow.FORGOT_BACKUP_CODE_RECOVERY) {
            submitOtpViaCompleteRecovery(otp)
        } else {
            super.doVerifyOtpRequest(otp)
        }
    }

    private fun submitOtpViaCompleteRecovery(otp: String) {
        object : PersonalIdApiHandler<PersonalIdSessionData>() {
            override fun onSuccess(sessionData: PersonalIdSessionData) {
                if (!hasLiveView()) return
                if (sessionData.dbKey != null) {
                    onEmailVerified()
                } else {
                    onEmailVerificationFailure(
                        PersonalIdOrConnectApiErrorCodes.UNKNOWN_ERROR,
                        null,
                    )
                }
            }

            override fun onFailure(
                errorCode: PersonalIdOrConnectApiErrorCodes,
                t: Throwable?,
            ) {
                if (!hasLiveView()) return
                onEmailVerificationFailure(errorCode, t)
            }
        }.completeRecoveryWithEmailOtp(requireActivity(), otp, personalIdSessionData!!)
    }

    override fun onEmailVerified() {
        when (workflow) {
            EmailWorkFlow.RECOVERY -> {
                personalIdSessionData!!.email = enteredEmail
                val user = ConnectUserDatabaseUtil.getUser()
                user.email = enteredEmail
                ConnectUserDatabaseUtil.storeUser(user)
                navigateToRecoverySuccess()
            }

            EmailWorkFlow.REGISTRATION -> {
                personalIdSessionData!!.email = enteredEmail
                navigateToPhotoCapture()
            }

            EmailWorkFlow.FORGOT_BACKUP_CODE_RECOVERY -> {
                finalizeRecovery()
                PersonalIdUserPreferences.setPendingBackupCode(true)
                binding.root.findNavController().navigate(
                    PersonalIdConfigurationEmailVerificationFragmentDirections
                        .actionPersonalidEmailVerificationToSetNewBackupCode(),
                )
            }

            else -> {
                throw IllegalStateException("Unexpected workflow: $workflow")
            }
        }
    }

    override fun proceedWithoutEmail() {
        when (workflow) {
            EmailWorkFlow.RECOVERY -> {
                navigateToRecoverySuccess()
            }

            EmailWorkFlow.REGISTRATION -> {
                navigateToPhotoCapture()
            }

            else -> {
                throw IllegalArgumentException("Unexpected workflow: $workflow")
            }
        }
    }

    fun navigateToPhotoCapture() {
        binding.root.findNavController().navigate(
            PersonalIdConfigurationEmailVerificationFragmentDirections
                .actionPersonalidEmailVerificationToPersonalidPhotoCapture(),
        )
    }

    private fun finalizeRecovery() {
        val recoveryMethod =
            if (workflow == EmailWorkFlow.FORGOT_BACKUP_CODE_RECOVERY) {
                AnalyticsParamValue.CCC_RECOVERY_METHOD_EMAIL_OTP
            } else {
                AnalyticsParamValue.CCC_RECOVERY_METHOD_BACKUPCODE
            }
        PersonalIdRecoveryCompleter.finalizeAccountRecovery(
            requireActivity(),
            personalIdSessionData!!,
            recoveryMethod,
        )
    }

    private fun navigateToRecoverySuccess() {
        navigateToMessageDisplay(
            getString(R.string.connect_recovery_success_title),
            getString(R.string.connect_recovery_success_message),
            isCancellable = false,
            phase = org.commcare.connect.core.utils.ConnectConstants.PERSONALID_RECOVERY_SUCCESS,
            buttonText = R.string.ok,
        )
    }

    override fun navigateToMessageDisplay(
        title: String,
        message: String?,
        isCancellable: Boolean,
        phase: Int,
        buttonText: Int,
    ) {
        binding.root.findNavController().navigate(
            PersonalIdConfigurationEmailVerificationFragmentDirections
                .actionPersonalidEmailVerificationToPersonalidMessage(
                    title,
                    message.orEmpty(),
                    phase,
                    getString(buttonText),
                    null,
                ).setIsCancellable(isCancellable),
        )
    }
}
