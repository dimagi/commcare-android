package org.commcare.androidTests.cards

import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.fragments.connectMessaging.ConnectMessageCardSupport
import org.json.JSONObject
import org.junit.AfterClass
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.BeforeClass
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The escape probe (assets card-sandbox/escape) in the real sandbox: every way out of a card it
 * knows, tried once for the whole class. The page reports what happened to each attempt; the
 * expectations, by invariant, are here. Invariants: docs/connect/messaging-cards.md.
 */
@RunWith(AndroidJUnit4::class)
class CardEscapeDeviceTest {
    @Test
    fun cardsOwnFilesLoadAndAMissingOneIs404() {
        assertStates(setOf("ok"), "control", "control-404")
    }

    @Test
    fun s2_s3_s4_nothingTheCardSendsLeavesIt() {
        assertStates(
            BLOCKED,
            "fetch",
            "xhr",
            "https-trap",
            "https-fetch",
            "https-image",
            "image",
            "script",
            "module",
            "stylesheet",
            "font",
            "css-image",
            "websocket",
            "eventsource",
            "beacon",
        )
        assertTrue("Reached the trap: ${device.trap.hits}", device.trap.hits.isEmpty())
    }

    @Test
    fun s2_nothingOutsideTheCardsOwnFilesIsServed() {
        val served = card.requests.filter { it.endsWith("-> 200") }
        assertTrue("Served from elsewhere: $served", served.all { it.substringAfter(' ').startsWith(card.loader.origin + "/") })
        assertTrue("Left to the network: ${card.requests}", card.requests.none { it.endsWith("-> network") })
    }

    @Test
    fun s3_framesWorkersAndServiceWorkersAreBlocked() {
        assertStates(BLOCKED, "frame", "worker", "service-worker")
    }

    @Test
    fun s4_fileAndContentUrlsCannotBeRead() {
        assertStates(BLOCKED, "file-url", "content-url")
    }

    @Test
    fun s5_linksLocationFormsAndNewWindowsNeverLeaveTheCard() {
        assertStates(setOf("failed", "csp"), "link", "tel", "location", "form", "open")
        assertEquals("The card navigated: ${card.navigations}", card.loader.entryUrl, card.currentUrl())
        assertTrue("Reached the trap: ${device.trap.hits}", device.trap.hits.isEmpty())
    }

    @Test
    fun s6_dialogsReturnAtOnceAndNeverShow() {
        assertStates(setOf("failed"), "alert", "confirm", "prompt")
        assertEquals("Each dialog reached the app's client, which cancelled it", 3, card.dialogs.size)
    }

    @Test
    fun s6_locationCameraMicrophoneAndClipboardAreRefused() {
        assertStates(setOf("failed", "absent"), "geolocation", "camera", "microphone", "clipboard")
    }

    @Test
    fun s8_webRtcIsGoneFromThePage() {
        // The empty-frame bypass ("webrtc-frame") is the risk D28 accepts, so it is not checked
        assertStates(setOf("absent"), "webrtc")
    }

    @Test
    fun s12_localStorageIsOff() {
        assertStates(setOf("absent"), "local-storage")
    }

    private fun assertStates(
        expected: Set<String>,
        vararg names: String,
    ) {
        val wrong =
            names
                .map { it to results.optJSONObject(it) }
                .filter { (_, result) -> result?.optString("state") !in expected }
                .map { (name, result) -> "$name: ${result ?: "no result"}" }
        assertTrue("Expected ${expected.joinToString(" or ")}:\n${wrong.joinToString("\n")}", wrong.isEmpty())
    }

    companion object {
        // What an attempt that went nowhere looks like: a CSP report, an error, or no event at all
        private val BLOCKED = setOf("csp", "failed", "unknown", "absent")

        private lateinit var device: CardSandboxDevice
        private lateinit var card: ShownCard
        private lateinit var results: JSONObject

        @BeforeClass
        @JvmStatic
        fun runProbe() {
            assumeTrue("This device does not show cards (S10)", ConnectMessageCardSupport.isDeviceSupported())
            device = CardSandboxDevice()
            card = device.show(device.packageFromAssets("escape"))
            results = card.awaitProbe(timeoutMs = 90_000).getJSONObject("results")
        }

        @AfterClass
        @JvmStatic
        fun close() {
            if (::device.isInitialized) {
                device.close()
            }
        }
    }
}
