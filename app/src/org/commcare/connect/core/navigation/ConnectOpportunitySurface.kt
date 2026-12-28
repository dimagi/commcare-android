package org.commcare.connect.core.navigation

/** A surface Opportunity Home shows, which redraws itself when the page publishes a refreshed job. */
interface ConnectOpportunitySurface {
    fun onActiveJobRefreshed()
}
