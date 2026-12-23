package org.commcare.personalid.profile

import androidx.navigation.findNavController
import org.commcare.activities.CommCareActivity
import org.commcare.dalvik.R
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.commcare.personalid.core.ui.EmailWorkFlow
import org.commcare.personalid.core.ui.base.BasePersonalIdEmailVerificationFragment
import org.commcare.personalid.core.utils.AccountSecurityAnalyticsMapper
import org.commcare.views.dialogs.StandardAlertDialog

/**
 * Email verification fragment for the profile flow. This is used when an existing user adds an email to their profile.
 */
class PersonalIdProfileEmailVerificationFragment : BasePersonalIdEmailVerificationFragment() {
    private fun args() = PersonalIdProfileEmailVerificationFragmentArgs.fromBundle(requireArguments())

    override fun resolveEmail(): String = args().email

    override fun displayEmail(): String = args().email

    override fun resolveWorkflow(): EmailWorkFlow = EmailWorkFlow.EXISTING_USER

    override fun resolveEmailOtpRequestCount(): Int = args().emailOtpRequestCount

    override fun onEmailVerified() {
        val user = ConnectUserDatabaseUtil.getUser()
        user.email = enteredEmail
        ConnectUserDatabaseUtil.storeUser(user)
        FirebaseAnalyticsUtil.reportPersonalIdAccountSecurityAction(
            AccountSecurityAnalyticsMapper.accountSecurityWorkflow(resolveWorkflow()),
            AnalyticsParamValue.ACCOUNT_SECURITY_EVENT_EMAIL_CHANGED,
            AnalyticsParamValue.OTP_OUTCOME_SUCCESS,
            null,
            null,
        )
        showEmailAddedSuccessDialog()
    }

    private fun showEmailAddedSuccessDialog() {
        val commCareActivity = requireActivity() as CommCareActivity<*>
        val dialog =
            StandardAlertDialog(
                getString(R.string.personalid_email_added_title),
                getString(R.string.personalid_email_added_message),
            )
        dialog.setPositiveButton(getString(R.string.ok)) { _, _ ->
            commCareActivity.dismissAlertDialog()
            val returnedToProfile =
                binding.root.findNavController().popBackStack(R.id.personalid_profile_fragment, false)
            if (!returnedToProfile) {
                requireActivity().finish()
            }
        }
        commCareActivity.showAlertDialog(dialog)
    }
}
