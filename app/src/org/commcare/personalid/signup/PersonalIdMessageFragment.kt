package org.commcare.personalid.signup

import android.app.Activity
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.core.view.isVisible
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.fragment.findNavController
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.commcare.activities.SettingsHelper
import org.commcare.android.database.connect.models.PersonalIdSessionData
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.dalvik.databinding.ScreenPersonalidMessageBinding
import org.commcare.utils.GeoUtils

class PersonalIdMessageFragment : BottomSheetDialogFragment() {
    private val args by lazy { PersonalIdMessageFragmentArgs.fromBundle(requireArguments()) }
    private lateinit var binding: ScreenPersonalidMessageBinding
    private var personalIdSessionData: PersonalIdSessionData? = null

    override fun getTheme(): Int = com.google.android.material.R.style.ThemeOverlay_MaterialComponents_BottomSheetDialog

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = ScreenPersonalidMessageBinding.inflate(inflater, container, false)
        personalIdSessionData =
            ViewModelProvider(requireActivity())[PersonalIdSessionDataViewModel::class.java].personalIdSessionData
        binding.connectMessageButton.setOnClickListener { handleContinueButtonPress() }
        binding.connectMessageButton2.setOnClickListener { handleContinueButtonPress() }
        binding.connectMessageTitle.text = args.title
        binding.connectMessageMessage.text = args.message
        binding.connectMessageButton.text = args.buttonText
        binding.connectMessageButton2.isVisible = !args.button2Text.isNullOrEmpty()
        binding.connectMessageButton2.text = args.button2Text
        isCancelable = args.isCancellable
        return binding.root
    }

    private fun handleContinueButtonPress() {
        val activity = requireActivity()
        when (args.callingClass) {
            ConnectConstants.PERSONALID_REGISTRATION_SUCCESS,
            ConnectConstants.PERSONALID_RECOVERY_SUCCESS,
            -> {
                activity.setResult(Activity.RESULT_OK)
                activity.finish()
            }

            ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL -> {
                SettingsHelper.launchSecuritySettings(activity)
            }

            ConnectConstants.PERSONALID_RECOVERY_WRONG_BACKUPCODE -> {
                navigateToBackupCode()
            }

            ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_FAILED,
            ConnectConstants.PERSONALID_RECOVERY_ACCOUNT_LOCKED,
            -> {
                activity.finish()
            }

            ConnectConstants.PERSONALID_RECOVERY_ACCOUNT_ORPHANED -> {
                personalIdSessionData!!.accountExists = false
                navigateToBackupCode()
            }

            ConnectConstants.PERSONALID_LOCATION_PERMISSION_FAILURE -> {
                findNavController().navigateUp()
                GeoUtils.goToProperLocationSettingsScreen(activity)
                activity.finish()
            }

            else -> {
                findNavController().navigateUp()
            }
        }
    }

    private fun navigateToBackupCode() {
        findNavController().navigate(
            PersonalIdMessageFragmentDirections.actionPersonalidMessageToPersonalidBackupcode(),
        )
    }
}
