package org.commcare.pn.workers

import android.content.Context
import androidx.annotation.VisibleForTesting
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.google.android.gms.tasks.Tasks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.commcare.utils.FirebaseMessagingUtil
import org.javarosa.core.services.Logger
import java.util.concurrent.ExecutionException
import java.util.concurrent.TimeUnit

/**
 * Fetches the FCM token once the device has a network connection, after a fetch at app start failed with
 * SERVICE_NOT_AVAILABLE (mostly devices that were offline). Retries with backoff up to [MAX_ATTEMPTS] times.
 */
class FcmTokenRetryWorker(
    context: Context,
    workerParams: WorkerParameters,
) : CoroutineWorker(context, workerParams) {
    override suspend fun doWork(): Result =
        withContext(Dispatchers.IO) {
            // retryFCMTokenFetch stores the token and logs the outcome; this only decides whether to retry.
            val succeeded =
                try {
                    !Tasks.await(FirebaseMessagingUtil.retryFCMTokenFetch()).isNullOrEmpty()
                } catch (_: ExecutionException) {
                    false // retryFCMTokenFetch already logged the failure
                } catch (e: Exception) {
                    Logger.exception("FCM token retry for SERVICE_NOT_AVAILABLE could not start the token fetch", e)
                    false
                }
            when {
                succeeded -> Result.success()
                runAttemptCount + 1 < MAX_ATTEMPTS -> Result.retry()
                else -> Result.failure()
            }
        }

    companion object {
        @VisibleForTesting
        internal const val FCM_WORK_NAME = "fcm_token_retry"
        private const val MAX_ATTEMPTS = 5
        private const val INITIAL_BACKOFF_SECONDS = 30L

        @JvmStatic
        fun enqueue(context: Context) {
            val request =
                OneTimeWorkRequestBuilder<FcmTokenRetryWorker>()
                    .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
                    .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, INITIAL_BACKOFF_SECONDS, TimeUnit.SECONDS)
                    .build()
            try {
                WorkManager
                    .getInstance(context)
                    .enqueueUniqueWork(FCM_WORK_NAME, ExistingWorkPolicy.KEEP, request)
            } catch (e: IllegalStateException) {
                // Called from a Firebase listener on the main thread, so a failure here must not crash the app.
                Logger.exception("Failed to schedule FCM token retry", e)
            }
        }
    }
}
