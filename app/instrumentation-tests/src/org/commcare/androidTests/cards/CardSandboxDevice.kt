package org.commcare.androidTests.cards

import android.content.Context
import android.net.Uri
import android.os.Build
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
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.annotation.RequiresApi
import androidx.test.platform.app.InstrumentationRegistry
import androidx.webkit.WebViewCompat
import org.commcare.personalid.messaging.PersonalIdMessageCardLoader
import org.commcare.personalid.messaging.PersonalIdMessageCardSandbox
import org.commcare.personalid.messaging.PersonalIdMessageCardWebView
import org.json.JSONObject
import org.json.JSONTokener
import java.io.Closeable
import java.io.File
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.ServerSocket
import java.util.UUID
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/**
 * Runs cards in the real sandbox on a device: the app's own loader, settings, clients, card profile,
 * document-start script and height channel, in a real card WebView. See docs/connect/messaging-cards.md.
 *
 * The WebView is laid out at a phone's size but never attached to a window, so no screen or login is
 * needed. Nothing is drawn, so what needs drawing (ResizeObserver after the first height report, taps)
 * is out of reach here; the manual fixtures beside the probes cover those.
 *
 * Every request, navigation, dialog, permission request and console line is recorded on its way to
 * the sandbox's own clients, which still decide each one. A trap on localhost records any connection
 * that gets out.
 */
@RequiresApi(Build.VERSION_CODES.O)
class CardSandboxDevice : Closeable {
    val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    val trap = ConnectionTrap()
    private val cards = mutableListOf<ShownCard>()
    private val packages = File(context.cacheDir, "card-sandbox-device").apply { deleteRecursively() }

    /** A probe or fixture from this APK's assets (card-sandbox/<name>), with config.json naming the trap. */
    fun packageFromAssets(name: String): Map<String, File> {
        val assets = InstrumentationRegistry.getInstrumentation().context.assets
        val folder = newPackageFolder(name)
        for (file in assets.list("$ASSET_ROOT/$name").orEmpty()) {
            assets.open("$ASSET_ROOT/$name/$file").use { input -> File(folder, file).outputStream().use { input.copyTo(it) } }
        }
        File(folder, "config.json").writeText(JSONObject().put("trap", trap.address).toString())
        return attachmentsIn(folder)
    }

    /** A card folder as the local message server sends it: its files, less the message's own text files. */
    fun packageFromFolder(folder: File): Map<String, File> {
        require(folder.isDirectory) { "No card folder at $folder" }
        return attachmentsIn(folder)
    }

    fun show(
        files: Map<String, File>,
        messageId: String = UUID.randomUUID().toString(),
        extraStartScript: String? = null,
    ): ShownCard {
        val loader = requireNotNull(PersonalIdMessageCardLoader.forMessage(messageId, files)) { "Not a card message id: $messageId" }
        return onMain {
            val webView = PersonalIdMessageCardWebView(context)
            val density = context.resources.displayMetrics.density
            val width = (CARD_WIDTH_DP * density).toInt()
            val height = (WINDOW_HEIGHT_DP * density).toInt()
            webView.measure(
                View.MeasureSpec.makeMeasureSpec(width, View.MeasureSpec.EXACTLY),
                View.MeasureSpec.makeMeasureSpec(height, View.MeasureSpec.EXACTLY),
            )
            webView.layout(0, 0, width, height)
            val card = ShownCard(messageId, loader, webView)
            // The sandbox exactly as the app sets it up, with recorders in front of its two clients
            PersonalIdMessageCardSandbox.install(webView, loader, card.callbacks)
            webView.webViewClient = RecordingClient(webView.webViewClient, card)
            webView.webChromeClient = RecordingChromeClient(requireNotNull(webView.webChromeClient), card)
            extraStartScript?.let { WebViewCompat.addDocumentStartJavaScript(webView, it, setOf(loader.origin)) }
            PersonalIdMessageCardSandbox.startPage(webView, loader, card.callbacks)
            cards += card
            card
        }
    }

    /** Logs the cards out, as PersonalID logout does: later cards start with empty storage. */
    fun logOutCards() {
        PersonalIdMessageCardSandbox.clearStoredData(context)
        InstrumentationRegistry.getInstrumentation().waitForIdleSync()
    }

    override fun close() {
        onMain { cards.forEach { it.webView.destroy() } }
        trap.close()
        packages.deleteRecursively()
    }

    private fun newPackageFolder(name: String) = File(packages, "$name-${UUID.randomUUID()}").apply { mkdirs() }

    private fun attachmentsIn(folder: File): Map<String, File> =
        folder
            .listFiles()
            .orEmpty()
            .filter { it.isFile && it.name !in NOT_ATTACHMENTS }
            .associateBy { it.name }

    companion object {
        const val ASSET_ROOT = "card-sandbox"

        // The local message server sends these as the message's text, not as files
        val NOT_ATTACHMENTS = setOf("content.txt", "legacy.txt", "message.json")

        private const val CARD_WIDTH_DP = 320
        private const val WINDOW_HEIGHT_DP = 640

        fun <T> onMain(block: () -> T): T {
            var result: Result<T>? = null
            InstrumentationRegistry.getInstrumentation().runOnMainSync { result = runCatching(block) }
            return requireNotNull(result).getOrThrow()
        }

        /** Polls until [condition] holds: the page and the trap work on their own threads and timers. */
        fun await(
            what: String,
            timeoutMs: Long,
            condition: () -> Boolean,
        ) {
            val deadline = System.currentTimeMillis() + timeoutMs
            while (!condition()) {
                if (System.currentTimeMillis() > deadline) {
                    throw AssertionError("Timed out after $timeoutMs ms waiting for $what")
                }
                Thread.sleep(POLL_MS)
            }
        }

        private const val POLL_MS = 200L
    }
}

/** One card in the sandbox, and what it has done so far. */
class ShownCard(
    val messageId: String,
    val loader: PersonalIdMessageCardLoader,
    val webView: WebView,
) {
    val requests = CopyOnWriteArrayList<String>()
    val navigations = CopyOnWriteArrayList<String>()
    val dialogs = CopyOnWriteArrayList<String>()
    val permissionRequests = CopyOnWriteArrayList<String>()
    val windows = CopyOnWriteArrayList<String>()
    val console = CopyOnWriteArrayList<String>()
    val heights = CopyOnWriteArrayList<Int>()

    @Volatile
    var stopped = false

    /** The renderer went without a crash or a hang, as when the system kills it; a card loads again. */
    @Volatile
    var killed = false

    val callbacks =
        object : PersonalIdMessageCardSandbox.Callbacks {
            override fun onHeightReported(cssPixels: Int) {
                heights += cssPixels
            }

            override fun onStopped() {
                stopped = true
            }

            override fun onRendererKilled() {
                killed = true
            }
        }

    /** Runs [script] in the page and returns its result as JSON text ("null" when there is none). */
    fun evaluate(
        script: String,
        timeoutMs: Long = 5_000,
    ): String {
        val latch = CountDownLatch(1)
        var result: String? = null
        CardSandboxDevice.onMain {
            webView.evaluateJavascript(script) {
                result = it
                latch.countDown()
            }
        }
        if (!latch.await(timeoutMs, TimeUnit.MILLISECONDS)) {
            throw AssertionError("The page did not answer within $timeoutMs ms; renderer stopped: $stopped")
        }
        return result ?: "null"
    }

    /** Waits for a probe page to finish and returns its window.__probe. */
    fun awaitProbe(timeoutMs: Long = 30_000): JSONObject {
        var probe: JSONObject? = null
        try {
            CardSandboxDevice.await("the probe to finish", timeoutMs) {
                probe = readProbe()
                probe?.optBoolean("done") == true
            }
        } catch (e: AssertionError) {
            throw AssertionError("${e.message}. Page at ${currentUrl()}; requests $requests; navigations $navigations", e)
        }
        return requireNotNull(probe)
    }

    fun currentUrl(): String? = CardSandboxDevice.onMain { webView.url }

    private fun readProbe(): JSONObject? {
        // evaluateJavascript hands back the result as JSON, so a string comes back quoted
        val json = JSONTokener(evaluate("JSON.stringify(window.__probe || null)")).nextValue() as? String ?: return null
        return JSONTokener(json).nextValue() as? JSONObject
    }
}

/** Records any TCP connection or UDP packet to one port on localhost. Nothing a card does should reach it. */
class ConnectionTrap : Closeable {
    private val loopback = InetAddress.getByName("127.0.0.1")
    private val tcp = ServerSocket(0, BACKLOG, loopback)
    val port = tcp.localPort
    val address = "127.0.0.1:$port"
    val hits = CopyOnWriteArrayList<String>()

    // WebRTC would send STUN packets over UDP to the same port
    private val udp = runCatching { DatagramSocket(port, loopback) }.getOrNull()

    init {
        thread(isDaemon = true, name = "card-trap-tcp") {
            while (!tcp.isClosed) {
                try {
                    tcp.accept().use { socket ->
                        socket.soTimeout = READ_TIMEOUT_MS
                        val firstLine = runCatching { socket.getInputStream().bufferedReader().readLine() }.getOrNull()
                        hits += "TCP connection: ${firstLine ?: "(no request line)"}"
                    }
                } catch (e: IOException) {
                    // Closed
                }
            }
        }
        udp?.let { socket ->
            thread(isDaemon = true, name = "card-trap-udp") {
                val packet = DatagramPacket(ByteArray(PACKET_BYTES), PACKET_BYTES)
                while (!socket.isClosed) {
                    try {
                        socket.receive(packet)
                        hits += "UDP packet of ${packet.length} bytes"
                    } catch (e: IOException) {
                        // Closed
                    }
                }
            }
        }
    }

    override fun close() {
        tcp.close()
        udp?.close()
    }

    private companion object {
        const val BACKLOG = 50
        const val READ_TIMEOUT_MS = 500
        const val PACKET_BYTES = 2048
    }
}

/** Records each decision on its way to the sandbox's own WebViewClient, which makes it. */
private class RecordingClient(
    private val sandbox: WebViewClient,
    private val card: ShownCard,
) : WebViewClient() {
    override fun shouldInterceptRequest(
        view: WebView,
        request: WebResourceRequest,
    ): WebResourceResponse? {
        val response = sandbox.shouldInterceptRequest(view, request)
        card.requests += "${request.method} ${request.url} -> ${response?.statusCode ?: "network"}"
        return response
    }

    override fun shouldOverrideUrlLoading(
        view: WebView,
        request: WebResourceRequest,
    ): Boolean {
        val blocked = sandbox.shouldOverrideUrlLoading(view, request)
        card.navigations += "${request.url} -> ${if (blocked) "refused" else "allowed"}"
        return blocked
    }

    @Deprecated("Kept so every navigation is recorded")
    override fun shouldOverrideUrlLoading(
        view: WebView,
        url: String,
    ): Boolean {
        @Suppress("DEPRECATION")
        val blocked = sandbox.shouldOverrideUrlLoading(view, url)
        card.navigations += "$url -> ${if (blocked) "refused" else "allowed"}"
        return blocked
    }

    override fun onRenderProcessGone(
        view: WebView,
        detail: RenderProcessGoneDetail,
    ): Boolean = sandbox.onRenderProcessGone(view, detail)
}

/** Records each request from the page on its way to the sandbox's own WebChromeClient, which answers it. */
private class RecordingChromeClient(
    private val sandbox: WebChromeClient,
    private val card: ShownCard,
) : WebChromeClient() {
    override fun onJsAlert(
        view: WebView,
        url: String?,
        message: String?,
        result: JsResult,
    ): Boolean {
        card.dialogs += "alert: $message"
        return sandbox.onJsAlert(view, url, message, result)
    }

    override fun onJsConfirm(
        view: WebView,
        url: String?,
        message: String?,
        result: JsResult,
    ): Boolean {
        card.dialogs += "confirm: $message"
        return sandbox.onJsConfirm(view, url, message, result)
    }

    override fun onJsPrompt(
        view: WebView,
        url: String?,
        message: String?,
        defaultValue: String?,
        result: JsPromptResult,
    ): Boolean {
        card.dialogs += "prompt: $message"
        return sandbox.onJsPrompt(view, url, message, defaultValue, result)
    }

    override fun onJsBeforeUnload(
        view: WebView,
        url: String?,
        message: String?,
        result: JsResult,
    ): Boolean {
        card.dialogs += "beforeunload: $message"
        return sandbox.onJsBeforeUnload(view, url, message, result)
    }

    override fun onPermissionRequest(request: PermissionRequest) {
        card.permissionRequests += request.resources.joinToString()
        sandbox.onPermissionRequest(request)
    }

    override fun onGeolocationPermissionsShowPrompt(
        origin: String?,
        callback: GeolocationPermissions.Callback,
    ) {
        card.permissionRequests += "geolocation"
        sandbox.onGeolocationPermissionsShowPrompt(origin, callback)
    }

    override fun onShowFileChooser(
        webView: WebView,
        filePathCallback: ValueCallback<Array<Uri>>,
        fileChooserParams: FileChooserParams,
    ): Boolean {
        card.permissionRequests += "file chooser"
        return sandbox.onShowFileChooser(webView, filePathCallback, fileChooserParams)
    }

    override fun onCreateWindow(
        view: WebView,
        isDialog: Boolean,
        isUserGesture: Boolean,
        resultMsg: Message?,
    ): Boolean {
        card.windows += "new window (user gesture: $isUserGesture)"
        return sandbox.onCreateWindow(view, isDialog, isUserGesture, resultMsg)
    }

    override fun onShowCustomView(
        view: View?,
        callback: CustomViewCallback?,
    ) {
        card.windows += "full-screen view"
        sandbox.onShowCustomView(view, callback)
    }

    override fun onConsoleMessage(consoleMessage: ConsoleMessage): Boolean {
        card.console +=
            "${consoleMessage.messageLevel()}: ${consoleMessage.message()} (${consoleMessage.sourceId()}:${consoleMessage.lineNumber()})"
        return sandbox.onConsoleMessage(consoleMessage)
    }
}
