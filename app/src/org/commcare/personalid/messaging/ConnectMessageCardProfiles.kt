package org.commcare.fragments.connectMessaging

import android.annotation.SuppressLint
import android.content.Context
import android.webkit.CookieManager
import android.webkit.WebStorage
import androidx.core.content.edit
import androidx.webkit.ProfileStore
import androidx.webkit.WebViewFeature
import java.util.UUID

/**
 * Card storage per login (invariants S12 and S13 in docs/connect/messaging-cards.md).
 *
 * Cards keep their cookies and storage in a WebView profile of their own, apart from the app's other
 * WebViews, and each login gets a fresh one, named "connect-message-cards-<random id>".
 *
 * WebView refuses to delete a profile once it has been loaded in the running process, and a loaded
 * profile stays loaded until the process ends (ProfileStore.deleteProfile; getProfile and
 * getOrCreateProfile both load one). So the profile in use at logout usually cannot be deleted then:
 * its Cache Storage in particular stays on disk until a new process deletes the whole profile, before
 * any card loads one. Logout leaves a sentinel for this, and the next app start does the deleting.
 */
class ConnectMessageCardProfiles(
    private val backend: Backend,
) {
    /** WebView's profile store, behind an interface so tests can stand in for it. */
    interface Backend {
        /** Whether this WebView supports profiles. Throws when there is no WebView provider. */
        fun isSupported(): Boolean

        fun profileNames(): List<String>

        /** Creates the profile if needed and loads it in this process. */
        fun load(name: String)

        /** Deletes the profile; false when it is loaded in this process, which WebView refuses. */
        fun deleteIfUnloaded(name: String): Boolean

        /** Clears a loaded profile's IndexedDB and cookies; Cache Storage has no such call. */
        fun clearLoaded(name: String)

        /**
         * For WebViews without profiles: clears IndexedDB, web storage and cookies for every WebView in
         * the app, not only cards. Nothing else in the app keeps state there today; a new WebView that
         * does must allow for it (see RendererSafeWebViewClient).
         */
        fun clearDefaultProfile()
    }

    /** Profiles left by earlier logins are deleted once per run, before the current one is first loaded. */
    @Volatile
    private var staleProfilesDeleted = false

    /**
     * The profile a new card WebView must be put in, now loaded, or null where WebView has no
     * profiles. The first time in each run it first deletes the profiles earlier logins left.
     */
    fun prepareForCard(context: Context): String? {
        markCardShown(context)
        if (!backend.isSupported()) {
            return null
        }
        val current = currentProfileName(context)
        deleteStaleProfilesOnce(context, current)
        backend.load(current)
        return current
    }

    /**
     * Logout. Does nothing, and does not touch WebView, unless a card was shown since the last logout.
     *
     * Cards from now on use a fresh, empty profile, even before the app restarts, and the old one is
     * deleted, which removes everything cards stored without touching the app's other WebViews. If a
     * card was shown in this run, the old profile is loaded and cannot be deleted until the process
     * restarts: its IndexedDB and cookies are cleared now, and a sentinel has the next app start
     * delete the rest.
     *
     * Where WebView has no profiles, cards share the default profile with every other WebView in the
     * app, so this clears IndexedDB, web storage and cookies for all of them (see
     * RendererSafeWebViewClient). Kept for now and measured; docs/connect/messaging-cards.md, decision 14.
     */
    fun retire(context: Context) {
        if (!wasCardShown(context)) {
            return
        }
        try {
            if (backend.isSupported()) {
                retireCurrentProfile(context)
            } else {
                // Cache Storage may survive this (accepted; see the doc's decisions)
                backend.clearDefaultProfile()
            }
            setCardShown(context, false)
        } catch (e: RuntimeException) {
            // No WebView provider on this device, so no card ever stored anything
        }
    }

    private fun retireCurrentProfile(context: Context) {
        val previous = currentProfileName(context)
        startNewProfile(context)
        // Delete before anything else touches the old profile: loading it would make deletion fail
        if (!backend.deleteIfUnloaded(previous)) {
            setCleanupPending(context, true)
            backend.clearLoaded(previous)
        }
    }

    /** Whether a logout left profiles that only a new process can delete. A preferences read. */
    fun isCleanupPending(context: Context): Boolean = preferences(context).getBoolean(CLEANUP_PENDING_KEY, false)

    /** App start, when cleanup is pending: deletes every card profile but the current one. Never throws. */
    fun deleteStaleProfiles(context: Context) {
        try {
            if (backend.isSupported()) {
                deleteStaleProfilesOnce(context, currentProfileName(context))
            } else {
                setCleanupPending(context, false)
            }
        } catch (e: RuntimeException) {
            // No WebView provider right now: the sentinel stays for the next start
        }
    }

    /**
     * In a new process no other card profile can be loaded yet, so each deletion succeeds. The sentinel
     * is cleared only when every old profile is gone.
     */
    private fun deleteStaleProfilesOnce(
        context: Context,
        current: String,
    ) {
        if (staleProfilesDeleted) {
            return
        }
        staleProfilesDeleted = true
        val deleted = staleCardProfiles(backend.profileNames(), current).map { backend.deleteIfUnloaded(it) }
        if (deleted.all { it }) {
            setCleanupPending(context, false)
        }
    }

    private fun currentProfileName(context: Context): String =
        preferences(context).getString(CURRENT_PROFILE_KEY, null) ?: startNewProfile(context)

    private fun startNewProfile(context: Context): String {
        val name = "$PROFILE_PREFIX-${UUID.randomUUID()}"
        preferences(context).edit { putString(CURRENT_PROFILE_KEY, name) }
        return name
    }

    private fun markCardShown(context: Context) {
        if (!wasCardShown(context)) {
            setCardShown(context, true)
        }
    }

    private fun wasCardShown(context: Context): Boolean = preferences(context).getBoolean(CARD_SHOWN_KEY, false)

    private fun setCardShown(
        context: Context,
        shown: Boolean,
    ) {
        preferences(context).edit { putBoolean(CARD_SHOWN_KEY, shown) }
    }

    private fun setCleanupPending(
        context: Context,
        pending: Boolean,
    ) {
        preferences(context).edit { putBoolean(CLEANUP_PENDING_KEY, pending) }
    }

    companion object {
        const val PROFILE_PREFIX = "connect-message-cards"

        /** Not the messaging preferences, which logout clears: the current profile's name must outlive logout. */
        const val PREFERENCES = "connect_message_cards"
        private const val CURRENT_PROFILE_KEY = "current_profile"

        /** Sentinel left by a logout that could not delete the old card profile. */
        private const val CLEANUP_PENDING_KEY = "cleanup_pending"

        /** Set when a card WebView is created; logout has nothing to clear without it. */
        private const val CARD_SHOWN_KEY = "card_shown_since_logout"

        /** The card profiles to delete: every one but the current, including the unnumbered name early builds used. */
        fun staleCardProfiles(
            profileNames: List<String>,
            current: String,
        ): List<String> = profileNames.filter { it.startsWith(PROFILE_PREFIX) && it != current }

        private fun preferences(context: Context) = context.applicationContext.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE)
    }
}

/** The real profile store. Every call needs MULTI_PROFILE, checked first by isSupported. */
@SuppressLint("RequiresFeature")
object WebViewCardProfileBackend : ConnectMessageCardProfiles.Backend {
    override fun isSupported(): Boolean = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE)

    override fun profileNames(): List<String> = ProfileStore.getInstance().allProfileNames

    override fun load(name: String) {
        ProfileStore.getInstance().getOrCreateProfile(name)
    }

    override fun deleteIfUnloaded(name: String): Boolean =
        try {
            ProfileStore.getInstance().deleteProfile(name)
            true
        } catch (e: IllegalStateException) {
            false
        }

    // Only called for a profile already loaded, so getProfile changes nothing
    override fun clearLoaded(name: String) {
        ProfileStore.getInstance().getProfile(name)?.let { profile ->
            profile.webStorage.deleteAllData()
            profile.cookieManager.removeAllCookies(null)
        }
    }

    override fun clearDefaultProfile() {
        WebStorage.getInstance().deleteAllData()
        CookieManager.getInstance().removeAllCookies(null)
    }
}
