package org.commcare.utils

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.work.Constraints
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.WorkManager
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.isActive
import kotlinx.coroutines.job
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import org.commcare.android.database.connect.models.PushNotificationRecord
import org.commcare.android.database.connect.models.PushNotificationRecord.Companion.META_REQUIRE_APP_SYNC
import org.commcare.android.database.connect.models.PushNotificationRecord.Companion.META_SESSION_ENDPOINT_ID
import org.commcare.connect.ConnectActivityCompleteListener
import org.commcare.connect.ConnectConstants.NOTIFICATION_BODY
import org.commcare.connect.ConnectConstants.NOTIFICATION_CHANNEL_ID
import org.commcare.connect.ConnectConstants.NOTIFICATION_ID
import org.commcare.connect.ConnectConstants.NOTIFICATION_KEY
import org.commcare.connect.ConnectConstants.NOTIFICATION_MESSAGE_ID
import org.commcare.connect.ConnectConstants.NOTIFICATION_STATUS
import org.commcare.connect.ConnectConstants.NOTIFICATION_TIME_STAMP
import org.commcare.connect.ConnectConstants.NOTIFICATION_TITLE
import org.commcare.connect.ConnectConstants.OPPORTUNITY_ID
import org.commcare.connect.ConnectConstants.OPPORTUNITY_STATUS
import org.commcare.connect.ConnectConstants.OPPORTUNITY_UUID
import org.commcare.connect.ConnectConstants.PAYMENT_ID
import org.commcare.connect.ConnectConstants.PAYMENT_UUID
import org.commcare.connect.ConnectConstants.REDIRECT_ACTION
import org.commcare.connect.PersonalIdSessionManager
import org.commcare.connect.database.ConnectUserDatabaseUtil
import org.commcare.connect.database.NotificationRecordDatabaseHelper
import org.commcare.connect.network.base.PersonalIdOrConnectApiErrorHandler
import org.commcare.connect.network.personalId.PersonalIdApiHandler
import org.commcare.connect.network.personalId.parser.NotificationParseResult
import org.commcare.personalid.messaging.ConnectMessagingAttachmentDatabaseHelper
import org.commcare.personalid.messaging.ConnectMessagingAttachmentDownloadScheduler
import org.commcare.personalid.messaging.ConnectMessagingDatabaseHelper
import org.commcare.personalid.messaging.ConnectMessagingPreferences
import org.commcare.pn.helper.NotificationBroadcastHelper
import org.commcare.pn.workers.MessagingChannelsKeySyncWorker
import org.commcare.preferences.NotificationPrefs
import org.commcare.utils.coroutines.DispatcherProvider
import org.javarosa.core.services.Logger
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume

object PushNotificationApiHelper {
    const val MESSAGING_CHANNEL_KEYS_SYNC = "MESSAGING_CHANNEL_KEYS_SYNC"
    const val SYNC_BACKOFF_DELAY_IN_MINS: Long = 3

    @Volatile
    private var scope = CoroutineScope(SupervisorJob())

    /**
     * Cancels the retrievals still in flight and waits up to [timeoutMillis] for them to stop,
     * so none of them outlives the unit test that started it.
     */
    @VisibleForTesting
    fun cancelPendingRetrievals(timeoutMillis: Long) {
        val pending = scope
        scope = CoroutineScope(SupervisorJob())
        pending.cancel()
        runBlocking {
            withTimeoutOrNull(timeoutMillis) { pending.coroutineContext.job.join() }
        }
    }

    fun retrieveLatestPushNotificationsWithCallback(
        context: Context,
        listener: ConnectActivityCompleteListener,
    ) {
        scope.launch(DispatcherProvider.io()) {
            retrieveLatestPushNotifications(context)
                .onSuccess {
                    withContext(DispatcherProvider.main()) {
                        //  switching to main to touch views
                        listener.connectActivityComplete(true, null)
                    }
                }.onFailure {
                    withContext(DispatcherProvider.main()) {
                        //  switching to main to touch views
                        listener.connectActivityComplete(false, null)
                    }
                }
        }
    }

    suspend fun retrieveLatestPushNotifications(context: Context): Result<List<PushNotificationRecord>> {
        val pushNotificationListResult = callPushNotificationApi(context)
        return pushNotificationListResult
    }

    private suspend fun callPushNotificationApi(context: Context): Result<List<PushNotificationRecord>> {
        val user = ConnectUserDatabaseUtil.getUser()
        val retrievalScope = scope
        return suspendCancellableCoroutine { continuation ->

            object : PersonalIdApiHandler<NotificationParseResult>() {
                override fun onSuccess(parseResult: NotificationParseResult) {
                    if (!retrievalScope.isActive) {
                        return
                    }
                    if (!PersonalIdSessionManager.getInstance().isloggedIn()) {
                        continuation.resume(Result.success(emptyList()))
                        return
                    }

                    scheduleMessagingChannelsKeySync(context)
                    retrievalScope.launch(DispatcherProvider.io()) {
                        val (savedNotifications, savedNotificationIds) =
                            try {
                                processParsedDataIntoDB(context, parseResult)
                            } catch (e: IllegalStateException) {
                                Logger.exception("Could not store retrieved notifications", e)
                                continuation.resume(Result.failure(e))
                                return@launch
                            }
                        ConnectMessagingAttachmentDownloadScheduler.scheduleQueuedDownloads(context)

                        // Update notification preferences and send broadcasts
                        if (savedNotificationIds.isNotEmpty()) {
                            NotificationPrefs.setNotificationAsUnread(context)
                        }
                        if (savedNotificationIds.isNotEmpty() || parseResult.messagingNotificationIds.isNotEmpty()) {
                            NotificationBroadcastHelper.sendNewNotificationBroadcast(context)
                        }

                        // Acknowledge all notifications (both stored and messaging)
                        acknowledgeNotificationsReceipt(context, savedNotificationIds + parseResult.messagingNotificationIds)

                        continuation.resume(Result.success(savedNotifications))
                    }
                }

                override fun onFailure(
                    failureCode: PersonalIdOrConnectApiErrorCodes,
                    t: Throwable?,
                ) {
                    continuation.resume(
                        Result.failure(
                            Exception(
                                PersonalIdOrConnectApiErrorHandler.handle(
                                    context,
                                    failureCode,
                                    t,
                                ),
                            ),
                        ),
                    )
                }
            }.retrieveNotifications(context, user)
        }
    }

    /**
     * Processes parsed notification data into the database
     * @param context Android context
     * @param parseResult Result from parsing notification response
     * @return Pair of (saved notification records, saved notification IDs)
     */
    private fun processParsedDataIntoDB(
        context: Context,
        parseResult: NotificationParseResult,
    ): Pair<List<PushNotificationRecord>, List<String>> {
        // Store messaging channels
        if (parseResult.channels.isNotEmpty()) {
            ConnectMessagingDatabaseHelper.storeMessagingChannels(context, parseResult.channels, true)
        }

        // Store messaging messages
        if (parseResult.messages.isNotEmpty()) {
            ConnectMessagingDatabaseHelper.storeMessagingMessages(context, parseResult.messages, false)
        }

        if (parseResult.attachments.isNotEmpty()) {
            ConnectMessagingAttachmentDatabaseHelper.storeNewAttachments(
                parseResult.attachments,
                ConnectMessagingPreferences.isAutomaticDownloadEnabled(context),
            )
        }

        // Store non-messaging notifications
        val savedNotificationIds =
            if (parseResult.nonMessagingNotifications.isNotEmpty()) {
                NotificationRecordDatabaseHelper.storeNotifications(context, parseResult.nonMessagingNotifications)
            } else {
                emptyList()
            }

        val savedNotifications =
            parseResult.nonMessagingNotifications.filter {
                savedNotificationIds.contains(it.notificationId)
            }

        return Pair(savedNotifications, savedNotificationIds)
    }

    private suspend fun acknowledgeNotificationsReceipt(
        context: Context,
        savedNotificationIds: List<String>,
    ): Boolean {
        //  don't call server unnecessarily if nothing to update
        if (savedNotificationIds.isEmpty()) {
            return true
        }
        val user = ConnectUserDatabaseUtil.getUser()
        val acknowledged =
            suspendCancellableCoroutine { continuation ->
                object : PersonalIdApiHandler<Boolean>() {
                    override fun onSuccess(result: Boolean) {
                        continuation.resume(true)
                    }

                    override fun onFailure(
                        failureCode: PersonalIdOrConnectApiErrorCodes,
                        t: Throwable?,
                    ) {
                        continuation.resume(false)
                    }
                }.updateNotifications(context, user.userId, user.password, savedNotificationIds)
            }
        if (acknowledged) {
            NotificationRecordDatabaseHelper.updateColumnForNotifications(
                context,
                savedNotificationIds,
            ) { record ->
                record.acknowledged = true
            }
        }
        return acknowledged
    }

    fun convertPNRecordsToPayload(pnsRecords: List<PushNotificationRecord>?): ArrayList<Map<String, String>> {
        val pns = ArrayList<Map<String, String>>()
        pnsRecords?.let {
            it.map { pnRecord ->
                pns.add(convertPNRecordToPayload(pnRecord))
            }
        }
        return pns
    }

    fun convertPNRecordToPayload(pnRecord: PushNotificationRecord): HashMap<String, String> {
        val pn = HashMap<String, String>()
        pn.put(REDIRECT_ACTION, pnRecord.action)
        pn.put(NOTIFICATION_TITLE, pnRecord.title)
        pn.put(NOTIFICATION_BODY, pnRecord.body)
        pn.put(NOTIFICATION_ID, "" + pnRecord.notificationId)
        pn.put(NOTIFICATION_TIME_STAMP, pnRecord.createdDate.toString())
        pn.put(NOTIFICATION_STATUS, pnRecord.confirmationStatus)
        pn.put(NOTIFICATION_MESSAGE_ID, "" + pnRecord.connectMessageId)
        pn.put(NOTIFICATION_CHANNEL_ID, "" + pnRecord.channel)
        pn.put(OPPORTUNITY_ID, "" + pnRecord.opportunityId)
        pn.put(OPPORTUNITY_UUID, pnRecord.opportunityUUID)
        pn.put(PAYMENT_UUID, pnRecord.paymentUUID)
        pn.put(PAYMENT_ID, "" + pnRecord.paymentId)
        pn.put(NOTIFICATION_KEY, pnRecord.key)
        pn.put(OPPORTUNITY_STATUS, pnRecord.opportunityStatus)
        pn.put(META_SESSION_ENDPOINT_ID, pnRecord.sessionEndpointId)
        pn.put(META_REQUIRE_APP_SYNC, pnRecord.requireAppSync.toString())
        return pn
    }

    private fun scheduleMessagingChannelsKeySync(context: Context) {
        val channelsKeySyncWorkRequest =
            OneTimeWorkRequest
                .Builder(MessagingChannelsKeySyncWorker::class.java)
                .setConstraints(
                    Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build(),
                ).setBackoffCriteria(
                    androidx.work.BackoffPolicy.EXPONENTIAL,
                    SYNC_BACKOFF_DELAY_IN_MINS,
                    TimeUnit.MINUTES,
                ).build()

        WorkManager.getInstance(context).enqueueUniqueWork(
            MESSAGING_CHANNEL_KEYS_SYNC,
            ExistingWorkPolicy.KEEP,
            channelsKeySyncWorkRequest,
        )
    }
}
