package org.commcare.personalid.messaging

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentRecord
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.commcare.utils.coroutines.DispatcherProvider

class PersonalIdMessagingAttachmentDownloadWorker(
    context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {
    override suspend fun doWork(): Result {
        val user = ConnectUserDatabaseUtil.getUser()
        if (!PersonalIdSessionManager.getInstance().isloggedIn() || user == null) {
            return Result.success()
        }
        val requestedAttachmentId = inputData.getString(KEY_ATTACHMENT_ID)
        if (requestedAttachmentId == null && !PersonalIdMessagingPreferences.isAutomaticDownloadEnabled(applicationContext)) {
            return Result.success()
        }
        val downloader =
            PersonalIdMessagingAttachmentDownloader(
                applicationContext,
                PersonalIdAttachmentFetcher(user.userId, user.password),
            )
        val isEligible = eligibilityFromInput()
        val result =
            withContext(DispatcherProvider.io()) {
                PersonalIdMessagingAttachmentDownloader.passLock.withLock {
                    downloader.runPass(isEligible) { isStopped }
                }
            }
        if (result != PersonalIdMessagingAttachmentDownloader.PassResult.RETRY_LATER) {
            return Result.success()
        }
        if (requestedAttachmentId != null && !inputData.getBoolean(KEY_BACKGROUND_RETRY, false)) {
            PersonalIdMessagingAttachmentDownloadScheduler.retryRequestedDownloadLater(applicationContext, requestedAttachmentId)
            return Result.success()
        }
        return Result.retry()
    }

    private fun eligibilityFromInput(): (ConnectMessagingAttachmentRecord) -> Boolean {
        val requestedAttachmentId = inputData.getString(KEY_ATTACHMENT_ID)
        if (requestedAttachmentId != null) {
            return { it.attachmentId == requestedAttachmentId }
        }
        val sizeRange = inputData.getLong(KEY_MIN_SIZE_BYTES, 0L)..inputData.getLong(KEY_MAX_SIZE_BYTES, Long.MAX_VALUE)
        return { it.size in sizeRange }
    }

    companion object {
        const val KEY_MIN_SIZE_BYTES = "min_size_bytes"
        const val KEY_MAX_SIZE_BYTES = "max_size_bytes"
        const val KEY_ATTACHMENT_ID = "attachment_id"
        const val KEY_BACKGROUND_RETRY = "background_retry"
    }
}
