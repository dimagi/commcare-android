package org.commcare.personalid.core.network.base

import androidx.test.ext.junit.runners.AndroidJUnit4
import okhttp3.Request
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.commcare.CommCareTestApplication
import org.commcare.dalvik.BuildConfig
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class BaseApiClientTest {
    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    @Test
    fun `requests without an api version carry the app version header and no accept header`() {
        sendRequest(apiVersion = null)

        val recordedRequest = server.takeRequest()
        assertEquals(BuildConfig.VERSION_NAME, recordedRequest.getHeader("X-CommCare-App-Version"))
        assertNull(recordedRequest.getHeader("Accept"))
    }

    @Test
    fun `requests carry the app version header alongside the api version accept header`() {
        sendRequest(apiVersion = "2.0")

        val recordedRequest = server.takeRequest()
        assertEquals(BuildConfig.VERSION_NAME, recordedRequest.getHeader("X-CommCare-App-Version"))
        assertEquals("application/json;version=2.0", recordedRequest.getHeader("Accept"))
    }

    private fun sendRequest(apiVersion: String?) {
        server.enqueue(MockResponse().setResponseCode(200))
        val baseUrl = server.url("/").toString()
        val retrofit = BaseApiClient.buildRetrofitClient(baseUrl, apiVersion)
        retrofit
            .callFactory()
            .newCall(Request.Builder().url(baseUrl).build())
            .execute()
            .close()
    }
}
