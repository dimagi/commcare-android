package org.commcare.personalid.messaging

import android.app.Activity
import android.os.Looper
import android.view.ContextThemeWrapper
import android.view.View
import android.widget.FrameLayout
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.dalvik.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.io.File
import java.time.Duration
import java.util.UUID
import kotlin.math.roundToInt

/** A card in its view, with the WebView real but the page never loaded (see CardSandboxRule). */
@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdMessageCardViewTest {
    @get:Rule
    val sandbox = CardSandboxRule()

    private val activity = Robolectric.buildActivity(Activity::class.java).setup().get()
    private val card = PersonalIdMessageCardView(ContextThemeWrapper(activity, R.style.ConnectTheme))
    private val messageId = UUID.randomUUID().toString()
    private val files = mapOf("index.html" to File(activity.cacheDir, "card-view-index").apply { writeText("<p>card</p>") })
    private val events = mutableListOf<String>()
    private val listener =
        object : PersonalIdMessageCardView.Listener {
            override fun onCardStopped(messageId: String) {
                events += "stopped $messageId"
            }

            override fun onCardOpenRequested(messageId: String) {
                events += "open $messageId"
            }
        }

    @Before
    fun attach() {
        // Height changes are applied on the next frame, which only an attached view gets
        activity.setContentView(FrameLayout(activity).apply { addView(card, FrameLayout.LayoutParams(WIDTH_PX, 1)) })
    }

    @Test
    fun `S1 S2 a card is set up as a sandbox and loaded at its own origin`() {
        showInline()

        val started = sandbox.started.single()
        assertEquals("https://$messageId.invalid", started.loader.origin)
        assertTrue(started.webView is PersonalIdMessageCardWebView)
        assertTrue(shadowOf(started.webView).webViewClient is PersonalIdMessageCardSandbox.CardClient)
    }

    @Test
    fun `S14 a burst of height reports is laid out once, at the last height`() {
        val callbacks = showInline()
        val before = card.inlineHeightPx

        for (height in 100..300) {
            callbacks.onHeightReported(height)
        }

        assertEquals("Nothing changes before the next frame", before, card.inlineHeightPx)
        nextFrame()
        assertEquals(dp(300), card.inlineHeightPx)
        assertEquals(dp(300), webView().layoutParams.height)
    }

    @Test
    fun `S14 heights are kept between the minimum and the maximum, and negative ones ignored`() {
        val callbacks = showInline()

        callbacks.onHeightReported(10)
        nextFrame()
        assertEquals(dp(48), card.inlineHeightPx)

        callbacks.onHeightReported(-20)
        nextFrame()
        assertEquals(dp(48), card.inlineHeightPx)

        callbacks.onHeightReported(5000)
        nextFrame()
        assertEquals(dp(4000), webView().layoutParams.height)
    }

    @Test
    fun `S14 a page taller than the maximum is cut off at the cap, with Open`() {
        val callbacks = showInline(maxInlineHeightPx = dp(200))

        callbacks.onHeightReported(4400)
        nextFrame()

        assertEquals(dp(200), card.inlineHeightPx)
        assertEquals(View.VISIBLE, card.findViewById<View>(R.id.tvOpen).visibility)
    }

    @Test
    fun `S15 a new message gets a new WebView and the old one is destroyed`() {
        showInline()
        val first = webView()

        card.showInline(UUID.randomUUID().toString(), files, WIDTH_PX, MAX_INLINE_PX, listener)

        assertNotSame(first, webView())
        assertTrue(shadowOf(first).wasDestroyCalled())
        assertNull(first.parent)
    }

    @Test
    fun `S15 destroying the card destroys its WebView`() {
        showInline()
        val webView = webView()

        card.destroy()

        assertTrue(shadowOf(webView).wasDestroyCalled())
        assertNull(webView.parent)
        assertFalse(card.isShowing(messageId))
    }

    @Test
    fun `S16 a card pauses and resumes its WebView`() {
        showInline()

        card.setActive(false)
        assertTrue(shadowOf(webView()).wasOnPauseCalled())

        card.setActive(true)
        assertTrue(shadowOf(webView()).wasOnResumeCalled())
    }

    @Test
    fun `S11 a dead renderer marks the card stopped, destroys its WebView and tells the chat`() {
        val callbacks = showInline()
        val webView = webView()

        callbacks.onStopped()

        assertTrue(PersonalIdMessageCardSupport.hasStopped(messageId))
        assertTrue(shadowOf(webView).wasDestroyCalled())
        assertEquals(listOf("stopped $messageId"), events)
    }

    @Test
    fun `S11 a card whose renderer the system killed loads again, without being marked stopped`() {
        val callbacks = showInline()
        val first = webView()

        callbacks.onRendererKilled()

        assertTrue(shadowOf(first).wasDestroyCalled())
        assertEquals(2, sandbox.started.size)
        assertTrue(card.isShowing(messageId))
        assertFalse(PersonalIdMessageCardSupport.hasStopped(messageId))
        assertEquals(emptyList<String>(), events)
    }

    @Test
    fun `S11 a paused card whose renderer the system killed waits until it is active to load again`() {
        val callbacks = showInline()
        card.setActive(false)

        callbacks.onRendererKilled()
        assertEquals("No renderer restarts while paused", 1, sandbox.started.size)

        card.setActive(true)
        assertEquals(2, sandbox.started.size)
        assertTrue(card.isShowing(messageId))
    }

    @Test
    fun `a page taller than the cap is cut off, with Open asking for the full-screen view`() {
        val callbacks = showInline(maxInlineHeightPx = dp(200))

        callbacks.onHeightReported(500)
        nextFrame()

        assertEquals(dp(200), card.inlineHeightPx)
        assertEquals(View.VISIBLE, card.findViewById<View>(R.id.vFade).visibility)
        val open = card.findViewById<View>(R.id.tvOpen)
        assertEquals(View.VISIBLE, open.visibility)
        open.performClick()
        assertEquals(listOf("open $messageId"), events)
    }

    @Test
    fun `a kept card takes a new cap`() {
        val callbacks = showInline()
        callbacks.onHeightReported(500)
        nextFrame()

        card.setMaxInlineHeight(dp(150))

        assertEquals(dp(150), card.inlineHeightPx)
    }

    private fun showInline(maxInlineHeightPx: Int = MAX_INLINE_PX): PersonalIdMessageCardSandbox.Callbacks {
        assertTrue(card.showInline(messageId, files, WIDTH_PX, maxInlineHeightPx, listener))
        return sandbox.started.last().callbacks
    }

    private fun webView() = sandbox.started.last().webView

    private fun nextFrame() {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(FRAME_MS))
    }

    private fun dp(value: Int) = (value * activity.resources.displayMetrics.density).roundToInt()

    private companion object {
        const val WIDTH_PX = 600
        const val MAX_INLINE_PX = 4000
        const val FRAME_MS = 50L
    }
}
