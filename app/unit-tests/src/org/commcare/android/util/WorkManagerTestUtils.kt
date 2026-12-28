package org.commcare.android.util

import android.content.Context
import androidx.work.WorkInfo
import androidx.work.WorkManager
import org.junit.Assert.assertEquals

/** WorkManager lookups for Robolectric tests. */
object WorkManagerTestUtils {
    /** Returns the one unfinished job under [uniqueWorkName], failing the test unless there is exactly one. */
    fun getSingleActiveWork(
        context: Context,
        uniqueWorkName: String,
    ): WorkInfo {
        val jobs = WorkManager.getInstance(context).getWorkInfosForUniqueWork(uniqueWorkName).get()
        val activeJobs = jobs.filterNot { it.state.isFinished }
        assertEquals(jobs.toString(), 1, activeJobs.size)
        return activeJobs.single()
    }
}
