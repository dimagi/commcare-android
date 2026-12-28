package org.commcare.personalid.core.auth

import android.content.Context
import androidx.biometric.BiometricManager
import org.commcare.android.security.AndroidKeyStore
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.utils.BiometricsHelper
import org.commcare.utils.EncryptionKeyProvider
import org.javarosa.core.services.Logger
import java.security.UnrecoverableKeyException

internal const val BIOMETRIC_INVALIDATION_KEY = "biometric-invalidation-key"

/**
 * Keystore key that Android invalidates when the enrolled fingerprints change, kept only to report
 * those changes and the key becoming unreadable. Its failures are logged, never thrown, so they
 * can't block sign-up or unlock.
 */
object BiometricInvalidationKey {
    /** Generates the key if a fingerprint is configured and there is no readable key yet. */
    fun generateIfNeeded(
        context: Context,
        biometricManager: BiometricManager,
    ) = logAndIgnoreFailure("Failed to store the biometric invalidation key") {
        if (AndroidKeyStore.doesKeyExist(BIOMETRIC_INVALIDATION_KEY) && !isReadable()) {
            delete()
        }
        generateIfFingerprintConfigured(context, biometricManager)
    }

    /**
     * Reports and deletes the key if it was invalidated or can no longer be read. It is regenerated
     * only if a fingerprint is configured; otherwise reporting stops until sign-up runs again.
     */
    fun replaceIfInvalidated(
        context: Context,
        biometricManager: BiometricManager,
    ) {
        logAndIgnoreFailure("Failed to check the biometric invalidation key") {
            if (!AndroidKeyStore.doesKeyExist(BIOMETRIC_INVALIDATION_KEY)) return

            val reason =
                when {
                    !isReadable() -> AnalyticsParamValue.BIOMETRIC_KEY_UNREADABLE
                    !getProvider(context).isKeyValid -> AnalyticsParamValue.BIOMETRIC_KEY_INVALIDATED
                    else -> return
                }
            FirebaseAnalyticsUtil.reportBiometricInvalidated(reason)
            delete()
            generateIfFingerprintConfigured(context, biometricManager)
        }
    }

    /** False when Android kept the key but can't load it, as when the screen lock is removed on Android 11. */
    private fun isReadable(): Boolean =
        try {
            AndroidKeyStore.instance.getEntry(BIOMETRIC_INVALIDATION_KEY, null)
            true
        } catch (e: UnrecoverableKeyException) {
            Logger.exception("Biometric invalidation key is unreadable", e)
            false
        }

    /** The keystore can remove an unreadable key and still throw, so a failure here doesn't stop its replacement. */
    private fun delete() =
        logAndIgnoreFailure("Failed to delete the biometric invalidation key") {
            AndroidKeyStore.deleteKey(BIOMETRIC_INVALIDATION_KEY)
        }

    private fun generateIfFingerprintConfigured(
        context: Context,
        biometricManager: BiometricManager,
    ) {
        if (BiometricsHelper.isFingerprintConfigured(context, biometricManager)) {
            getProvider(context).getKeyForEncryption()
        }
    }

    private fun getProvider(context: Context) = EncryptionKeyProvider(context, true, BIOMETRIC_INVALIDATION_KEY)

    private inline fun logAndIgnoreFailure(
        message: String,
        action: () -> Unit,
    ) {
        try {
            action()
        } catch (e: Exception) {
            Logger.exception(message, e)
        }
    }
}
