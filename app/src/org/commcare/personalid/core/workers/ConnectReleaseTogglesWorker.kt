package org.commcare.personalid.core.workers

import android.content.Context
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequest
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import org.commcare.android.database.connect.models.ConnectReleaseToggleRecord
import org.commcare.personalid.core.db.ConnectUserDatabaseUtil
import org.commcare.personalid.core.network.PersonalIdApiHandler
import org.commcare.personalid.core.session.PersonalIdSessionManager
import org.javarosa.core.services.Logger
import java.util.concurrent.TimeUnit
import kotlin.coroutines.resume
import kotlin.coroutines.suspendCoroutine

class ConnectReleaseTogglesWorker(
    val context: Context,
    workerParameters: WorkerParameters,
) : CoroutineWorker(context, workerParameters) {
    override suspend fun doWork(): Result {
        val personalIdSessionManager = PersonalIdSessionManager.getInstance()
        if (!personalIdSessionManager.isloggedIn()) {
            return Result.failure()
        }

        val user = ConnectUserDatabaseUtil.getUser()

        return suspendCoroutine { continuation ->
            object : PersonalIdApiHandler<List<ConnectReleaseToggleRecord>>() {
                override fun onFailure(
                    errorCode: PersonalIdOrConnectApiErrorCodes,
                    t: Throwable?,
                ) {
                    Logger.exception("Failed to get feature release toggles in background!", t)

                    if (errorCode == PersonalIdOrConnectApiErrorCodes.NETWORK_ERROR) {
                        continuation.resume(Result.retry())
                    } else {
                        continuation.resume(Result.failure())
                    }
                }

                override fun onSuccess(data: List<ConnectReleaseToggleRecord>) {
                    continuation.resume(Result.success())
                }
            }.getReleaseToggles(context, user.userId, user.password)
        }
    }

    companion object {
        private const val ONE_TIME_FETCH_WORK_NAME = "connect_release_toggles_one_time_fetch_worker"
        private const val PERIODIC_FETCH_WORK_NAME = "connect_release_toggles_periodic_fetch_worker"

        fun scheduleOneTimeFetch(context: Context) {
            val workRequest =
                OneTimeWorkRequest
                    .Builder(ConnectReleaseTogglesWorker::class.java)
                    .setConstraints(getWorkConstraints())
                    .build()

            WorkManager.getInstance(context).enqueueUniqueWork(
                ONE_TIME_FETCH_WORK_NAME,
                ExistingWorkPolicy.KEEP,
                workRequest,
            )
        }

        fun schedulePeriodicFetch(context: Context) {
            val workRequest =
                PeriodicWorkRequest
                    .Builder(
                        ConnectReleaseTogglesWorker::class.java,
                        4,
                        TimeUnit.HOURS,
                    ).setConstraints(getWorkConstraints())
                    .build()

            // UPDATE keeps the existing schedule (so re-scheduling on unlock doesn't trigger an
            // immediate run) while still picking up any changes to the request itself.
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                PERIODIC_FETCH_WORK_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                workRequest,
            )
        }

        fun cancelPeriodicFetch(context: Context) {
            WorkManager
                .getInstance(context)
                .cancelUniqueWork(PERIODIC_FETCH_WORK_NAME)
        }

        private fun getWorkConstraints(): Constraints =
            Constraints
                .Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()
    }
}
