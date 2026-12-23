package org.commcare.personalid.signup

import android.app.Activity
import org.commcare.CommCareNoficationManager
import org.commcare.dalvik.R
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.model.PersonalIdSessionData
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.utils.NotificationUtil
import org.javarosa.core.model.utils.DateUtils

/**
 * Finalises account recovery.
 * This will be used from:
 *  PersonalIdBackupCodeFragment: whenever the user already has a valid email or the email toggle is inactive and the user is recovering the account
 *  PersonalIdEmailFragment: whenever the user presses skip and is recovering the account
 *  PersonalIdEmailValidationFragment: whenever it validates OTP / skip and the user is recovering the account
 */
object PersonalIdRecoveryCompleter {
    @JvmStatic
    fun finalizeAccountRecovery(
        activity: Activity,
        sessionData: PersonalIdSessionData,
        recoveryMethod: String,
    ) {
        PersonalIdSessionManager.getInstance().onAccountConfigurationSuccess(sessionData)
        logRecoverySuccessResult(recoveryMethod)
        notifySecondDeviceLoginIfApplicable(activity, sessionData)
    }

    private fun logRecoverySuccessResult(recoveryMethod: String) {
        FirebaseAnalyticsUtil.reportPersonalIdAccountRecovered(
            true,
            recoveryMethod,
        )
    }

    private fun notifySecondDeviceLoginIfApplicable(
        activity: Activity,
        sessionData: PersonalIdSessionData,
    ) {
        val previousDevice = sessionData.previousDevice ?: return
        val titleId = R.string.personalid_second_device_login_title
        val message =
            if (sessionData.lastAccessed != null) {
                activity.getString(
                    R.string.personalid_second_device_login_message,
                    previousDevice,
                    DateUtils.getShortStringValue(sessionData.lastAccessed),
                )
            } else {
                activity.getString(
                    R.string.personalid_second_device_login_message_no_date,
                    previousDevice,
                )
            }
        NotificationUtil.showNotification(
            activity,
            CommCareNoficationManager.NOTIFICATION_CHANNEL_SERVER_COMMUNICATIONS_ID,
            titleId,
            activity.getString(titleId),
            message,
            null,
        )
    }
}
