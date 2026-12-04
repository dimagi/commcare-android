package org.commcare.androidTests.cards

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.webkit.WebViewFeature
import org.commcare.fragments.connectMessaging.ConnectMessageCardSupport
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.UUID

/**
 * The storage probe (assets card-sandbox/storage): each card reads what is in its cookies, IndexedDB
 * and Cache Storage, then leaves its own mark. Note that this logs the device's cards out, as PersonalID
 * logout would: cards shown in the app afterwards start with empty storage.
 */
@RunWith(AndroidJUnit4::class)
class CardStorageDeviceTest {
    @Before
    fun requireCards() {
        assumeTrue("This device does not show cards (S10)", ConnectMessageCardSupport.isDeviceSupported())
    }

    @Test
    fun s1_s12_aCardsStorageIsItsOwnAndLogoutEmptiesIt() {
        CardSandboxDevice().use { device ->
            val files = device.packageFromAssets("storage")
            val card = UUID.randomUUID().toString()
            val mark = "$card.invalid"

            val first = device.show(files, card).awaitProbe()
            assertFalse("S1: a cookie on the parent domain must be refused", first.getString("cookiesAfter").contains("shared_mark"))

            // The control: the same card, shown again, finds its mark everywhere, so the checks below could see one
            val again = device.show(files, card).awaitProbe()
            assertTrue(again.toString(), again.getString("cookiesBefore").contains("card_mark=$mark"))
            assertTrue(again.toString(), again.getJSONArray("indexedDbBefore").toString().contains(mark))
            assertEquals(again.toString(), mark, again.getString("cacheBefore"))

            val other = device.show(files, UUID.randomUUID().toString()).awaitProbe()
            assertFalse("S1: another card saw this one's storage: $other", other.toString().contains(mark))

            device.logOutCards()
            val afterLogout = device.show(files, card).awaitProbe()
            assertNothingOf(mark, afterLogout, includingCache = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE))
        }
    }

    // Without WebView profiles, logout cannot reach Cache Storage (an accepted gap, decision 12)
    private fun assertNothingOf(
        mark: String,
        probe: JSONObject,
        includingCache: Boolean,
    ) {
        assertFalse("S12: cookies survived logout: $probe", probe.getString("cookiesBefore").contains(mark))
        assertFalse("S12: IndexedDB survived logout: $probe", probe.getJSONArray("indexedDbBefore").toString().contains(mark))
        if (includingCache) {
            assertEquals("S12: Cache Storage survived logout: $probe", "", probe.getString("cacheBefore"))
        }
    }
}
