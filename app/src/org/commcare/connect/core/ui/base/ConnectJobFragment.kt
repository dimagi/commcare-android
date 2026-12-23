package org.commcare.fragments.connect

import android.os.Bundle
import androidx.viewbinding.ViewBinding
import org.commcare.activities.connect.ConnectActivity
import org.commcare.android.database.connect.models.ConnectJobRecord
import org.commcare.fragments.base.BaseConnectFragment

abstract class ConnectJobFragment<T : ViewBinding> : BaseConnectFragment<T>() {
    protected lateinit var job: ConnectJobRecord

    private val connectActivity: ConnectActivity get() = requireActivity() as ConnectActivity

    /** Keyed by job too, so an install one opportunity started never shows on another's screen. */
    override val installOwnerKey: String get() = "${javaClass.name}:${job.jobUUID}"

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        loadActiveJobOrExit()
    }

    private fun loadActiveJobOrExit() {
        if (connectActivity.activeJob == null) {
            connectActivity.leaveForMissingActiveJob()
            return
        }
        reloadActiveJob()
    }

    protected fun setActiveJob(updatedJob: ConnectJobRecord) {
        job = updatedJob
        connectActivity.activeJob = updatedJob
    }

    protected fun reloadActiveJob() {
        job = connectActivity.activeJob
    }

    /** Opens this opportunity's learn or delivery app, installing it first if need be. */
    protected fun launchApp(isLearning: Boolean) = launchApp(job, isLearning)

    override fun getEndpoint(): String? = null
}
