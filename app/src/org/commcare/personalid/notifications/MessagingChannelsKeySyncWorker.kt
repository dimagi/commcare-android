package org.commcare.personalid.notifications

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import org.commcare.CommCareApplication
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.personalid.core.utils.ConnectActivityCompleteListener
import org.commcare.personalid.messaging.MessageManager
import org.commcare.personalid.messaging.PersonalIdMessagingDatabaseHelper
import org.commcare.personalid.notifications.NotificationsSyncWorkerManager.Companion.schedulePushNotificationRetrievalWith

class MessagingChannelsKeySyncWorker(
    val context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {
    override suspend fun doWork(): Result {
        if (!PersonalIdSessionManager.getInstance().isloggedIn()) {
            return Result.success()
        }

        val existingChannels = PersonalIdMessagingDatabaseHelper.getMessagingChannels(context)
        existingChannels?.let {
            existingChannels.filter { it.consented && it.key.isEmpty() }.map {
                MessageManager.getChannelEncryptionKey(
                    context,
                    it,
                    object :
                        ConnectActivityCompleteListener {
                        override fun connectActivityComplete(
                            success: Boolean,
                            error: String?,
                        ) {
                            if (success) schedulePushNotificationRetrievalWith(context, 3000)
                        }
                    },
                )
            }
        }
        return Result.success()
    }
}
