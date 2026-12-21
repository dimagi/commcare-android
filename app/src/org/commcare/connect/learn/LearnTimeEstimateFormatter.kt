package org.commcare.connect.learn

import android.content.res.Resources
import org.commcare.dalvik.R

/**
 * Formats a learn module's estimated time, given in minutes, as the "Estimated time" label shown
 * on the opportunity and learn screens, e.g. "Estimated time: 1 hour 30 minutes".
 */
object LearnTimeEstimateFormatter {
    private const val MINUTES_PER_HOUR = 60

    @JvmStatic
    fun formatEstimatedTime(
        resources: Resources,
        totalMinutes: Int,
    ): String = resources.getString(R.string.connect_opportunity_estimated_time, formatDuration(resources, totalMinutes))

    private fun formatDuration(
        resources: Resources,
        totalMinutes: Int,
    ): String {
        val hours = totalMinutes / MINUTES_PER_HOUR
        val minutes = totalMinutes % MINUTES_PER_HOUR
        val hoursText = resources.getQuantityString(R.plurals.connect_learn_duration_hours, hours, hours)
        val minutesText = resources.getQuantityString(R.plurals.connect_learn_duration_minutes, minutes, minutes)
        return when {
            hours == 0 -> minutesText
            minutes == 0 -> hoursText
            else -> resources.getString(R.string.connect_learn_duration_hours_minutes, hoursText, minutesText)
        }
    }
}
