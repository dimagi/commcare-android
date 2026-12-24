package org.commcare.personalid.core.workers

import android.content.Context
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequest
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.commcare.util.LogTypes
import org.javarosa.core.services.Logger

/**
 * Enqueues a unique periodic job and replaces it if it has failed.
 *
 * A periodic job reaches [WorkInfo.State.FAILED] when WorkManager cannot create its worker
 * (e.g. its class was renamed or moved) or the worker throws.
 * [ExistingPeriodicWorkPolicy.UPDATE] leaves a failed job as it is, so without this the job
 * would never run again. The check and any replacement run on WorkManager's executor, after
 * this call returns.
 */
object PeriodicWorkScheduler {
    @JvmStatic
    fun enqueueRecoveringFailed(
        context: Context,
        uniqueWorkName: String,
        request: PeriodicWorkRequest,
    ) {
        val workManager = WorkManager.getInstance(context)
        workManager.enqueueUniquePeriodicWork(uniqueWorkName, ExistingPeriodicWorkPolicy.UPDATE, request)

        val jobs = workManager.getWorkInfosForUniqueWork(uniqueWorkName)
        // Runs on WorkManager's serial executor after the UPDATE above, so it sees its result.
        jobs.addListener({
            try {
                replaceIfFailed(workManager, uniqueWorkName, request, jobs.get())
            } catch (e: InterruptedException) {
                Thread.currentThread().interrupt()
                Logger.exception("Interrupted while checking periodic work $uniqueWorkName for failure", e)
            } catch (e: Exception) {
                Logger.exception("Failed to check periodic work $uniqueWorkName for failure", e)
            }
        }, Runnable::run)
    }

    // KEEP replaces a job only if none is ENQUEUED or RUNNING, so a replacement already made by
    // an overlapping call that also saw the failure is kept.
    internal fun replaceIfFailed(
        workManager: WorkManager,
        uniqueWorkName: String,
        request: PeriodicWorkRequest,
        jobs: List<WorkInfo>,
    ) {
        if (hasFailed(jobs)) {
            Logger.log(LogTypes.TYPE_MAINTENANCE, "Replacing failed periodic work $uniqueWorkName")
            workManager.enqueueUniquePeriodicWork(uniqueWorkName, ExistingPeriodicWorkPolicy.KEEP, request)
        }
    }

    internal fun hasFailed(jobs: List<WorkInfo>): Boolean = jobs.any { it.state == WorkInfo.State.FAILED }
}
