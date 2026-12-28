package org.commcare.personalid.messaging

import android.webkit.WebView
import org.junit.rules.ExternalResource

/**
 * Stands in for the parts of the card sandbox Robolectric cannot run: WebView's profile store, the
 * androidx.webkit calls that start the page, and the device check. Everything else (settings,
 * clients, loader, views) runs for real. Cards started while the rule is active are in [started].
 */
class CardSandboxRule(
    private val deviceSupported: Boolean = true,
) : ExternalResource() {
    class StartedCard(
        val webView: WebView,
        val loader: PersonalIdMessageCardLoader,
        val callbacks: PersonalIdMessageCardSandbox.Callbacks,
    )

    val started = mutableListOf<StartedCard>()
    val profileBackend = FakeCardProfileBackend(supported = false)

    private lateinit var savedProfiles: PersonalIdMessageCardProfiles
    private lateinit var savedStartPage: (WebView, PersonalIdMessageCardLoader, PersonalIdMessageCardSandbox.Callbacks) -> Unit
    private var savedDeviceSupported: Boolean? = null

    override fun before() {
        savedProfiles = PersonalIdMessageCardSandbox.profiles
        savedStartPage = PersonalIdMessageCardSandbox.startPage
        savedDeviceSupported = PersonalIdMessageCardSupport.deviceSupported
        PersonalIdMessageCardSandbox.profiles = PersonalIdMessageCardProfiles(profileBackend)
        PersonalIdMessageCardSandbox.startPage = { webView, loader, callbacks -> started += StartedCard(webView, loader, callbacks) }
        PersonalIdMessageCardSupport.deviceSupported = deviceSupported
    }

    override fun after() {
        PersonalIdMessageCardSandbox.profiles = savedProfiles
        PersonalIdMessageCardSandbox.startPage = savedStartPage
        PersonalIdMessageCardSupport.deviceSupported = savedDeviceSupported
    }
}

/**
 * Stands in for WebView's profile store, with its one rule that matters: a profile loaded in this
 * process cannot be deleted until the process ends ([restartProcess]).
 */
class FakeCardProfileBackend(
    var supported: Boolean = true,
) : PersonalIdMessageCardProfiles.Backend {
    val profiles = linkedSetOf<String>()
    val loaded = mutableSetOf<String>()

    /** Every call that reached the store, in order, as "<call> <profile>". */
    val calls = mutableListOf<String>()

    /** Makes every call throw, as WebView does with no provider installed. */
    var providerMissing = false

    fun restartProcess() {
        loaded.clear()
        calls.clear()
    }

    override fun isSupported(): Boolean {
        record("isSupported")
        return supported
    }

    override fun profileNames(): List<String> {
        record("profileNames")
        return profiles.toList()
    }

    override fun load(name: String) {
        record("load $name")
        profiles += name
        loaded += name
    }

    override fun deleteIfUnloaded(name: String): Boolean {
        record("delete $name")
        if (name in loaded) {
            return false
        }
        profiles -= name
        return true
    }

    override fun clearLoaded(name: String) {
        record("clearLoaded $name")
        check(name in loaded) { "clearLoaded on a profile that is not loaded would load it" }
    }

    override fun clearDefaultProfile() {
        record("clearDefault")
    }

    private fun record(call: String) {
        calls += call
        if (providerMissing) {
            throw IllegalStateException("No WebView provider")
        }
    }
}
