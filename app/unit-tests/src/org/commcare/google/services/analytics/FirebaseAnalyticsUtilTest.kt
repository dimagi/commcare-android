package org.commcare.google.services.analytics

import android.os.Bundle
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareApplication
import org.commcare.CommCareTestApplication
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentMatchers.eq
import org.mockito.Mockito.doThrow
import org.mockito.Mockito.verify
import org.robolectric.annotation.Config

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class FirebaseAnalyticsUtilTest {
    private val analytics = CommCareApplication.instance().analyticsInstance

    @Test
    fun `a successful fetch is sent with its endpoint and a success of 1`() {
        FirebaseAnalyticsUtil.reportCccApiFetch("opportunities", true)

        assertFetchEventSent("opportunities", 1L)
    }

    @Test
    fun `a failed fetch is sent with its endpoint and a success of 0`() {
        FirebaseAnalyticsUtil.reportCccApiFetch("learning_progress", false)

        assertFetchEventSent("learning_progress", 0L)
    }

    @Test
    fun `an analytics error while reporting a fetch is not thrown`() {
        doThrow(IllegalStateException("analytics failed")).`when`(analytics).logEvent(any(), any())

        FirebaseAnalyticsUtil.reportCccApiFetch("opportunities", true)

        verify(analytics).logEvent(any(), any())
    }

    private fun assertFetchEventSent(
        endpoint: String,
        success: Long,
    ) {
        val params = ArgumentCaptor.forClass(Bundle::class.java)
        verify(analytics).logEvent(eq("ccc_api_fetch") ?: "", params.capture())
        assertEquals(setOf("endpoint", "success"), params.value.keySet())
        assertEquals(endpoint, params.value.getString("endpoint"))
        assertEquals(success, params.value.getLong("success"))
    }
}
