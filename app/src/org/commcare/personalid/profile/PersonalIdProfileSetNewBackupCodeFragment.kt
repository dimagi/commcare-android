package org.commcare.personalid.profile

import android.widget.Toast
import androidx.navigation.fragment.findNavController
import org.commcare.dalvik.R
import org.commcare.personalid.core.ui.base.BasePersonalIdSetNewBackupCodeFragment
import org.commcare.personalid.core.utils.AccountSecurityAnalyticsMapper

class PersonalIdProfileSetNewBackupCodeFragment : BasePersonalIdSetNewBackupCodeFragment() {
    private val args by lazy { PersonalIdProfileSetNewBackupCodeFragmentArgs.fromBundle(requireArguments()) }

    override fun analyticsWorkflow(): String = AccountSecurityAnalyticsMapper.accountSecurityWorkflow(args.backupCodeWorkflow)

    override fun showSuccess() {
        Toast
            .makeText(
                requireContext(),
                R.string.personalid_backup_code_changed_success,
                Toast.LENGTH_LONG,
            ).show()
        moveToProfileOrFinish()
    }

    private fun moveToProfileOrFinish() {
        if (!findNavController().popBackStack(R.id.personalid_profile_fragment, false)) {
            requireActivity().finish()
        }
    }

    override fun onAbandon() {
        moveToProfileOrFinish()
    }
}
