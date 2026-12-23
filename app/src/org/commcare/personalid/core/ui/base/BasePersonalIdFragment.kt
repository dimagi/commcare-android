package org.commcare.personalid.core.ui.base

import android.view.KeyEvent
import android.view.ViewTreeObserver
import android.view.inputmethod.EditorInfo
import android.widget.EditText
import android.widget.ScrollView
import androidx.appcompat.app.AppCompatActivity
import androidx.fragment.app.Fragment
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.dalvik.R
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.network.base.BaseApiHandler.PersonalIdOrConnectApiErrorCodes

abstract class BasePersonalIdFragment : Fragment() {
    fun handleCommonSignupFailures(failureCode: PersonalIdOrConnectApiErrorCodes): Boolean =
        when (failureCode) {
            PersonalIdOrConnectApiErrorCodes.ACCOUNT_LOCKED_ERROR -> {
                onConfigurationFailure(
                    AnalyticsParamValue.START_CONFIGURATION_LOCKED_ACCOUNT_FAILURE,
                    getString(R.string.personalid_configuration_locked_account),
                )
                true
            }

            PersonalIdOrConnectApiErrorCodes.REGISTRATION_INELIGIBLE_ERROR -> {
                onConfigurationFailure(
                    AnalyticsParamValue.REGISTRATION_INELIGIBLE_FAILURE,
                    getString(R.string.personalid_registration_ineligible),
                )
                true
            }

            else -> {
                false
            }
        }

    protected fun onConfigurationFailure(
        failureCause: String,
        errorMessage: String,
        phase: Int = ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_FAILED,
    ) {
        FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(failureCause)
        navigateToMessageDisplay(
            getString(R.string.personalid_configuration_process_failed_title),
            errorMessage,
            isCancellable = false,
            phase,
            R.string.ok,
        )
    }

    protected open fun getNavController(): NavController = NavHostFragment.findNavController(this)

    protected abstract fun navigateToMessageDisplay(
        title: String,
        message: String?,
        isCancellable: Boolean,
        phase: Int,
        buttonText: Int,
    )

    private var globalLayoutListener: ViewTreeObserver.OnGlobalLayoutListener? = null
    private var lastVisibleHeight = 0

    protected fun setupKeyboardScrollListener(scrollView: ScrollView) {
        globalLayoutListener =
            ViewTreeObserver.OnGlobalLayoutListener {
                val visibleHeight = scrollView.height
                if (lastVisibleHeight > 0 && lastVisibleHeight / visibleHeight.toDouble() > 1.1) {
                    // Scroll to end when window shrinks by more than 10%
                    val contentHeight = scrollView.getChildAt(0)?.bottom ?: 0
                    scrollView.smoothScrollTo(0, contentHeight)
                }
                lastVisibleHeight = visibleHeight
            }
        scrollView.viewTreeObserver.addOnGlobalLayoutListener(globalLayoutListener)
    }

    protected fun destroyKeyboardScrollListener(scrollView: ScrollView) {
        globalLayoutListener?.let { listener ->
            if (scrollView.viewTreeObserver.isAlive) {
                scrollView.viewTreeObserver.removeOnGlobalLayoutListener(listener)
            }
        }
        globalLayoutListener = null
        lastVisibleHeight = 0
    }

    protected fun setUpEnterKeyAction(editText: EditText) {
        editText.setOnEditorActionListener { _, actionId, event ->
            val isEnterPressed =
                actionId == EditorInfo.IME_ACTION_DONE || actionId == EditorInfo.IME_ACTION_NEXT ||
                    (
                        event != null && event.keyCode == KeyEvent.KEYCODE_ENTER && event.action ==
                            KeyEvent.ACTION_DOWN
                    )
            if (isEnterPressed) {
                keyboardEnterPressed()
                true
            } else {
                false
            }
        }
    }

    protected fun setTitle(titleResId: Int) {
        requireActivity().setTitle(titleResId)
        (requireActivity() as AppCompatActivity).supportActionBar?.setTitle(titleResId)
    }

    protected open fun keyboardEnterPressed() = Unit
}
