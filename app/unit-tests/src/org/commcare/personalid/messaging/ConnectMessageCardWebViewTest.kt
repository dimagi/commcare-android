package org.commcare.fragments.connectMessaging

import android.content.Context
import android.os.Build
import android.view.DragEvent
import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.FrameLayout
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.util.ReflectionHelpers

// Cards only exist on Android 8 and later (S10)
@Config(application = CommCareTestApplication::class, sdk = [Build.VERSION_CODES.Q])
@RunWith(AndroidJUnit4::class)
class ConnectMessageCardWebViewTest {
    @get:Rule
    val sandbox = CardSandboxRule()

    // In a parent, as on screen
    private val webView by lazy {
        val context = ApplicationProvider.getApplicationContext<Context>()
        ConnectMessageCardWebView(context).also { FrameLayout(context).addView(it) }
    }

    @Test
    fun `S9 a card WebView offers no way to type into the page`() {
        assertNull(webView.onCreateInputConnection(EditorInfo()))
        assertFalse(webView.onCheckIsTextEditor())
        assertFalse(webView.isFocusable)
        assertFalse(webView.isFocusableInTouchMode)
    }

    @Test
    fun `S9 long press, with its selection and paste menu, is swallowed`() {
        assertFalse(webView.isHapticFeedbackEnabled)
        assertTrue(shadowOf(webView).onLongClickListener!!.onLongClick(webView))
    }

    @Test
    fun `S9 dropped text is swallowed`() {
        val dragStarted = ReflectionHelpers.callStaticMethod<DragEvent>(DragEvent::class.java, "obtain")
        ReflectionHelpers.setField(dragStarted, "mAction", DragEvent.ACTION_DRAG_STARTED)

        assertTrue("A view that accepts the drag start is offered the drop", webView.dispatchDragEvent(dragStarted))
    }

    @Test
    fun `S9 autofill never offers saved text to a card`() {
        assertEquals(View.IMPORTANT_FOR_AUTOFILL_NO_EXCLUDE_DESCENDANTS, webView.importantForAutofill)
    }

    @Test
    fun `S12 a card WebView goes to the card profiles as it is created`() {
        webView

        assertEquals("isSupported", sandbox.profileBackend.calls.first())
    }
}
