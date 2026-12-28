package org.commcare.personalid.profile.demographic

import android.widget.Toast
import org.commcare.activities.CommCareActivity
import org.commcare.connect.core.navigation.ConnectNavHelper
import org.commcare.dalvik.R
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.personalid.core.utils.ConnectActivityCompleteListener

/**
 * Shows the [DemographicPromptDialog] when [DemographicPromptState] says it is due, and acts on its
 * buttons. Every response to the prompt passes through here.
 */
object DemographicBannerBinder {
    fun showIfDue(
        activity: CommCareActivity<*>,
        state: DemographicPromptState = DemographicPromptState(),
    ): Boolean {
        if (!PersonalIdSessionManager.getInstance().isloggedIn() ||
            activity.currentAlertDialog != null
        ) {
            return false
        }
        val completion = state.profileCompletion()
        if (!state.shouldShow(completion)) {
            return false
        }
        val stage = state.stage()
        DemographicPromptDialog.show(
            activity,
            stage,
            completion,
            onDecline = {
                state.recordDecline()
                Toast.makeText(activity, R.string.personalid_demographic_banner_snoozed, Toast.LENGTH_LONG).show()
            },
            onCompleteProfile = {
                state.recordCompleteTapped()
                ConnectNavHelper.unlockAndGoToProfile(
                    activity,
                    listener = ConnectActivityCompleteListener { _, _ -> },
                    openProfileEdit = true,
                )
            },
        )
        FirebaseAnalyticsUtil.reportDemographicPromptShown(stage.analyticsValue)
        return true
    }
}
