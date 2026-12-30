package org.commcare.personalid.messaging

import android.content.Context
import android.content.res.Configuration
import android.graphics.Color
import android.net.Uri
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebView
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.mockito.Mockito.verify
import org.mockito.Mockito.`when`
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File

/** The sandbox's settings and clients, set up on a Robolectric WebView without loading a page. */
@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdMessageCardSandboxTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val index = File(context.cacheDir, "sandbox-index").apply { writeText("<p>card</p>") }
    private val loader = PersonalIdMessageCardLoader.forMessage(MESSAGE_ID, mapOf("index.html" to index))!!
    private var stopped = 0
    private var killed = 0
    private val callbacks =
        object : PersonalIdMessageCardSandbox.Callbacks {
            override fun onHeightReported(cssPixels: Int) = Unit

            override fun onStopped() {
                stopped++
            }

            override fun onRendererKilled() {
                killed++
            }
        }
    private val webView = WebView(context).also { PersonalIdMessageCardSandbox.install(it, loader, callbacks) }
    private val client = shadowOf(webView).webViewClient as PersonalIdMessageCardSandbox.CardClient
    private val chromeClient = shadowOf(webView).webChromeClient as PersonalIdMessageCardSandbox.CardChromeClient

    @Test
    fun `S4 network loads are blocked and local files are out of reach`() {
        assertTrue(webView.settings.blockNetworkLoads)
        assertFalse(webView.settings.allowFileAccess)
        assertFalse(webView.settings.allowContentAccess)
    }

    @Test
    fun `S5 every navigation is refused, whoever starts it`() {
        for (url in listOf(loader.entryUrl, "https://example.com", "tel:123", "intent://x#Intent;end")) {
            assertTrue(url, client.shouldOverrideUrlLoading(webView, request(url)))
            @Suppress("DEPRECATION")
            assertTrue(url, client.shouldOverrideUrlLoading(webView, url))
        }
    }

    @Test
    fun `S5 no new windows, and downloads go nowhere`() {
        assertFalse(webView.settings.supportMultipleWindows())
        assertFalse(webView.settings.javaScriptCanOpenWindowsAutomatically)
        assertFalse(chromeClient.onCreateWindow(webView, false, true, null))
        assertNotNull("A WebView with no download listener hands downloads to the system", shadowOf(webView).downloadListener)
    }

    @Test
    fun `S2 every request is answered by the loader, never left to the network`() {
        assertEquals(200, client.shouldInterceptRequest(webView, request(loader.entryUrl)).statusCode)
        assertEquals(404, client.shouldInterceptRequest(webView, request("https://example.com/tracker.gif")).statusCode)
    }

    @Test
    fun `S6 dialogs are cancelled without being shown`() {
        val alert = mock(JsResult::class.java)
        val confirm = mock(JsResult::class.java)
        val beforeUnload = mock(JsResult::class.java)
        val prompt = mock(JsPromptResult::class.java)

        assertTrue(chromeClient.onJsAlert(webView, loader.entryUrl, "message", alert))
        assertTrue(chromeClient.onJsConfirm(webView, loader.entryUrl, "message", confirm))
        assertTrue(chromeClient.onJsBeforeUnload(webView, loader.entryUrl, "message", beforeUnload))
        assertTrue(chromeClient.onJsPrompt(webView, loader.entryUrl, "message", "default", prompt))

        verify(alert).cancel()
        verify(confirm).cancel()
        verify(beforeUnload).cancel()
        verify(prompt).cancel()
    }

    @Test
    fun `S6 permissions, location, file choosers and full-screen views are refused`() {
        val permission = mock(PermissionRequest::class.java)
        val geolocation = mock(GeolocationPermissions.Callback::class.java)
        val customView = mock(WebChromeClient.CustomViewCallback::class.java)

        chromeClient.onPermissionRequest(permission)
        chromeClient.onGeolocationPermissionsShowPrompt(loader.origin, geolocation)
        chromeClient.onShowCustomView(WebView(context), customView)

        verify(permission).deny()
        verify(geolocation).invoke(loader.origin, false, false)
        verify(customView).onCustomViewHidden()
        @Suppress("UNCHECKED_CAST")
        val chosenFiles = mock(ValueCallback::class.java) as ValueCallback<Array<Uri>>
        assertFalse(chromeClient.onShowFileChooser(webView, chosenFiles, mock(WebChromeClient.FileChooserParams::class.java)))
    }

    @Test
    fun `S6 console messages are dropped`() {
        assertTrue(chromeClient.onConsoleMessage(ConsoleMessage("secret", loader.entryUrl, 1, ConsoleMessage.MessageLevel.LOG)))
    }

    @Test
    fun `S7 the sandbox adds no JavaScript interface`() {
        assertNull(shadowOf(webView).getJavascriptInterface(PersonalIdMessageCardSandbox.HOST_OBJECT_NAME))
    }

    @Test
    fun `S7 only whole numbers from the card's own main frame count as heights`() {
        val origin = Uri.parse(loader.origin)

        assertEquals(320, PersonalIdMessageCardSandbox.reportedHeight("320", origin, true, loader))
        assertEquals(320, PersonalIdMessageCardSandbox.reportedHeight(" 320\n", origin, true, loader))
        assertNull("from a frame", PersonalIdMessageCardSandbox.reportedHeight("320", origin, false, loader))
        assertNull("another origin", PersonalIdMessageCardSandbox.reportedHeight("320", Uri.parse("https://example.com"), true, loader))
        for (data in listOf(null, "", "12.5", "320px", "{\"height\": 320}", "99999999999")) {
            assertNull(data, PersonalIdMessageCardSandbox.reportedHeight(data, origin, true, loader))
        }
    }

    @Test
    fun `S11 a crashed renderer is survived, and the card stopped`() {
        assertTrue(client.onRenderProcessGone(webView, rendererGone(crashed = true)))

        assertEquals(1, stopped)
        assertEquals(0, killed)
    }

    @Test
    fun `S11 a renderer the system killed is survived, and the card loaded again rather than stopped`() {
        assertTrue(client.onRenderProcessGone(webView, rendererGone(crashed = false)))

        assertEquals(0, stopped)
        assertEquals(1, killed)
    }

    @Test
    fun `S11 a renderer ended because it hung stops the card, though it did not crash`() {
        PersonalIdMessageCardSandbox.recordRendererEndedForHang()

        assertTrue(client.onRenderProcessGone(webView, rendererGone(crashed = false)))

        assertEquals(1, stopped)
        assertEquals(0, killed)
    }

    private fun rendererGone(crashed: Boolean): RenderProcessGoneDetail {
        val detail = mock(RenderProcessGoneDetail::class.java)
        `when`(detail.didCrash()).thenReturn(crashed)
        return detail
    }

    @Test
    fun `S12 localStorage is off`() {
        assertFalse(webView.settings.domStorageEnabled)
    }

    @Test
    fun `the page has a transparent background, script, and no zoom`() {
        assertEquals(Color.TRANSPARENT, shadowOf(webView).backgroundColor)
        assertTrue(webView.settings.javaScriptEnabled)
        assertFalse(webView.settings.supportZoom())
        assertFalse(webView.settings.useWideViewPort)
    }

    @Test
    fun `text follows the system font size`() {
        val largeText = Configuration(context.resources.configuration).apply { fontScale = 1.3f }
        val scaled = WebView(context.createConfigurationContext(largeText))

        PersonalIdMessageCardSandbox.install(scaled, loader, callbacks)

        assertEquals(130, scaled.settings.textZoom)
    }

    private fun request(url: String): WebResourceRequest {
        val request = mock(WebResourceRequest::class.java)
        `when`(request.url).thenReturn(Uri.parse(url))
        `when`(request.method).thenReturn("GET")
        return request
    }

    private companion object {
        const val MESSAGE_ID = "3f2a6c1e-0000-4000-8000-00000000abcd"
    }
}
