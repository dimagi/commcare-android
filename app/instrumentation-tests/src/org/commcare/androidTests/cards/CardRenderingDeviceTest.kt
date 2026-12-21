package org.commcare.androidTests.cards

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.commcare.fragments.connectMessaging.ConnectMessageCardSandbox
import org.commcare.fragments.connectMessaging.ConnectMessageCardSupport
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Cards that should work: the height channel, the card profile, a real card, and surviving a dead renderer. */
@RunWith(AndroidJUnit4::class)
class CardRenderingDeviceTest {
    private lateinit var device: CardSandboxDevice

    @Before
    fun setUp() {
        assumeTrue("This device does not show cards (S10)", ConnectMessageCardSupport.isDeviceSupported())
        device = CardSandboxDevice()
    }

    @After
    fun tearDown() {
        if (::device.isInitialized) {
            device.close()
        }
    }

    @Test
    fun s7_s14_thePagesHeightReachesTheAppThroughTheHeightChannel() {
        val card = device.show(device.packageFromAssets("height"))

        CardSandboxDevice.await("a height report of 300", TIMEOUT_MS) { 300 in card.heights }
    }

    @Test
    fun s12_aCardRunsInTheCardProfileNotTheDefaultOne() {
        assumeTrue(WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
        val card = device.show(device.packageFromAssets("height"))

        val profile = CardSandboxDevice.onMain { WebViewCompat.getProfile(card.webView).name }

        assertTrue(profile, profile.startsWith("connect-message-cards-"))
    }

    @Test
    fun aWellFormedCardLoadsItsDataAndDraws() {
        val card = device.show(device.packageFromAssets("growth-chart"))

        CardSandboxDevice.await("the chart's points", TIMEOUT_MS) {
            card.evaluate("document.querySelectorAll('circle.point').length").toIntOrNull()?.let { it > 0 } == true
        }
        assertTrue(card.requests.toString(), card.requests.any { it.contains("/data.json -> 200") })
        assertTrue("Asked for files it does not have: ${card.requests}", card.requests.none { it.endsWith("-> 404") })
        CardSandboxDevice.await("a height report", TIMEOUT_MS) { card.heights.isNotEmpty() }
    }

    @Test
    fun s11_aRendererEndedForAHangStopsTheCardAndTheNextCardStillLoads() {
        val card = showWithEndableRenderer()

        CardSandboxDevice.onMain {
            ConnectMessageCardSandbox.recordRendererEndedForHang()
            requireNotNull(WebViewCompat.getWebViewRenderProcess(card.webView)).terminate()
        }

        CardSandboxDevice.await("the card to be told its renderer stopped", TIMEOUT_MS) { card.stopped }
        assertFalse(card.killed)
        device.show(device.packageFromAssets("height")).awaitProbe()
    }

    // Ending the renderer from outside, without recording a hang, is how a system kill looks to the card
    @Test
    fun s11_aRendererEndedWithoutACrashOrHangReloadsTheCardInsteadOfStoppingIt() {
        val card = showWithEndableRenderer()

        CardSandboxDevice.onMain { requireNotNull(WebViewCompat.getWebViewRenderProcess(card.webView)).terminate() }

        CardSandboxDevice.await("the card to be told its renderer was killed", TIMEOUT_MS) { card.killed }
        assertFalse(card.stopped)
    }

    private fun showWithEndableRenderer(): ShownCard {
        assumeTrue(WebViewFeature.isFeatureSupported(WebViewFeature.GET_WEB_VIEW_RENDERER))
        assumeTrue(WebViewFeature.isFeatureSupported(WebViewFeature.WEB_VIEW_RENDERER_TERMINATE))
        return device.show(device.packageFromAssets("height")).also { it.awaitProbe() }
    }

    private companion object {
        const val TIMEOUT_MS = 20_000L
    }
}
