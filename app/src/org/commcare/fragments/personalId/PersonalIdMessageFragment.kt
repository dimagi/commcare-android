package org.commcare.fragments.personalId

import android.app.Activity
import android.os.Bundle
import android.view.LayoutInflater
import android.view.View
import android.view.ViewGroup
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavDirections
import androidx.navigation.fragment.findNavController
import com.google.android.material.bottomsheet.BottomSheetDialogFragment
import org.commcare.activities.SettingsHelper
import org.commcare.activities.connect.viewmodel.PersonalIdSessionDataViewModel
import org.commcare.android.database.connect.models.PersonalIdSessionData
import org.commcare.connect.ConnectConstants
import org.commcare.dalvik.databinding.ScreenPersonalidMessageBinding
import org.commcare.utils.GeoUtils

class PersonalIdMessageFragment : BottomSheetDialogFragment() {
    private var title: String? = null
    private var message: String? = null
    private var button2Text: String? = null
    private var buttonText: String? = null
    private var isCancellable = true
    private var callingClass = 0
    private lateinit var binding: ScreenPersonalidMessageBinding
    private var personalIdSessionData: PersonalIdSessionData? = null

    override fun getTheme(): Int = com.google.android.material.R.style.ThemeOverlay_MaterialComponents_BottomSheetDialog

    override fun onCreateView(
        inflater: LayoutInflater,
        container: ViewGroup?,
        savedInstanceState: Bundle?,
    ): View {
        binding = ScreenPersonalidMessageBinding.inflate(inflater, container, false)
        loadSavedState(savedInstanceState)
        personalIdSessionData =
            ViewModelProvider(requireActivity())[PersonalIdSessionDataViewModel::class.java].personalIdSessionData
        binding.connectMessageButton.setOnClickListener { handleContinueButtonPress() }
        binding.connectMessageButton2.setOnClickListener { handleContinueButtonPress() }
        loadArguments()
        isCancelable = isCancellable
        return binding.root
    }

    override fun onResume() {
        super.onResume()
        binding.connectMessageTitle.text = title
        binding.connectMessageMessage.text = message
        binding.connectMessageButton.text = buttonText
        setButton2Text(button2Text)
    }

    private fun loadSavedState(savedInstanceState: Bundle?) {
        if (savedInstanceState != null) {
            title = savedInstanceState.getString(KEY_TITLE)
            message = savedInstanceState.getString(KEY_MESSAGE)
            buttonText = savedInstanceState.getString(KEY_BUTTON_TEXT)
            button2Text = savedInstanceState.getString(KEY_BUTTON2_TEXT)
            callingClass = savedInstanceState.getInt(KEY_CALLING_CLASS)
            isCancellable = savedInstanceState.getBoolean(KEY_IS_CANCELLABLE)
        }
    }

    override fun onSaveInstanceState(outState: Bundle) {
        super.onSaveInstanceState(outState)
        outState.putString(KEY_TITLE, title)
        outState.putString(KEY_MESSAGE, message)
        outState.putString(KEY_BUTTON2_TEXT, button2Text)
        outState.putString(KEY_BUTTON_TEXT, buttonText)
        outState.putInt(KEY_CALLING_CLASS, callingClass)
        outState.putBoolean(KEY_IS_CANCELLABLE, isCancellable)
    }

    private fun loadArguments() {
        val args = PersonalIdMessageFragmentArgs.fromBundle(requireArguments())
        title = args.title
        message = args.message
        callingClass = args.callingClass
        isCancellable = args.isCancellable
        buttonText = args.buttonText
        if (!args.button2Text.isNullOrEmpty()) {
            button2Text = args.button2Text
        }
    }

    private fun setButton2Text(buttonText: String?) {
        val show = buttonText != null
        binding.connectMessageButton2.visibility = if (show) View.VISIBLE else View.GONE
        if (show) {
            binding.connectMessageButton2.text = buttonText
        }
    }

    private fun handleContinueButtonPress() {
        finish()
    }

    private fun finish() {
        var directions: NavDirections? = null
        val activity: Activity = requireActivity()
        when (callingClass) {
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
                directions = navigateToBackupCode()
            }

            ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_FAILED,
            ConnectConstants.PERSONALID_RECOVERY_ACCOUNT_LOCKED,
            -> {
                activity.finish()
            }

            ConnectConstants.PERSONALID_RECOVERY_ACCOUNT_ORPHANED -> {
                personalIdSessionData!!.accountExists = false
                directions = navigateToBackupCode()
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
        if (directions != null) {
            findNavController().navigate(directions)
        }
    }

    private fun navigateToBackupCode(): NavDirections = PersonalIdMessageFragmentDirections.actionPersonalidMessageToPersonalidBackupcode()

    companion object {
        private const val KEY_TITLE = "title"
        private const val KEY_MESSAGE = "message"
        private const val KEY_BUTTON2_TEXT = "button2_text"
        private const val KEY_BUTTON_TEXT = "button_text"
        private const val KEY_CALLING_CLASS = "calling_class"
        private const val KEY_IS_CANCELLABLE = "is_cancellable"
    }
}
