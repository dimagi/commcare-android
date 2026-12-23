package org.commcare.login

import android.content.Context
import org.commcare.CommCareApplication
import org.commcare.activities.LoginActivity
import org.commcare.connect.core.db.ConnectJobUtils
import org.commcare.connect.core.repository.ConnectRepository
import org.commcare.connect.core.utils.ConnectAppUtils
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.utils.CrashUtil

/**
 * Runs the deterministic post-success chain (analytics, notification clears, Connect job update)
 * and returns the [PostLoginOutcome] routing signals.
 */
internal class PostLoginSideEffects(
    private val context: Context,
    private val personalIdSessionManager: PersonalIdSessionManager = PersonalIdSessionManager.getInstance(),
    private val repository: ConnectRepository = ConnectRepository.getInstance(),
) {
    suspend fun runOnSuccess(username: String): PostLoginOutcome {
        CrashUtil.registerUserData()
        CommCareApplication
            .notificationManager()
            .clearNotifications(LoginActivity.NOTIFICATION_MESSAGE_LOGIN)

        if (!personalIdSessionManager.isloggedIn()) {
            return PostLoginOutcome(redirectToConnectOpportunityInfo = false)
        }

        val appId = CommCareApplication.instance().currentApp.uniqueId
        val job = ConnectJobUtils.getJobForApp(context, appId)
        CommCareApplication.instance().setConnectJobIdForAnalytics(job)

        if (job == null) {
            return PostLoginOutcome(
                redirectToConnectOpportunityInfo = false,
                needsPersonalIdLinkCheck = true,
            )
        }

        ConnectAppUtils.updateLastAccessed(context, appId, username)

        repository.syncJobProgress(job).collect {}

        return PostLoginOutcome(
            redirectToConnectOpportunityInfo = job.isUserSuspended,
        )
    }
}
