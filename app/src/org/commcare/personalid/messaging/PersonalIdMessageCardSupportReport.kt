package org.commcare.personalid.messaging

import android.annotation.SuppressLint
import android.content.Context
import android.os.Handler
import android.os.Looper
import androidx.annotation.VisibleForTesting
import androidx.core.content.edit
import androidx.webkit.WebViewCompat
import androidx.webkit.WebViewFeature
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.session.PersonalIdSessionManager

/**
 * Reports once per device, for PersonalID users, whether its WebView supports profiles and can show
 * message cards. The numbers decide whether cards can require profiles, which would remove the
 * app-wide storage clearing on WebViews without them (decision 14 in docs/connect/messaging-cards.md).
 */
object PersonalIdMessageCardSupportReport {
    data class DeviceSupport(
        val multiProfile: Boolean,
        val cardsSupported: Boolean,
        val webViewProvider: String,
        val webViewMajorVersion: String,
    )

    private const val REPORTED_KEY = "device_support_reported"

    /**
     * For Application.onCreate. Once reported, a preferences read; until then the check is posted to
     * run after startup, as it loads WebView. Never throws.
     */
    @JvmStatic
    fun reportOnce(context: Context) {
        try {
            val appContext = context.applicationContext
            if (isReported(appContext)) {
                return
            }
            Handler(Looper.getMainLooper()).post {
                reportIfDue(
                    appContext,
                    isPersonalIdUser = { PersonalIdSessionManager.getInstance().isloggedIn() },
                    probe = ::probeDevice,
                    report = { support ->
                        FirebaseAnalyticsUtil.reportMessageCardDeviceSupport(
                            support.multiProfile,
                            support.cardsSupported,
                            support.webViewProvider,
                            support.webViewMajorVersion,
                        )
                    },
                )
            }
        } catch (e: RuntimeException) {
            // Reporting must never affect app startup
        }
    }

    @VisibleForTesting
    fun reportIfDue(
        context: Context,
        isPersonalIdUser: () -> Boolean,
        probe: (Context) -> DeviceSupport,
        report: (DeviceSupport) -> Unit,
    ) {
        try {
            if (isReported(context) || !isPersonalIdUser()) {
                return
            }
            report(probe(context))
            preferences(context).edit { putBoolean(REPORTED_KEY, true) }
        } catch (e: RuntimeException) {
            // No WebView provider right now, or PersonalID unreadable: tried again at the next start
        }
    }

    @SuppressLint("RequiresFeature")
    private fun probeDevice(context: Context): DeviceSupport {
        val webView = WebViewCompat.getCurrentWebViewPackage(context)
        return DeviceSupport(
            multiProfile = WebViewFeature.isFeatureSupported(WebViewFeature.MULTI_PROFILE),
            cardsSupported = PersonalIdMessageCardSupport.isDeviceSupported(),
            webViewProvider = webView?.packageName ?: "none",
            webViewMajorVersion = webView?.versionName?.substringBefore('.') ?: "none",
        )
    }

    private fun isReported(context: Context): Boolean = preferences(context).getBoolean(REPORTED_KEY, false)

    // The cards' own preferences, which logout does not clear: this is once per device, not per login
    private fun preferences(context: Context) =
        context.applicationContext.getSharedPreferences(PersonalIdMessageCardProfiles.PREFERENCES, Context.MODE_PRIVATE)
}
