package org.commcare.personalid

import android.os.SystemClock
import androidx.biometric.BiometricPrompt
import androidx.test.ext.junit.runners.AndroidJUnit4
import io.mockk.every
import io.mockk.mockk
import io.mockk.mockkObject
import io.mockk.mockkStatic
import io.mockk.unmockkAll
import io.mockk.verify
import org.commcare.CommCareTestApplication
import org.commcare.activities.CommCareActivity
import org.commcare.android.database.connect.models.ConnectUserRecord
import org.commcare.android.security.AndroidKeyStore
import org.commcare.connect.PersonalIdSessionManager
import org.commcare.connect.database.ConnectUserDatabaseUtil
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.utils.BiometricsHelper
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowSystemClock
import java.time.Duration

@RunWith(AndroidJUnit4::class)
@Config(application = CommCareTestApplication::class)
class PersonalIdUnlockResultAnalyticsTest {
    private val activity = mockk<CommCareActivity<*>>(relaxed = true)
    private lateinit var prompt: BiometricPrompt.AuthenticationCallback

    @Before
    fun setUp() {
        mockkStatic(FirebaseAnalyticsUtil::class)
        every { FirebaseAnalyticsUtil.reportPersonalIdUnlockResult(any(), any(), any()) } returns Unit
        mockkObject(AndroidKeyStore)
        every { AndroidKeyStore.doesKeyExist(any()) } returns false
        mockkStatic(ConnectUserDatabaseUtil::class)
        every { ConnectUserDatabaseUtil.getUser() } returns mockk<ConnectUserRecord>(relaxed = true)
        mockkObject(PersonalIdSessionManager.Companion)
        every { PersonalIdSessionManager.getInstance() } returns mockk(relaxed = true)
        mockkStatic(BiometricsHelper::class)
        every { BiometricsHelper.getBiometricManager(any()) } returns mockk(relaxed = true)
        every { BiometricsHelper.isFingerprintConfigured(any(), any()) } returns true
        every { BiometricsHelper.isPinConfigured(any(), any()) } returns false
        every { BiometricsHelper.authenticateFingerprint(any(), any(), any(), any()) } answers {
            prompt = thirdArg()
        }
    }

    @After
    fun tearDown() {
        unmockkAll()
        PersonalIdUnlocker.resetSession()
    }

    @Test
    fun `a successful unlock is reported with how long the prompt was open`() {
        unlock(AnalyticsParamValue.UNLOCK_SOURCE_STARTUP)
        ShadowSystemClock.advanceBy(Duration.ofMillis(1500))

        prompt.onAuthenticationSucceeded(mockk())

        verifyReported(AnalyticsParamValue.UNLOCK_SOURCE_STARTUP, null, 1500)
    }

    @Test
    fun `a prompt that fails is reported with its reason`() {
        mapOf(
            BiometricPrompt.ERROR_USER_CANCELED to AnalyticsParamValue.UNLOCK_FAILURE_USER_CANCELED,
            BiometricPrompt.ERROR_CANCELED to AnalyticsParamValue.UNLOCK_FAILURE_SYSTEM_CANCELED,
            BiometricPrompt.ERROR_NEGATIVE_BUTTON to AnalyticsParamValue.UNLOCK_FAILURE_CANCEL_BUTTON,
            BiometricPrompt.ERROR_TIMEOUT to AnalyticsParamValue.UNLOCK_FAILURE_TIMEOUT,
            BiometricPrompt.ERROR_LOCKOUT to AnalyticsParamValue.UNLOCK_FAILURE_LOCKOUT,
            BiometricPrompt.ERROR_VENDOR to AnalyticsParamValue.UNLOCK_FAILURE_OTHER,
        ).forEach { (errorCode, reason) ->
            unlock()

            prompt.onAuthenticationError(errorCode, "")

            verifyReported(AnalyticsParamValue.UNLOCK_SOURCE_OTHER, reason, 0)
        }
    }

    @Test
    fun `an unlock with no method available is reported`() {
        every { BiometricsHelper.isFingerprintConfigured(any(), any()) } returns false

        unlock()

        verifyReported(
            AnalyticsParamValue.UNLOCK_SOURCE_OTHER,
            AnalyticsParamValue.UNLOCK_FAILURE_NO_UNLOCK_METHOD,
            0,
        )
    }

    @Test
    fun `an unlock that skips the prompt is not reported`() {
        PersonalIdUnlocker.lastUnlockTime = SystemClock.elapsedRealtime()

        PersonalIdUnlocker.unlock(activity, UnlockPolicy.SESSION_WITH_TIME_THRESHOLD) { _, _ -> }

        verify(exactly = 0) { FirebaseAnalyticsUtil.reportPersonalIdUnlockResult(any(), any(), any()) }
    }

    @Test
    fun `a keystore failure does not block the unlock`() {
        every { AndroidKeyStore.doesKeyExist(any()) } throws IllegalStateException("keystore failure")

        unlock()
        prompt.onAuthenticationSucceeded(mockk())

        verifyReported(AnalyticsParamValue.UNLOCK_SOURCE_OTHER, null, 0)
    }

    private fun unlock(source: String = AnalyticsParamValue.UNLOCK_SOURCE_OTHER) =
        PersonalIdUnlocker.unlock(activity, UnlockPolicy.ALWAYS, source) { _, _ -> }

    private fun verifyReported(
        source: String,
        failureReason: String?,
        durationMs: Long,
    ) = verify(exactly = 1) {
        FirebaseAnalyticsUtil.reportPersonalIdUnlockResult(source, failureReason, durationMs)
    }
}
