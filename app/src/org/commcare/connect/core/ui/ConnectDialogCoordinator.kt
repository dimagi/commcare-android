package org.commcare.connect.core.ui

import org.commcare.activities.CommCareActivity
import org.commcare.personalid.core.utils.PersonalIdBackupCodeReminderHelper
import org.commcare.personalid.profile.demographic.DemographicBannerBinder

object ConnectDialogCoordinator {
    @JvmStatic
    fun showDueDialog(activity: CommCareActivity<*>): Boolean =
        PersonalIdBackupCodeReminderHelper.checkAndShowReminder(activity) ||
            DemographicBannerBinder.showIfDue(activity)
}
