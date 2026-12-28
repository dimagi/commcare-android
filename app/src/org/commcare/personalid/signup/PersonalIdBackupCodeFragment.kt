package org.commcare.personalid.signup

import android.view.View
import android.widget.Toast
import androidx.lifecycle.ViewModelProvider
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.dalvik.R
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.model.PersonalIdSessionData
import org.commcare.personalid.core.network.PersonalIdApiHandler
import org.commcare.personalid.core.network.base.PersonalIdOrConnectApiErrorHandler
import org.commcare.personalid.core.session.PersonalIdUserPreferences
import org.commcare.personalid.core.ui.EmailWorkFlow
import org.commcare.personalid.core.ui.PersonalIdWorkflow
import org.commcare.personalid.core.ui.base.BasePersonalIdBackupCodeFragment
import org.commcare.personalid.core.utils.AccountSecurityAnalyticsMapper
import org.commcare.personalid.core.utils.ReleaseToggleHelper
import org.commcare.utils.MediaUtil
import java.util.Date

class PersonalIdBackupCodeFragment : BasePersonalIdBackupCodeFragment() {
    private lateinit var personalIdSessionData: PersonalIdSessionData
    private var isRecovery = false

    override fun onResume() {
        super.onResume()
        validateBackupCodeAndEnableContinue()
    }

    override fun initData() {
        personalIdSessionData =
            ViewModelProvider(requireActivity())[PersonalIdSessionDataViewModel::class.java]
                .personalIdSessionData
    }

    override fun setUpView() {
        isRecovery = personalIdSessionData.accountExists == true
        if (isRecovery) {
            setUpInitialState(
                titleResId = R.string.connect_backup_code_title_confirm,
                showConfirmCode = false,
                subtitle = getString(R.string.connect_backup_code_message),
            )
            binding.recoveryCodeTilte.setText(R.string.connect_backup_code_message_title)
            binding.welcomeBackLayout.visibility = View.VISIBLE
            setUserNameAndPhoto()
            binding.personalidForgotBackupCode.visibility =
                if (!personalIdSessionData.maskedEmail.isNullOrEmpty()) View.VISIBLE else View.GONE
        } else {
            binding.personalidForgotBackupCode.visibility = View.GONE
            setUpInitialState(
                titleResId = R.string.connect_backup_code_title_set,
                showConfirmCode = true,
                subtitle = getString(R.string.connect_backup_code_remember, BACKUP_CODE_LENGTH),
            )
        }
    }

    private fun setUserNameAndPhoto() {
        binding.welcomeBack.text = getString(R.string.personalid_welcome_back_msg, personalIdSessionData.userName)
        val photoBase64 = personalIdSessionData.photoBase64
        if (!photoBase64.isNullOrEmpty()) {
            binding.userPhoto.setImageBitmap(MediaUtil.decodeBase64EncodedBitmap(photoBase64))
        }
    }

    override fun setupListeners() {
        super.setupListeners()
        binding.backupCodeView.setCodeCompleteListener { if (isRecovery) submitIfEnabled() }
        binding.confirmCodeView.setCodeCompleteListener { submitIfEnabled() }
        binding.notMeButton.setOnClickListener { handleNotMeButtonPressed() }
    }

    override fun handleForgotBackupCode() {
        FirebaseAnalyticsUtil.reportPersonalIdAccountSecurityAction(
            AccountSecurityAnalyticsMapper.accountSecurityWorkflow(EmailWorkFlow.FORGOT_BACKUP_CODE_RECOVERY),
            AnalyticsParamValue.ACCOUNT_SECURITY_EVENT_FORGOT_CODE_STARTED,
            null,
            null,
            null,
        )
        navigate(
            PersonalIdBackupCodeFragmentDirections
                .actionPersonalidBackupCodeToSendEmailOtp(
                    personalIdSessionData.maskedEmail!!,
                    EmailWorkFlow.FORGOT_BACKUP_CODE_RECOVERY,
                ),
        )
    }

    private fun handleNotMeButtonPressed() {
        personalIdSessionData.accountExists = false
        clearBackupCodeFields()
        setUpView()
    }

    override fun handleBackupCodeSubmission() {
        FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(
            javaClass.simpleName,
            null,
            PersonalIdWorkflow.CONFIGURATION,
        )
        personalIdSessionData.backupCode = binding.backupCodeView.codeValue
        if (isRecovery) {
            confirmBackupCode()
        } else {
            if (ReleaseToggleHelper.isEmailOtpVerificationActive(personalIdSessionData)) {
                navigateToEmail()
            } else {
                navigateToPhoto()
            }
        }
    }

    private fun confirmBackupCode() {
        clearError()
        enableContinueButton(false)
        val backupCode = binding.backupCodeView.codeValue

        object : PersonalIdApiHandler<PersonalIdSessionData>() {
            override fun onSuccess(sessionData: PersonalIdSessionData) {
                if (sessionData.dbKey != null) {
                    handleConfirmBackupCodeSuccess()
                } else if ((sessionData.attemptsLeft ?: 0) > 0) {
                    handleFailedBackupCodeAttempt()
                }
            }

            override fun onFailure(
                failureCode: PersonalIdOrConnectApiErrorCodes,
                t: Throwable?,
            ) {
                if (failureCode == PersonalIdOrConnectApiErrorCodes.ACCOUNT_LOCKED_ERROR &&
                    !personalIdSessionData.maskedEmail.isNullOrEmpty()
                ) {
                    handleLockedBackupCode()
                    return
                }
                if (handleCommonSignupFailures(failureCode)) {
                    return
                }
                showError(PersonalIdOrConnectApiErrorHandler.handle(requireActivity(), failureCode, t))
                if (failureCode.shouldAllowRetry()) {
                    enableContinueButton(true)
                }
            }
        }.completeRecoveryWithBackupCode(activity, backupCode, personalIdSessionData)
    }

    private fun handleLockedBackupCode() {
        Toast.makeText(requireContext(), R.string.personalid_backup_code_locked, Toast.LENGTH_LONG).show()
        handleForgotBackupCode()
    }

    private fun handleConfirmBackupCodeSuccess() {
        PersonalIdRecoveryCompleter.finalizeAccountRecovery(
            requireActivity(),
            personalIdSessionData,
            AnalyticsParamValue.CCC_RECOVERY_METHOD_BACKUPCODE,
        )
        if (personalIdSessionData.email == null &&
            ReleaseToggleHelper.isEmailOtpVerificationActive(personalIdSessionData)
        ) {
            navigateToEmail()
        } else {
            navigateToSuccess()
        }
    }

    private fun handleFailedBackupCodeAttempt() {
        logRecoveryFailureResult()
        clearBackupCodeFields()
        navigateWithMessage(
            getString(R.string.connect_backup_fail_title),
            getString(R.string.personalid_wrong_backup_message, personalIdSessionData.attemptsLeft),
            ConnectConstants.PERSONALID_RECOVERY_WRONG_BACKUPCODE,
        )
    }

    private fun navigateToEmail() {
        PersonalIdUserPreferences.setLastEmailOfferDate(Date())
        val emailWorkFlow = if (isRecovery) EmailWorkFlow.RECOVERY else EmailWorkFlow.REGISTRATION
        FirebaseAnalyticsUtil.reportPersonalIdAccountSecurityAction(
            AccountSecurityAnalyticsMapper.accountSecurityWorkflow(emailWorkFlow),
            AnalyticsParamValue.ACCOUNT_SECURITY_EVENT_EMAIL_PROMPT_SHOWN,
            null,
            null,
            null,
        )
        navigate(
            PersonalIdBackupCodeFragmentDirections
                .actionPersonalidBackupcodeToPersonalidEmail(emailWorkFlow),
        )
    }

    private fun logRecoveryFailureResult() {
        FirebaseAnalyticsUtil.reportPersonalIdAccountRecovered(
            false,
            AnalyticsParamValue.CCC_RECOVERY_METHOD_BACKUPCODE,
        )
    }

    private fun navigateWithMessage(
        title: String,
        message: String,
        phase: Int,
    ) {
        navigateToMessageDisplay(title, message, false, phase, R.string.ok)
    }

    private fun navigateToPhoto() {
        navigate(PersonalIdBackupCodeFragmentDirections.actionPersonalidBackupcodeToPersonalidPhotoCapture())
    }

    private fun navigateToSuccess() {
        navigateWithMessage(
            getString(R.string.connect_recovery_success_title),
            getString(R.string.connect_recovery_success_message),
            ConnectConstants.PERSONALID_RECOVERY_SUCCESS,
        )
    }

    override fun navigateToMessageDisplay(
        title: String,
        message: String?,
        isCancellable: Boolean,
        phase: Int,
        buttonText: Int,
    ) {
        navigate(
            PersonalIdBackupCodeFragmentDirections
                .actionPersonalidBackupcodeToPersonalidMessage(
                    title,
                    message.orEmpty(),
                    phase,
                    getString(buttonText),
                    null,
                ).setIsCancellable(isCancellable),
        )
    }
}
