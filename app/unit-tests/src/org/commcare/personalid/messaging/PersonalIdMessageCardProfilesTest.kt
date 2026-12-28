package org.commcare.personalid.messaging

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdMessageCardProfilesTest {
    @get:Rule
    val sandbox = CardSandboxRule()

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val backend = FakeCardProfileBackend(supported = true)
    private var profiles = PersonalIdMessageCardProfiles(backend)

    @Before
    fun clearPreferences() {
        context
            .getSharedPreferences(PersonalIdMessageCardProfiles.PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `S12 a card gets a profile of its own, named for cards and loaded`() {
        val profile = profiles.prepareForCard(context)!!

        assertTrue(profile.startsWith("connect-message-cards-"))
        assertTrue(profile in backend.loaded)
        assertEquals(profile, profiles.prepareForCard(context))
    }

    @Test
    fun `S12 where WebView has no profiles, cards use the default one`() {
        backend.supported = false

        assertNull(profiles.prepareForCard(context))
        assertTrue(backend.profiles.isEmpty())
    }

    @Test
    fun `S12 after logout cards use a new profile, even before the app restarts`() {
        val before = profiles.prepareForCard(context)

        profiles.retire(context)

        assertNotEquals(before, profiles.prepareForCard(context))
    }

    @Test
    fun `S13 logout deletes the old profile when no card loaded it`() {
        val old = profiles.prepareForCard(context)!!
        backend.restartProcess()
        profiles = PersonalIdMessageCardProfiles(backend)

        profiles.retire(context)

        assertFalse(old in backend.profiles)
        assertFalse(profiles.isCleanupPending(context))
    }

    @Test
    fun `S13 logout tries to delete a loaded profile before touching it, then clears what it can and leaves the sentinel`() {
        val old = profiles.prepareForCard(context)!!
        backend.calls.clear()

        profiles.retire(context)

        assertEquals(listOf("isSupported", "delete $old", "clearLoaded $old"), backend.calls)
        assertTrue(old in backend.profiles)
        assertTrue(profiles.isCleanupPending(context))
    }

    @Test
    fun `S13 the next app start deletes the old profile and clears the sentinel`() {
        val old = profiles.prepareForCard(context)!!
        profiles.retire(context)
        backend.restartProcess()
        profiles = PersonalIdMessageCardProfiles(backend)

        profiles.deleteStaleProfiles(context)

        assertFalse(old in backend.profiles)
        assertFalse(profiles.isCleanupPending(context))
    }

    @Test
    fun `S13 app start goes through the sandbox only when the sentinel is set`() {
        PersonalIdMessageCardSandbox.profiles = profiles
        val old = profiles.prepareForCard(context)!!
        backend.calls.clear()

        PersonalIdMessageCardSandbox.deleteStaleProfilesIfPending(context)
        ShadowLooper.idleMainLooper()

        assertEquals("No sentinel: WebView must not be touched at startup", emptyList<String>(), backend.calls)

        // A card loaded the profile in this run, so logout leaves the sentinel
        profiles.retire(context)
        backend.restartProcess()
        PersonalIdMessageCardSandbox.profiles = PersonalIdMessageCardProfiles(backend)

        PersonalIdMessageCardSandbox.deleteStaleProfilesIfPending(context)
        ShadowLooper.idleMainLooper()

        assertFalse(old in backend.profiles)
        assertFalse(profiles.isCleanupPending(context))
    }

    @Test
    fun `S13 the sentinel stays until every old profile is deleted`() {
        val old = profiles.prepareForCard(context)!!
        profiles.retire(context)
        // A new run in which something loaded the old profile before cleanup
        backend.restartProcess()
        backend.load(old)
        profiles = PersonalIdMessageCardProfiles(backend)

        profiles.deleteStaleProfiles(context)

        assertTrue(profiles.isCleanupPending(context))
    }

    @Test
    fun `S13 the first card of a run deletes old profiles if startup did not`() {
        val old = profiles.prepareForCard(context)!!
        profiles.retire(context)
        backend.restartProcess()
        profiles = PersonalIdMessageCardProfiles(backend)

        val current = profiles.prepareForCard(context)!!

        assertEquals(listOf(current), backend.profiles.toList())
        assertFalse(old in backend.profiles)
        assertFalse(profiles.isCleanupPending(context))
    }

    @Test
    fun `S13 old profiles are looked for once per run`() {
        profiles.prepareForCard(context)
        profiles.prepareForCard(context)

        assertEquals(1, backend.calls.count { it == "profileNames" })
    }

    @Test
    fun `S13 cleanup never throws without a WebView provider, and the sentinel stays`() {
        profiles.prepareForCard(context)
        profiles.retire(context)
        backend.restartProcess()
        backend.providerMissing = true
        profiles = PersonalIdMessageCardProfiles(backend)

        profiles.deleteStaleProfiles(context)
        profiles.retire(context)

        assertTrue(profiles.isCleanupPending(context))
    }

    @Test
    fun `S13 a WebView that has lost profile support stops asking for cleanup`() {
        profiles.prepareForCard(context)
        profiles.retire(context)
        backend.supported = false

        profiles.deleteStaleProfiles(context)

        assertFalse(profiles.isCleanupPending(context))
    }

    @Test
    fun `S13 without profiles, logout after a card clears the default profile`() {
        backend.supported = false
        assertNull(profiles.prepareForCard(context))
        backend.calls.clear()

        profiles.retire(context)

        assertEquals(listOf("isSupported", "clearDefault"), backend.calls)
    }

    @Test
    fun `S13 logout with no card shown since the last one leaves WebView alone`() {
        backend.supported = false

        profiles.retire(context)

        assertEquals("No card, so nothing to clear: WebView must not be touched", emptyList<String>(), backend.calls)
    }

    @Test
    fun `S13 only the first logout after a card clears anything`() {
        val current = profiles.prepareForCard(context)
        profiles.retire(context)
        backend.calls.clear()

        profiles.retire(context)

        assertEquals(emptyList<String>(), backend.calls)
        assertNotEquals(current, profiles.prepareForCard(context))
    }

    @Test
    fun `stale card profiles are every card profile but the current one`() {
        val current = "connect-message-cards-2b6f0c1a-0000-4000-8000-000000000002"
        val names =
            listOf(
                "Default",
                "connect-message-cards",
                "connect-message-cards-9e1d4f7b-0000-4000-8000-000000000001",
                current,
                "some-other-feature",
            )

        assertEquals(
            listOf("connect-message-cards", "connect-message-cards-9e1d4f7b-0000-4000-8000-000000000001"),
            PersonalIdMessageCardProfiles.staleCardProfiles(names, current),
        )
    }

    @Test
    fun `with only the current profile there is nothing to delete`() {
        val current = "connect-message-cards-2b6f0c1a-0000-4000-8000-000000000002"

        assertEquals(emptyList<String>(), PersonalIdMessageCardProfiles.staleCardProfiles(listOf("Default", current), current))
    }
}
