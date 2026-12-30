package org.commcare.personalid.core.auth

import android.content.Context
import android.security.keystore.KeyPermanentlyInvalidatedException
import androidx.biometric.BiometricManager
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import org.commcare.CommCareTestApplication
import org.commcare.android.security.AndroidKeyStore
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.utils.MockAndroidKeyStoreProvider
import org.commcare.utils.MockKeyStore
import org.junit.After
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertSame
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.security.KeyStore
import javax.crypto.SecretKey

@RunWith(AndroidJUnit4::class)
@Config(application = CommCareTestApplication::class)
class BiometricInvalidationKeyTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()
    private val biometricManager = mockk<BiometricManager>()

    @Before
    fun setUp() {
        MockAndroidKeyStoreProvider.registerProvider()
        MockKeyStore.reset()
        mockkStatic(FirebaseAnalyticsUtil::class)
        every { FirebaseAnalyticsUtil.reportBiometricInvalidated(any()) } returns Unit
        setFingerprintConfigured(true)
    }

    @After
    fun tearDown() {
        MockKeyStore.reset()
        MockAndroidKeyStoreProvider.deregisterProvider()
        unmockkAll()
    }

    @Test
    fun `an unreadable key is reported and replaced`() {
        storeUnreadableKey()

        BiometricInvalidationKey.replaceIfInvalidated(context, biometricManager)

        assertNotNull(readKey())
        verifyReportedOnce(AnalyticsParamValue.BIOMETRIC_KEY_UNREADABLE)
    }

    @Test
    fun `an unreadable key is deleted but not replaced without a fingerprint`() {
        storeUnreadableKey()
        setFingerprintConfigured(false)

        BiometricInvalidationKey.replaceIfInvalidated(context, biometricManager)

        assertFalse(AndroidKeyStore.doesKeyExist(BIOMETRIC_INVALIDATION_KEY))
        verifyReportedOnce(AnalyticsParamValue.BIOMETRIC_KEY_UNREADABLE)
    }

    @Test
    fun `a valid key is kept and not reported on unlock`() {
        BiometricInvalidationKey.generateIfNeeded(context, biometricManager)
        val key = readKey()

        BiometricInvalidationKey.replaceIfInvalidated(context, biometricManager)

        assertSame(key, readKey())
        verifyNothingReported()
    }

    @Test
    fun `an invalidated key is reported and replaced on unlock`() {
        val invalidatedKey = mockk<SecretKey>(relaxed = true)
        every { invalidatedKey.algorithm } returns "AES"
        every { invalidatedKey.format } returns "RAW"
        every { invalidatedKey.encoded } throws KeyPermanentlyInvalidatedException()
        AndroidKeyStore.instance.setKeyEntry(BIOMETRIC_INVALIDATION_KEY, invalidatedKey, null, null)

        BiometricInvalidationKey.replaceIfInvalidated(context, biometricManager)

        assertNotSame(invalidatedKey, readKey())
        verifyReportedOnce(AnalyticsParamValue.BIOMETRIC_KEY_INVALIDATED)
    }

    @Test
    fun `a missing key is neither reported nor created on unlock`() {
        BiometricInvalidationKey.replaceIfInvalidated(context, biometricManager)

        assertFalse(AndroidKeyStore.doesKeyExist(BIOMETRIC_INVALIDATION_KEY))
        verifyNothingReported()
    }

    @Test
    fun `generateIfNeeded replaces an unreadable key without reporting it`() {
        storeUnreadableKey()

        BiometricInvalidationKey.generateIfNeeded(context, biometricManager)

        assertNotNull(readKey())
        verifyNothingReported()
    }

    @Test
    fun `generateIfNeeded keeps a readable key`() {
        BiometricInvalidationKey.generateIfNeeded(context, biometricManager)
        val key = readKey()

        BiometricInvalidationKey.generateIfNeeded(context, biometricManager)

        assertSame(key, readKey())
    }

    private fun storeUnreadableKey() {
        BiometricInvalidationKey.generateIfNeeded(context, biometricManager)
        MockKeyStore.makeUnreadable(BIOMETRIC_INVALIDATION_KEY)
    }

    private fun readKey() = (AndroidKeyStore.instance.getEntry(BIOMETRIC_INVALIDATION_KEY, null) as KeyStore.SecretKeyEntry).secretKey

    private fun setFingerprintConfigured(isConfigured: Boolean) {
        every { biometricManager.canAuthenticate(any()) } returns
            if (isConfigured) BiometricManager.BIOMETRIC_SUCCESS else BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED
    }

    private fun verifyReportedOnce(reason: String) {
        verify(exactly = 1) { FirebaseAnalyticsUtil.reportBiometricInvalidated(any()) }
        verify(exactly = 1) { FirebaseAnalyticsUtil.reportBiometricInvalidated(reason) }
    }

    private fun verifyNothingReported() = verify(exactly = 0) { FirebaseAnalyticsUtil.reportBiometricInvalidated(any()) }
}
