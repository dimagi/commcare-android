package org.commcare.preferences

import io.mockk.mockkStatic
import io.mockk.verify
import org.commcare.activities.BaseHomeScreenActivityTest
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.junit.Assert.assertNotNull
import org.junit.Test
import org.robolectric.shadows.ShadowDialog

/**
 * The Advanced Actions and App Manager screens clear user data through
 * [AdvancedActionsPreferences.reportAndClearUserData]; home is only the host activity here.
 */
class ClearUserDataAnalyticsTest : BaseHomeScreenActivityTest() {
    @Test
    fun `clearing user data from advanced actions logs the advanced action and asks to confirm`() {
        mockkStatic(FirebaseAnalyticsUtil::class)
        val host = buildVisibleHome()

        AdvancedActionsPreferences.reportAndClearUserData(host)

        verify(exactly = 1) {
            FirebaseAnalyticsUtil.reportAdvancedActionSelected(AnalyticsParamValue.CLEAR_USER_DATA)
        }
        assertNotNull("clearing should wait for the user to confirm", ShadowDialog.getLatestDialog())
    }
}
