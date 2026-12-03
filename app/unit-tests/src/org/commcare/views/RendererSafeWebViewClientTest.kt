package org.commcare.views

import android.content.Context
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.graph.view.GraphView
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito.mock
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class RendererSafeWebViewClientTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test
    fun `S11 a dead renderer is survived, and its WebView removed and destroyed`() {
        val gone = mutableListOf<WebView>()
        val client =
            object : RendererSafeWebViewClient() {
                override fun onRendererGone(view: WebView) {
                    gone += view
                }
            }
        val webView = WebView(context)
        FrameLayout(context).addView(webView)

        assertTrue(client.onRenderProcessGone(webView, mock(RenderProcessGoneDetail::class.java)))

        assertNull(webView.parent)
        assertTrue(shadowOf(webView).wasDestroyCalled())
        assertEquals(listOf(webView), gone)
    }

    @Test
    fun `S11 graph WebViews survive a dead renderer`() {
        val graph = GraphView(context, "Weight", false).getView("<html></html>")

        assertTrue(shadowOf(graph).webViewClient is RendererSafeWebViewClient)
    }

    @Test
    fun `S11 a graph's owner hears that its WebView is gone, so it can drop a cached copy`() {
        var gone = 0
        val graph = GraphView(context, "Weight", false).getView("<html></html>") { gone++ }

        val client = shadowOf(graph).webViewClient as RendererSafeWebViewClient

        client.onRenderProcessGone(graph, mock(RenderProcessGoneDetail::class.java))

        assertEquals(1, gone)
        assertTrue(shadowOf(graph).wasDestroyCalled())
    }
}
