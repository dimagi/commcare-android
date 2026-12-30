package org.commcare.personalid.messaging

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Color
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.Message
import android.view.View
import android.webkit.ConsoleMessage
import android.webkit.GeolocationPermissions
import android.webkit.JsPromptResult
import android.webkit.JsResult
import android.webkit.PermissionRequest
import android.webkit.RenderProcessGoneDetail
import android.webkit.ValueCallback
import android.webkit.WebChromeClient
import android.webkit.WebResourceRequest
import android.webkit.WebResourceResponse
import android.webkit.WebSettings
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.VisibleForTesting
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import androidx.webkit.WebViewRenderProcess
import androidx.webkit.WebViewRenderProcessClient
import java.util.Collections
import java.util.WeakHashMap
import kotlin.math.roundToInt

/**
 * Sets up a card's WebView as the sandbox: files only from its own message, no network, no
 * navigation, no dialogs or permissions, and one channel back to the app, for the page's height.
 * Invariants S2 to S8 and S11 to S13 in docs/connect/messaging-cards.md. Never add a JavaScript
 * interface to a card.
 */
object PersonalIdMessageCardSandbox {
    /** The object the page sees as window.cardHost. It carries only the height (S7). */
    const val HOST_OBJECT_NAME = "cardHost"

    /** Card storage per login. Tests replace it, as Robolectric has no WebView profile store. */
    @VisibleForTesting
    var profiles = PersonalIdMessageCardProfiles(WebViewCardProfileBackend)

    /** Adds the androidx.webkit parts and loads the page. Tests replace it, as Robolectric cannot run them. */
    @VisibleForTesting
    var startPage: (WebView, PersonalIdMessageCardLoader, Callbacks) -> Unit = ::addChannelsAndLoad

    /**
     * S8 and S14. Removes WebRTC before the page's own scripts run (a speed bump, not a wall: D28
     * accepts the bypass), then reports the html element's laid-out height whenever it changes.
     * Not scrollHeight, which never drops below the view's current height.
     */
    val DOCUMENT_START_SCRIPT =
        """
        (() => {
          for (const name of ["RTCPeerConnection", "webkitRTCPeerConnection", "RTCDataChannel"]) {
            try { delete window[name]; } catch (e) {}
          }
          const host = window.cardHost;
          if (!host) return;
          let last = -1;
          const report = () => {
            const height = Math.ceil(document.documentElement.getBoundingClientRect().height);
            if (height !== last) { last = height; host.postMessage(String(height)); }
          };
          const start = () => { new ResizeObserver(report).observe(document.documentElement); report(); };
          if (document.readyState === "loading") {
            document.addEventListener("DOMContentLoaded", start, { once: true });
          } else {
            start();
          }
        })();
        """.trimIndent()

    interface Callbacks {
        /** The page's height in CSS pixels, as the page itself reported it. Untrusted: clamp it. */
        fun onHeightReported(cssPixels: Int)

        /** The renderer crashed, or hung and was ended. The WebView must be removed and destroyed; the card stays stopped. */
        fun onStopped()

        /**
         * The system ended the renderer, most likely for memory, as it can while the app is in the
         * background. No card is at fault: the WebView must be removed and destroyed, and the card loaded again.
         */
        fun onRendererKilled()
    }

    // Card WebViews this process has set up, and those whose renderer we ended because it hung, so that
    // ending it can be told apart from the system killing it (S11). Weak: destroyed WebViews drop out.
    // Main thread only
    private val cardWebViews: MutableSet<WebView> = Collections.newSetFromMap(WeakHashMap())
    private val endedForHang: MutableSet<WebView> = Collections.newSetFromMap(WeakHashMap())

    /**
     * Puts a new card WebView in the cards' current profile, where the WebView supports profiles (S12).
     * Must run before anything else uses the WebView. On older WebViews cards share the default profile.
     */
    @JvmStatic
    @SuppressLint("RequiresFeature")
    fun useCardProfile(webView: WebView) {
        profiles.prepareForCard(webView.context)?.let { WebViewCompat.setProfile(webView, it) }
    }

    /**
     * The startup half of the logout cleanup (S13). Never throws, so it is safe to call from
     * Application.onCreate.
     *
     * WebView refuses to delete a profile once it has been loaded in the running process, and a
     * loaded profile stays loaded until the process ends. So the card profile in use at logout cannot
     * be deleted then: its Cache Storage in particular stays on disk until a new process deletes the
     * whole profile, before any card loads one. Logout leaves a sentinel for this; this deletes the
     * old profiles at the next app start, without waiting for the user to open messaging again.
     *
     * With no sentinel this is one preferences read. WebView is only touched, which loads its engine
     * and is a real cost at startup, when there is something to delete, and that work is posted to
     * run after Application.onCreate rather than inside it.
     */
    @JvmStatic
    fun deleteStaleProfilesIfPending(context: Context) {
        try {
            val appContext = context.applicationContext
            val cardProfiles = profiles
            if (cardProfiles.isCleanupPending(appContext)) {
                Handler(Looper.getMainLooper()).post { cardProfiles.deleteStaleProfiles(appContext) }
            }
        } catch (e: RuntimeException) {
            // Card cleanup must never affect app startup
        }
    }

    /** Configures the WebView as a sandbox for this card and loads it. Device support must already be checked. */
    @JvmStatic
    fun load(
        webView: WebView,
        loader: PersonalIdMessageCardLoader,
        callbacks: Callbacks,
    ) {
        install(webView, loader, callbacks)
        startPage(webView, loader, callbacks)
    }

    /** The settings and clients: the part of the sandbox that plain WebView calls set up (S4 to S6). */
    @VisibleForTesting
    fun install(
        webView: WebView,
        loader: PersonalIdMessageCardLoader,
        callbacks: Callbacks,
    ) {
        configure(webView.settings, webView.resources.configuration.fontScale)
        webView.setBackgroundColor(Color.TRANSPARENT)
        webView.setDownloadListener { _, _, _, _, _ -> }
        webView.webViewClient = CardClient(loader, callbacks)
        webView.webChromeClient = CardChromeClient()
        cardWebViews += webView
    }

    /** Before ending a hung renderer: every card WebView on it is about to go, and each is stopped, not reloaded. */
    @VisibleForTesting
    fun recordRendererEndedForHang() {
        endedForHang += cardWebViews
    }

    /**
     * S7: a message on the height channel counts only from the card's main frame and origin, and only
     * as a whole number. Null for anything else.
     */
    @VisibleForTesting
    fun reportedHeight(
        data: String?,
        sourceOrigin: Uri,
        isMainFrame: Boolean,
        loader: PersonalIdMessageCardLoader,
    ): Int? = if (isMainFrame && loader.isOrigin(sourceOrigin)) data?.trim()?.toIntOrNull() else null

    @SuppressLint("RequiresFeature")
    private fun addChannelsAndLoad(
        webView: WebView,
        loader: PersonalIdMessageCardLoader,
        callbacks: Callbacks,
    ) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
            WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_CLIENT_BASIC_USAGE)
        ) {
            WebViewCompat.setWebViewRenderProcessClient(webView, UnresponsiveRendererClient)
        }
        val origins = setOf(loader.origin)
        WebViewCompat.addWebMessageListener(webView, HOST_OBJECT_NAME, origins) { _, message, sourceOrigin, isMainFrame, _ ->
            reportedHeight(message.data, sourceOrigin, isMainFrame, loader)?.let(callbacks::onHeightReported)
        }
        WebViewCompat.addDocumentStartJavaScript(webView, DOCUMENT_START_SCRIPT, origins)
        webView.loadUrl(loader.entryUrl)
    }

    /** Clears what cards stored on their own origins, for logout (S12, S13; see PersonalIdMessageCardProfiles.retire). */
    @JvmStatic
    fun clearStoredData(context: Context) {
        val appContext = context.applicationContext
        val cardProfiles = profiles
        Handler(Looper.getMainLooper()).post { cardProfiles.retire(appContext) }
    }

    @SuppressLint("SetJavaScriptEnabled")
    private fun configure(
        settings: WebSettings,
        fontScale: Float,
    ) {
        settings.javaScriptEnabled = true
        settings.allowFileAccess = false
        settings.allowContentAccess = false
        // A backstop: responses from shouldInterceptRequest still load
        settings.blockNetworkLoads = true
        settings.domStorageEnabled = false
        settings.setGeolocationEnabled(false)
        settings.setSupportMultipleWindows(false)
        settings.javaScriptCanOpenWindowsAutomatically = false
        settings.mediaPlaybackRequiresUserGesture = true
        settings.setSupportZoom(false)
        settings.builtInZoomControls = false
        settings.displayZoomControls = false
        settings.useWideViewPort = false
        settings.loadWithOverviewMode = false
        settings.textZoom = (fontScale * 100).roundToInt()
    }

    @VisibleForTesting
    class CardClient(
        private val loader: PersonalIdMessageCardLoader,
        private val callbacks: Callbacks,
    ) : WebViewClient() {
        // Never null: null would send the request to the network
        override fun shouldInterceptRequest(
            view: WebView,
            request: WebResourceRequest,
        ): WebResourceResponse = loader.respond(request.url.toString(), request.method)

        // Links, location changes and window.open end here; form posts skip it, so the CSP's form-action stops them
        override fun shouldOverrideUrlLoading(
            view: WebView,
            request: WebResourceRequest,
        ): Boolean = true

        @Deprecated("Superseded by the WebResourceRequest version; kept so no navigation slips through")
        override fun shouldOverrideUrlLoading(
            view: WebView,
            url: String,
        ): Boolean = true

        // Returning true keeps the app alive. Every WebView in the app hears this, as they share one renderer, so
        // the app's other WebViews use RendererSafeWebViewClient
        override fun onRenderProcessGone(
            view: WebView,
            detail: RenderProcessGoneDetail,
        ): Boolean {
            cardWebViews -= view
            if (detail.didCrash() || endedForHang.remove(view)) {
                callbacks.onStopped()
            } else {
                callbacks.onRendererKilled()
            }
            return true
        }
    }

    @VisibleForTesting
    class CardChromeClient : WebChromeClient() {
        override fun onPermissionRequest(request: PermissionRequest) {
            request.deny()
        }

        override fun onGeolocationPermissionsShowPrompt(
            origin: String?,
            callback: GeolocationPermissions.Callback,
        ) {
            callback.invoke(origin, false, false)
        }

        override fun onShowFileChooser(
            webView: WebView,
            filePathCallback: ValueCallback<Array<Uri>>,
            fileChooserParams: FileChooserParams,
        ): Boolean = false

        // Dialogs would appear as the app's own, which a card could use to imitate it
        override fun onJsAlert(
            view: WebView,
            url: String?,
            message: String?,
            result: JsResult,
        ): Boolean {
            result.cancel()
            return true
        }

        override fun onJsConfirm(
            view: WebView,
            url: String?,
            message: String?,
            result: JsResult,
        ): Boolean {
            result.cancel()
            return true
        }

        override fun onJsPrompt(
            view: WebView,
            url: String?,
            message: String?,
            defaultValue: String?,
            result: JsPromptResult,
        ): Boolean {
            result.cancel()
            return true
        }

        override fun onJsBeforeUnload(
            view: WebView,
            url: String?,
            message: String?,
            result: JsResult,
        ): Boolean {
            result.cancel()
            return true
        }

        override fun onCreateWindow(
            view: WebView,
            isDialog: Boolean,
            isUserGesture: Boolean,
            resultMsg: Message?,
        ): Boolean = false

        override fun onShowCustomView(
            view: View?,
            callback: CustomViewCallback?,
        ) {
            callback?.onCustomViewHidden()
        }

        // A card's console may hold its content; it is not logged
        override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean = true
    }

    /** Android 10 and later: a card stuck in a loop has its renderer ended, which onRenderProcessGone then reports. */
    private object UnresponsiveRendererClient : WebViewRenderProcessClient() {
        override fun onRenderProcessUnresponsive(
            view: WebView,
            renderer: WebViewRenderProcess?,
        ) {
            if (renderer != null && WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_TERMINATE)) {
                recordRendererEndedForHang()
                renderer.terminate()
            }
        }

        override fun onRenderProcessResponsive(
            view: WebView,
            renderer: WebViewRenderProcess?,
        ) = Unit
    }
}
