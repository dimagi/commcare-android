package org.commcare.personalid.core.session

import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequest
import org.commcare.CommCareApplication
import org.commcare.android.database.connect.models.ConnectUserRecord
import org.commcare.connect.core.repository.ConnectSyncPreferences
import org.commcare.connect.core.utils.ConnectConstants
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.auth.PersonalIdUnlocker
import org.commcare.personalid.core.db.ConnectAppDatabaseUtil
import org.commcare.personalid.core.db.ConnectDatabaseHelper
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.commcare.personalid.core.model.PersonalIdSessionData
import org.commcare.personalid.core.utils.PersonalIdBackupCodeReminderHelper
import org.commcare.personalid.core.workers.ConnectHeartbeatWorker
import org.commcare.personalid.core.workers.ConnectReleaseTogglesWorker
import org.commcare.personalid.core.workers.PeriodicWorkScheduler
import org.commcare.personalid.notifications.NotificationPrefs
import org.commcare.personalid.notifications.NotificationsSyncWorkerManager
import org.commcare.utils.CrashUtil
import org.commcare.utils.GlobalErrorUtil
import org.commcare.utils.GlobalErrors
import java.util.Date
import java.util.concurrent.TimeUnit

/**
 * Owns the PersonalID session: what state it is in, and the transitions between those states.
 *
 * Anything that merely needs PersonalID data rather than session state lives elsewhere —
 * see PersonalIdCredentialProvider, PersonalIdAppStateEvaluator and PersonalIdAppLinkPromptHelper.
 *
 * @author dviggiano
 */
class PersonalIdSessionManager private constructor() {
    init {
        // Protect against reflection
        check(manager == null) { "Already initialized." }
    }

    /**
     * Enum representing the current state of PersonalID
     */
    enum class PersonalIdStatus {
        NotIntroduced, // PersonalID is not intoduced to the user
        Registering, // User is in the recovery or registration phase of PersonalID
        LoggedIn, // User Loggedin PersonalID
    }

    enum class ConnectAppManagement {
        Unmanaged,
        PersonalId,
        Connect,
    }

    @Volatile
    private var resolvedStatus: PersonalIdStatus = PersonalIdStatus.NotIntroduced

    /**
     * The current session state, resolved from the stored user on first read. Nothing has to be
     * initialised first.
     */
    var status: PersonalIdStatus
        get() {
            resolveStatus()
            return resolvedStatus
        }
        set(value) {
            resolvedStatus = value
        }

    /**
     * Surfaces an unreadable Connect database to the user. Call once, at app entry: this throws
     * [org.commcare.personalid.core.network.LoginInvalidatedException] rather than returning,
     * so it must run somewhere the global handler can show recovery UI.
     *
     * The session status itself resolves on demand, so nothing else needs calling first.
     */
    fun reportUnreadableDatabase() {
        if (status == PersonalIdStatus.NotIntroduced && ConnectDatabaseHelper.isDbBroken()) {
            // Corrupt DB, inform user to recover
            GlobalErrorUtil.triggerGlobalError(GlobalErrors.PERSONALID_DB_STARTUP_ERROR)
        }
    }

    // Reads the backing field directly: going through [status] would recurse into this.
    private fun resolveStatus() {
        if (resolvedStatus != PersonalIdStatus.NotIntroduced) return
        val user = ConnectUserDatabaseUtil.getUser() ?: return
        val registering =
            user.registrationPhase != ConnectConstants.PERSONAL_ID_USER_STATUS_REGISTERED
        resolvedStatus = if (registering) PersonalIdStatus.Registering else PersonalIdStatus.LoggedIn
        CrashUtil.registerUserData()
    }

    fun isloggedIn(): Boolean = status == PersonalIdStatus.LoggedIn

    private fun scheduleHeartbeat() {
        if (!isloggedIn()) return

        val constraints =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

        val heartbeatRequest =
            PeriodicWorkRequest
                .Builder(
                    ConnectHeartbeatWorker::class.java,
                    PERIODICITY_FOR_HEARTBEAT_IN_HOURS,
                    TimeUnit.HOURS,
                ).addTag(CONNECT_HEARTBEAT_WORKER)
                .setConstraints(constraints)
                .setBackoffCriteria(
                    BackoffPolicy.EXPONENTIAL,
                    BACKOFF_DELAY_FOR_HEARTBEAT_RETRY,
                    TimeUnit.MILLISECONDS,
                ).build()

        // UPDATE rather than REPLACE: REPLACE cancels and re-enqueues, which makes the worker
        // eligible to run immediately on every unlock. An in-flight run started that way can
        // land after a subsequent sign-out and write to a deleted Connect DB.
        // Only a FAILED job is replaced; see PeriodicWorkScheduler.
        PeriodicWorkScheduler.enqueueRecoveringFailed(
            CommCareApplication.instance(),
            CONNECT_HEARTBEAT_REQUEST_NAME,
            heartbeatRequest,
        )
    }

    fun userUnlockedPersonalId() {
        scheduleHeartbeat()
        NotificationsSyncWorkerManager.schedulePeriodicPushNotificationRetrieval(
            CommCareApplication.instance(),
        )
        CrashUtil.registerUserData()
        ConnectReleaseTogglesWorker.schedulePeriodicFetch(CommCareApplication.instance())
    }

    fun forgetUser(reason: String) {
        if (ConnectDatabaseHelper.dbExists()) {
            FirebaseAnalyticsUtil.reportPersonalIdAccountForgotten(reason)
        }

        resolvedStatus = PersonalIdStatus.NotIntroduced

        // Cancel periodic push notification retrieval when user logs out
        NotificationsSyncWorkerManager.cancelPeriodicPushNotificationRetrieval(
            CommCareApplication.instance(),
        )

        ConnectUserDatabaseUtil.forgetUser()

        // remove notification read / unread preferences
        NotificationPrefs.removeNotificationReadPref(CommCareApplication.instance())

        ConnectReleaseTogglesWorker.cancelPeriodicFetch(CommCareApplication.instance())
        PersonalIdUnlocker.resetSession()
        PersonalIdUnlocker.forgetDecline()
        PersonalIdUserPreferences.clear()
        CommCareApplication.instance().closeUserSession()
    }

    fun onAccountConfigurationSuccess(sessionData: PersonalIdSessionData) {
        createAndSaveConnectUser(sessionData)
        PersonalIdBackupCodeReminderHelper.initialize()
        resolvedStatus = PersonalIdStatus.LoggedIn
        sessionData.featureReleaseToggles?.let { ConnectAppDatabaseUtil.storeReleaseToggles(it) }
        ConnectSyncPreferences.getInstance().markSessionStart()
        userUnlockedPersonalId()
    }

    private fun createAndSaveConnectUser(sessionData: PersonalIdSessionData) {
        ConnectDatabaseHelper.handleReceivedDbPassphrase(sessionData.dbKey)
        val user =
            ConnectUserRecord(
                sessionData.phoneNumber,
                sessionData.personalId,
                sessionData.oauthPassword,
                sessionData.userName,
                sessionData.backupCode.toString(),
                Date(),
                sessionData.photoBase64,
                sessionData.demoUser,
                sessionData.requiredLock,
                sessionData.invitedUser,
            )
        user.email = sessionData.email
        sessionData.demographics?.applyTo(user)
        user.registrationPhase = ConnectConstants.PERSONAL_ID_USER_STATUS_REGISTERED
        ConnectUserDatabaseUtil.storeUser(user)
    }

    companion object {
        private const val CONNECT_HEARTBEAT_WORKER = "connect_heartbeat_worker"
        private const val PERIODICITY_FOR_HEARTBEAT_IN_HOURS = 4L
        private const val BACKOFF_DELAY_FOR_HEARTBEAT_RETRY = 5 * 60 * 1000L // 5 mins
        private const val CONNECT_HEARTBEAT_REQUEST_NAME = "connect_hearbeat_periodic_request"

        @Volatile
        private var manager: PersonalIdSessionManager? = null

        @JvmStatic
        fun getInstance(): PersonalIdSessionManager =
            manager ?: synchronized(PersonalIdSessionManager::class.java) {
                manager ?: PersonalIdSessionManager().also { manager = it }
            }

        @JvmStatic
        fun clearInstance() {
            manager = null
        }
    }
}
