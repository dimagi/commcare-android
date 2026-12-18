package org.commcare.personalid

import android.content.Context
import android.os.SystemClock
import android.widget.Toast
import androidx.annotation.VisibleForTesting
import androidx.biometric.BiometricPrompt
import org.commcare.activities.CommCareActivity
import org.commcare.android.database.connect.models.PersonalIdSessionData
import org.commcare.android.security.AndroidKeyStore
import org.commcare.connect.ConnectActivityCompleteListener
import org.commcare.connect.PersonalIdSessionManager
import org.commcare.connect.database.ConnectUserDatabaseUtil
import org.commcare.dalvik.BuildConfig
import org.commcare.dalvik.R
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.utils.BiometricsHelper
import org.commcare.utils.EncryptionKeyProvider
import org.javarosa.core.services.Logger
import kotlin.time.Duration.Companion.minutes

private val SESSION_UNLOCK_THRESHOLD_MS = 10.minutes.inWholeMilliseconds
internal const val BIOMETRIC_INVALIDATION_KEY = "biometric-invalidation-key"

/** Middleware to manage Personal ID unlock prompts with session-based bypass logic. */
object PersonalIdUnlocker {
    /** The callback's error when the prompt closed without a decision, possibly by the system itself. */
    const val PROMPT_DISMISSED = "unlock_prompt_dismissed"

    private val promptDismissedErrors =
        setOf(
            BiometricPrompt.ERROR_USER_CANCELED,
            BiometricPrompt.ERROR_CANCELED,
        )

    @VisibleForTesting
    internal var lastUnlockTime: Long? = null

    /** Whether the user turned down unlocking since the app started, so startup should not prompt again. */
    @JvmStatic
    var isDeclinedForSession = false
        private set

    /**
     * Attempts a Personal ID biometric/PIN unlock, applying [policy] to decide
     * whether the prompt is actually shown. Always invokes [callback] with the result.
     *
     * [UnlockPolicy.ALWAYS] — always prompts (existing behaviour, no session bypass).
     * [UnlockPolicy.SESSION_WITH_TIME_THRESHOLD] — skips prompt if unlocked within
     *     the last 10 minutes; caller is responsible for first checking that the app
     *     is Personal ID managed before calling this.
     *
     * [source] says what led to the prompt, for analytics.
     */
    fun unlock(
        activity: CommCareActivity<*>,
        policy: UnlockPolicy,
        source: String,
        callback: ConnectActivityCompleteListener,
    ) {
        when (policy) {
            UnlockPolicy.ALWAYS -> {
                performUnlock(activity, source, callback)
            }

            UnlockPolicy.SESSION_WITH_TIME_THRESHOLD -> {
                if (requiresUnlockForSession()) {
                    performUnlock(activity, source, callback)
                } else {
                    callback.connectActivityComplete(true, null)
                }
            }
        }
    }

    fun unlock(
        activity: CommCareActivity<*>,
        policy: UnlockPolicy,
        callback: ConnectActivityCompleteListener,
    ) = unlock(activity, policy, AnalyticsParamValue.UNLOCK_SOURCE_OTHER, callback)

    private fun performUnlock(
        activity: CommCareActivity<*>,
        source: String,
        callback: ConnectActivityCompleteListener,
    ) {
        if (BuildConfig.IS_QA_AUTOMATION) {
            recordUnlock()
            callback.connectActivityComplete(true, null)
            return
        }

        logBiometricInvalidations(activity)
        val bioManager = BiometricsHelper.getBiometricManager(activity)
        val user = ConnectUserDatabaseUtil.getUser()

        val promptStartTime = SystemClock.elapsedRealtime()

        fun reportResult(failureReason: String?) =
            FirebaseAnalyticsUtil.reportPersonalIdUnlockResult(
                source,
                failureReason,
                SystemClock.elapsedRealtime() - promptStartTime,
            )

        val callbacks =
            object : BiometricPrompt.AuthenticationCallback() {
                override fun onAuthenticationError(
                    errorCode: Int,
                    errString: CharSequence,
                ) {
                    reportResult(getAnalyticsFailureReason(errorCode))
                    val error = if (errorCode in promptDismissedErrors) PROMPT_DISMISSED else null
                    callback.connectActivityComplete(false, error)
                    val fingerprintConfigured =
                        BiometricsHelper.isFingerprintConfigured(
                            activity,
                            bioManager,
                        )

                    getBiometricErrorStringRes(fingerprintConfigured, errorCode)?.let { messageRes ->
                        Toast
                            .makeText(
                                activity,
                                activity.getString(messageRes),
                                Toast.LENGTH_LONG,
                            ).show()
                    }
                }

                override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult) {
                    reportResult(null)
                    recordUnlock()
                    callback.connectActivityComplete(true, null)
                }

                // A recoverable failure (e.g. an unrecognized fingerprint). The system
                // prompt stays open for the user to retry.
                override fun onAuthenticationFailed() = Unit
            }

        when {
            BiometricsHelper.isFingerprintConfigured(activity, bioManager) -> {
                val allowOtherOptions =
                    BiometricsHelper.isPinConfigured(activity, bioManager) &&
                        PersonalIdSessionData.PIN == user.requiredLock
                BiometricsHelper.authenticateFingerprint(activity, bioManager, callbacks, allowOtherOptions)
            }

            BiometricsHelper.isPinConfigured(activity, bioManager) &&
                PersonalIdSessionData.PIN == user.requiredLock -> {
                BiometricsHelper.authenticatePin(activity, bioManager, callbacks)
            }

            else -> {
                reportResult(AnalyticsParamValue.UNLOCK_FAILURE_NO_UNLOCK_METHOD)
                callback.connectActivityComplete(false, null)
                Logger.exception(
                    "No unlock method available when trying to unlock PersonalId",
                    Exception("No unlock option"),
                )
                val messageRes =
                    if (BiometricsHelper.isPinConfigured(activity, bioManager)) {
                        R.string.personalid_configuration_process_biometric_unavailable_message
                    } else {
                        R.string.connect_unlock_unavailable
                    }
                Toast.makeText(activity, activity.getString(messageRes), Toast.LENGTH_LONG).show()
            }
        }
    }

    private fun recordUnlock() {
        lastUnlockTime = SystemClock.elapsedRealtime()
        isDeclinedForSession = false
        PersonalIdSessionManager.getInstance().userUnlockedPersonalId()
    }

    private fun getAnalyticsFailureReason(errorCode: Int): String =
        when (errorCode) {
            BiometricPrompt.ERROR_USER_CANCELED -> AnalyticsParamValue.UNLOCK_FAILURE_USER_CANCELED

            BiometricPrompt.ERROR_CANCELED -> AnalyticsParamValue.UNLOCK_FAILURE_SYSTEM_CANCELED

            BiometricPrompt.ERROR_NEGATIVE_BUTTON -> AnalyticsParamValue.UNLOCK_FAILURE_CANCEL_BUTTON

            BiometricPrompt.ERROR_LOCKOUT,
            BiometricPrompt.ERROR_LOCKOUT_PERMANENT,
            -> AnalyticsParamValue.UNLOCK_FAILURE_LOCKOUT

            BiometricPrompt.ERROR_TIMEOUT -> AnalyticsParamValue.UNLOCK_FAILURE_TIMEOUT

            else -> AnalyticsParamValue.UNLOCK_FAILURE_OTHER
        }

    private fun getBiometricErrorStringRes(
        fingerprintConfigured: Boolean,
        errorCode: Int,
    ): Int? {
        val plausibleLockoutErrors =
            setOf(
                BiometricPrompt.ERROR_NO_BIOMETRICS,
                BiometricPrompt.ERROR_HW_UNAVAILABLE,
            )

        return when {
            errorCode == BiometricPrompt.ERROR_NEGATIVE_BUTTON || errorCode in promptDismissedErrors -> null
            errorCode == BiometricPrompt.ERROR_LOCKOUT -> R.string.personalid_biometric_error_lockout
            errorCode == BiometricPrompt.ERROR_LOCKOUT_PERMANENT -> R.string.personalid_biometric_error_lockout_permanent
            errorCode == BiometricPrompt.ERROR_TIMEOUT -> R.string.personalid_biometric_error_timeout
            fingerprintConfigured && errorCode in plausibleLockoutErrors -> R.string.personalid_biometric_error_lockout
            !fingerprintConfigured -> R.string.personalid_configuration_process_biometric_unavailable_message
            else -> R.string.personalid_authentication_failed
        }
    }

    private fun logBiometricInvalidations(activity: Context) {
        if (!AndroidKeyStore.doesKeyExist(BIOMETRIC_INVALIDATION_KEY)) return
        val provider = EncryptionKeyProvider(activity, true, BIOMETRIC_INVALIDATION_KEY)
        if (!provider.isKeyValid) {
            FirebaseAnalyticsUtil.reportBiometricInvalidated()
            provider.deleteKey()
            provider.getKeyForEncryption()
        }
    }

    @VisibleForTesting
    internal fun requiresUnlockForSession(): Boolean {
        val last = lastUnlockTime ?: return true
        return SystemClock.elapsedRealtime() - last >= SESSION_UNLOCK_THRESHOLD_MS
    }

    /**
     * Resets session unlock state. Call on every app process start and on
     * Personal ID logout so stale unlock timestamps are never inherited.
     */
    fun resetSession() {
        lastUnlockTime = null
    }

    /** Forgets a declined unlock. Unlike [resetSession], not called when the app goes to the background. */
    @JvmStatic
    fun forgetDecline() {
        isDeclinedForSession = false
    }

    @JvmStatic
    fun declineForSession() {
        isDeclinedForSession = true
    }
}

enum class UnlockPolicy {
    /** Always prompts for biometric/PIN regardless of prior unlock in this session. */
    ALWAYS,

    /**
     * Skips the prompt if the user unlocked within [SESSION_UNLOCK_THRESHOLD_MS].
     * The caller must first verify the app is Personal ID managed before using this policy.
     */
    SESSION_WITH_TIME_THRESHOLD,
}
