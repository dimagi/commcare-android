package org.commcare.personalid.core.utils

import org.commcare.activities.CommCareActivity
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.personalid.core.session.PersonalIdUserPreferences
import org.commcare.personalid.core.ui.BackupCodeReminderDialog
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours

/**
 * Helper class to manage the scheduling and display of backup code reminders for Personal ID.
 */
object PersonalIdBackupCodeReminderHelper {
    private val initialReminderInterval = 1.hours.inWholeMilliseconds
    private val firstReminderInterval = 3.days.inWholeMilliseconds
    private val recurringReminderInterval = 7.days.inWholeMilliseconds

    @JvmStatic
    fun initialize() {
        PersonalIdUserPreferences.setNextBackupCodeReminderDue(System.currentTimeMillis() + initialReminderInterval)
        PersonalIdUserPreferences.setBackupCodeReminderCount(0)
    }

    @JvmStatic
    fun isDue(): Boolean {
        val nextDue = PersonalIdUserPreferences.getNextBackupCodeReminderDue()
        return nextDue != -1L && System.currentTimeMillis() >= nextDue
    }

    @JvmStatic
    fun scheduleNext() {
        val count = PersonalIdUserPreferences.getBackupCodeReminderCount()
        val interval = if (count == 0) firstReminderInterval else recurringReminderInterval
        PersonalIdUserPreferences.setNextBackupCodeReminderDue(System.currentTimeMillis() + interval)
        PersonalIdUserPreferences.setBackupCodeReminderCount(count + 1)
    }

    @JvmStatic
    fun checkAndShowReminder(activity: CommCareActivity<*>): Boolean {
        if (!PersonalIdSessionManager.getInstance().isloggedIn() || !isDue()) {
            return false
        }
        BackupCodeReminderDialog.show(activity)
        scheduleNext()
        return true
    }
}
