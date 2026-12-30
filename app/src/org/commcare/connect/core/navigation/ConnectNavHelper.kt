package org.commcare.connect.core.navigation

import android.content.Context
import android.content.Intent
import org.commcare.activities.CommCareActivity
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.connect.core.ui.ConnectActivity
import org.commcare.connect.core.utils.ConnectConstants.CCC_DEST_OPPORTUNITY_LIST
import org.commcare.connect.core.utils.ConnectConstants.CCC_GENERIC_OPPORTUNITY
import org.commcare.connect.core.utils.ConnectConstants.FROM_STARTUP_ROUTING
import org.commcare.connect.core.utils.ConnectConstants.GO_TO_JOB_STATUS
import org.commcare.connect.core.utils.ConnectConstants.OPPORTUNITY_UUID
import org.commcare.connect.core.utils.ConnectConstants.REDIRECT_ACTION
import org.commcare.personalid.core.auth.PersonalIdUnlocker
import org.commcare.personalid.core.auth.UnlockPolicy
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.commcare.personalid.core.session.PersonalIdUserPreferences
import org.commcare.personalid.core.utils.ConnectActivityCompleteListener
import org.commcare.personalid.messaging.PersonalIdMessagingActivity
import org.commcare.personalid.notifications.PushNotificationActivity
import org.commcare.personalid.profile.PersonalIdProfileActivity
import org.commcare.personalid.signup.PersonalIdActivity
import org.commcare.personalid.workhistory.PersonalIdWorkHistoryActivity

object ConnectNavHelper {
    @JvmStatic
    fun launchPersonalId(
        parent: CommCareActivity<*>,
        requestCode: Int,
    ) {
        parent.startActivityForResult(Intent(parent, PersonalIdActivity::class.java), requestCode)
    }

    private fun unlockAndGoTo(
        activity: CommCareActivity<*>,
        policy: UnlockPolicy,
        listener: ConnectActivityCompleteListener,
        navigationAction: (Context) -> Unit,
    ) {
        PersonalIdUnlocker.unlock(
            activity,
            policy,
        ) { success, _ ->
            if (success) {
                navigationAction(activity)
            }
            listener.connectActivityComplete(success, null)
        }
    }

    fun unlockAndGoToMessaging(
        activity: CommCareActivity<*>,
        policy: UnlockPolicy = UnlockPolicy.SESSION_WITH_TIME_THRESHOLD,
        channelId: String? = null,
        listener: ConnectActivityCompleteListener,
    ) {
        unlockAndGoTo(activity, policy, listener) { context -> goToMessaging(context, channelId) }
    }

    fun goToMessaging(
        context: Context,
        channelId: String? = null,
    ) {
        val i = Intent(context, PersonalIdMessagingActivity::class.java)
        if (!channelId.isNullOrEmpty()) {
            i.putExtra(PersonalIdMessagingActivity.CHANNEL_ID, channelId)
        }
        context.startActivity(i)
    }

    @JvmStatic
    fun goToNotification(context: Context) {
        val i = Intent(context, PushNotificationActivity::class.java)
        context.startActivity(i)
    }

    fun unlockAndGoToWorkHistory(
        activity: CommCareActivity<*>,
        policy: UnlockPolicy = UnlockPolicy.SESSION_WITH_TIME_THRESHOLD,
        listener: ConnectActivityCompleteListener,
    ) {
        unlockAndGoTo(activity, policy, listener, ::goToWorkHistory)
    }

    fun goToWorkHistory(context: Context) {
        val i = Intent(context, PersonalIdWorkHistoryActivity::class.java)
        context.startActivity(i)
    }

    fun unlockAndGoToProfile(
        activity: CommCareActivity<*>,
        policy: UnlockPolicy = UnlockPolicy.ALWAYS,
        listener: ConnectActivityCompleteListener,
        initiateBackupCodeRecovery: Boolean = false,
        openProfileEdit: Boolean = false,
    ) {
        unlockAndGoTo(
            activity,
            policy,
            listener,
            { context ->
                goToProfile(
                    context,
                    initiateBackupCodeRecovery = initiateBackupCodeRecovery,
                    openProfileEdit = openProfileEdit,
                )
            },
        )
    }

    fun goToProfile(
        context: Context,
        initiateBackupCodeRecovery: Boolean = false,
        pendingBackupCode: Boolean = false,
        openProfileEdit: Boolean = false,
    ) {
        val i = Intent(context, PersonalIdProfileActivity::class.java)
        if (initiateBackupCodeRecovery) {
            i.putExtra(PersonalIdProfileActivity.EXTRA_INITIATE_BACKUP_CODE_RECOVERY, true)
        }
        if (pendingBackupCode) {
            i.putExtra(PersonalIdProfileActivity.EXTRA_PENDING_BACKUP_CODE, true)
        }
        if (openProfileEdit) {
            i.putExtra(PersonalIdProfileActivity.EXTRA_OPEN_PROFILE_EDIT, true)
        }
        context.startActivity(i)
    }

    @JvmStatic
    fun goToProfileForPendingBackupCode(context: Context) {
        PersonalIdUserPreferences.setPendingBackupCode(false)
        goToProfile(context, pendingBackupCode = true)
    }

    fun unlockAndGoToConnectJobsList(
        activity: CommCareActivity<*>,
        policy: UnlockPolicy = UnlockPolicy.SESSION_WITH_TIME_THRESHOLD,
        listener: ConnectActivityCompleteListener,
    ) {
        unlockAndGoTo(activity, policy, listener, ::goToConnectJobsList)
    }

    @JvmOverloads
    fun goToConnectJobsList(
        context: Context,
        clearTop: Boolean = false,
    ) {
        checkConnectAccess(context)
        val i = Intent(context, ConnectActivity::class.java)
        if (clearTop) {
            // Drop any Connect/app screens stacked above the opportunities list so back lands there cleanly.
            i.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP)
        }
        context.startActivity(i)
    }

    private fun checkConnectAccess(context: Context) {
        if (!ConnectUserDatabaseUtil.hasConnectAccess()) {
            throw IllegalStateException("Cannot navigate to Connect Jobs List without access")
        }
    }

    fun goToConnectJobsListChecked(context: Context) {
        if (ConnectUserDatabaseUtil.hasConnectAccess()) {
            goToConnectJobsList(context)
        }
    }

    /** Builds the intent that opens [opportunityUuid]'s Opportunity Home, or the Opportunity List when it is null. */
    @JvmStatic
    fun buildStartupLandingIntent(
        context: Context,
        opportunityUuid: String?,
    ): Intent {
        checkConnectAccess(context)

        val redirectAction = if (opportunityUuid != null) CCC_GENERIC_OPPORTUNITY else CCC_DEST_OPPORTUNITY_LIST
        val intent = Intent(context, ConnectActivity::class.java)

        intent.putExtra(REDIRECT_ACTION, redirectAction)
        intent.putExtra(FROM_STARTUP_ROUTING, true)
        opportunityUuid?.let { intent.putExtra(OPPORTUNITY_UUID, it) }

        return intent
    }

    /** Builds the intent that opens [opportunityUuid]'s Opportunity Home as the only screen in the task. */
    @JvmStatic
    fun buildOpportunityHomeTaskRootIntent(
        context: Context,
        opportunityUuid: String,
    ): Intent =
        Intent(context, ConnectActivity::class.java)
            .putExtra(GO_TO_JOB_STATUS, true)
            .putExtra(OPPORTUNITY_UUID, opportunityUuid)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TASK)

    fun goToActiveInfoForJob(
        context: Context,
        job: ConnectJobRecord,
    ) {
        checkConnectAccess(context)
        val i = Intent(context, ConnectActivity::class.java)
        i.putExtra(GO_TO_JOB_STATUS, true)
        i.putExtra(OPPORTUNITY_UUID, job.jobUUID)
        context.startActivity(i)
    }
}
