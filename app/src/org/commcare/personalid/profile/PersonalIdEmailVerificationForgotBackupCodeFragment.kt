package org.commcare.personalid.profile

import androidx.navigation.findNavController
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.ui.BackupCodeWorkflow
import org.commcare.personalid.core.ui.EmailWorkFlow
import org.commcare.personalid.core.ui.base.BasePersonalIdEmailVerificationFragment
import org.commcare.personalid.core.utils.AccountSecurityAnalyticsMapper
import org.commcare.personalid.core.utils.EmailHelper

/**
 * Email verification fragment for the forgot backup code flow for already signed-in users.
 */
class PersonalIdEmailVerificationForgotBackupCodeFragment : BasePersonalIdEmailVerificationFragment() {
    private fun args() = PersonalIdEmailVerificationForgotBackupCodeFragmentArgs.fromBundle(requireArguments())

    override fun resolveEmail(): String = args().email

    override fun displayEmail(): String = EmailHelper.maskEmail(args().email)

    override fun resolveWorkflow(): EmailWorkFlow = args().workflow

    override fun resolveEmailOtpRequestCount(): Int = args().emailOtpRequestCount

    override fun onEmailVerified() {
        FirebaseAnalyticsUtil.reportPersonalIdAccountSecurityAction(
            AccountSecurityAnalyticsMapper.accountSecurityWorkflow(resolveWorkflow()),
            AnalyticsParamValue.ACCOUNT_SECURITY_EVENT_RECOVERY_COMPLETED,
            AnalyticsParamValue.OTP_OUTCOME_SUCCESS,
            null,
            null,
        )
        binding.root
            .findNavController()
            .navigate(
                PersonalIdEmailVerificationForgotBackupCodeFragmentDirections
                    .actionEmailVerificationForgotBackupCodeToSetNewBackupCode(
                        setNewCodeWorkflow(),
                    ),
            )
    }

    private fun setNewCodeWorkflow(): BackupCodeWorkflow =
        when (resolveWorkflow()) {
            EmailWorkFlow.PENDING_BACKUP_CODE -> BackupCodeWorkflow.PENDING_BACKUP_CODE
            else -> BackupCodeWorkflow.FORGOT_BACKUP_CODE
        }
}
