package org.commcare.views

import android.view.ViewGroup
import android.webkit.RenderProcessGoneDetail
import android.webkit.WebView
import android.webkit.WebViewClient

/**
 * A WebViewClient that keeps the app alive when the WebView renderer dies.
 *
 * Every WebView in the app shares one renderer process, so a crash or hang in any of them (an HTML
 * message card, say) ends all of them, and Android kills the app if any live WebView's client does
 * not handle onRenderProcessGone. So every WebView the app creates uses this client, or handles
 * renderer death itself as message cards do (invariant S11 in docs/connect/messaging-cards.md).
 *
 * Storage: on devices whose WebView has no profiles, message cards share the default profile with
 * every other WebView, and PersonalID logout after a card was shown clears that profile's cookies,
 * IndexedDB and web storage for the whole app. A WebView that keeps state there (a signed-in page,
 * say) loses it then. See "Adding a WebView to the app" in docs/connect/messaging-cards.md.
 */
open class RendererSafeWebViewClient : WebViewClient() {
    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean {
        // A WebView whose renderer is gone cannot be used again
        (view.parent as? ViewGroup)?.removeView(view)
        view.destroy()
        onRendererGone(view)
        return true
    }

    /** Called once the dead WebView has been removed and destroyed. */
    protected open fun onRendererGone(view: WebView) = Unit
}
