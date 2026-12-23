package org.commcare.personalid.signup

import android.app.Activity
import android.os.Build
import android.view.View
import android.widget.Button
import android.widget.TextView
import androidx.appcompat.widget.AppCompatTextView
import androidx.biometric.BiometricManager
import androidx.biometric.BiometricPrompt
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.android.database.connect.models.PersonalIdSessionData
import org.commcare.android.security.AndroidKeyStore
import org.commcare.connect.ConnectConstants
import org.commcare.dalvik.R
import org.commcare.fragments.personalId.PersonalIdWorkflow
import org.commcare.google.services.analytics.AnalyticsParamValue
import org.commcare.google.services.analytics.FirebaseAnalyticsUtil
import org.commcare.personalid.core.auth.BIOMETRIC_INVALIDATION_KEY
import org.commcare.utils.BiometricsHelper
import org.commcare.utils.MockKeyStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.mockito.Mockito
import org.mockito.Mockito.mockStatic
import org.mockito.Mockito.`when`
import org.mockito.kotlin.any
import org.mockito.kotlin.eq
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import org.robolectric.shadows.ShadowToast

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdBiometricConfigFragmentTest : BasePersonalIdBiometricConfigFragmentTest() {
    @Test
    fun testFingerprintVisibility_whenBiometricNotEnrolledAndBiometricEnforced() {
        // Mock
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

        // Act
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

        // Verify
        verifyFingerButtonState(View.VISIBLE, R.string.connect_verify_configure_fingerprint)
        verifyMessageState(View.VISIBLE, R.string.connect_verify_message_fingerprint)
        verifyPinButtonState(View.GONE)
    }

    @Test
    fun testFingerprintVisibility_whenBiometricNotEnrolledAndBiometricOptional() {
        // Mock
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

        // Act
        setUpBiometricFragment()

        // Verify
        verifyFingerButtonState(View.VISIBLE, R.string.connect_verify_configure_fingerprint)
        verifyMessageState(View.VISIBLE, R.string.connect_verify_message)
        verifyPinButtonState(View.VISIBLE, R.string.connect_verify_configure_pin)
    }

    @Test
    fun testFingerprintContainerVisibility_whenNoBiometricHardwareAndBiometricEnforced() {
        // Mock
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)

        // Act
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

        // Verify
        verifyFingerButtonState(View.GONE, R.string.connect_verify_configure_fingerprint)
        verifyMessageState(View.VISIBLE, R.string.connect_verify_message)
        verifyPinButtonState(View.GONE, R.string.connect_verify_configure_pin)

        // Verify blocking navigation to PersonalIdMessageFragment as biometric authentication is required but hardware is not available
        assertEquals(R.id.personalid_message_display, navController.currentDestination?.id)
        val args = navController.backStack.last().arguments
        assertEquals(fragment.getString(R.string.personalid_configuration_process_failed_title), args?.getString("title"))
        assertEquals(false, args?.getBoolean("isCancellable"))
    }

    @Test
    fun testFingerprintContainerVisibility_whenNoBiometricHardwareAndBiometricOptional() {
        // Mock
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)

        // Act
        setUpBiometricFragment()

        // Verify
        verifyFingerButtonState(View.GONE, R.string.connect_verify_configure_fingerprint)
        verifyMessageState(View.VISIBLE, R.string.connect_verify_message_pin)
        verifyPinButtonState(View.VISIBLE, R.string.connect_verify_configure_pin)
    }

    @Test
    fun testFingerprintContainerVisibility_whenBiometricConfiguredAndBiometricEnforced() {
        // Mock
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

        // Act
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

        // Verify
        verifyFingerButtonState(View.VISIBLE, R.string.connect_verify_agree)
        verifyMessageState(View.VISIBLE, R.string.connect_verify_fingerprint_configured)
        verifyPinButtonState(View.GONE)
    }

    @Test
    fun testFingerprintContainerVisibility_whenBiometricConfiguredAndBiometricOptional() {
        // Mock
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

        // Act
        setUpBiometricFragment()

        // Verify
        verifyFingerButtonState(View.VISIBLE, R.string.connect_verify_agree)
        verifyMessageState(View.VISIBLE, R.string.connect_verify_fingerprint_configured)
        verifyPinButtonState(View.GONE)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun testPinContainerVisibility_withBothBiometricNotEnrolledAndPinConfigured() {
        // Mock
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

        // Act
        setUpBiometricFragment()

        // Verify
        verifyFingerButtonState(View.VISIBLE, R.string.connect_verify_configure_fingerprint)
        verifyMessageState(View.VISIBLE, R.string.connect_verify_message)
        verifyPinButtonState(View.VISIBLE, R.string.connect_verify_agree)
    }

    @Test
    fun testPinContainerVisibility_withBothBiometricAndPinConfigured() {
        // Mock
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

        // Act
        setUpBiometricFragment()

        // Verify
        verifyFingerButtonState(View.VISIBLE, R.string.connect_verify_agree)
        verifyMessageState(View.VISIBLE, R.string.connect_verify_fingerprint_configured)
        verifyPinButtonState(View.GONE)
    }

    @Test
    fun testSuccessfulBiometricAuthentication_navigatesToOtpScreen() {
        // Setup and Act
        setUpAndClickFingerprintButton(true)

        // Verify user navigates to OTP screen on successful biometric authentication
        assertEquals(R.id.personalid_otp_page, navController.currentDestination?.id)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun testSuccessfulPinAuthentication_navigatesToOtpScreen() {
        // Setup and Act
        setUpAndClickPinButton(true)

        // Verify user navigates to OTP screen on successful pin authentication
        assertEquals(R.id.personalid_otp_page, navController.currentDestination?.id)
    }

    @Test
    fun testFailedBiometricAuthentication_doesNotNavigateToOtpScreen() {
        // Setup and Act
        setUpAndClickFingerprintButton(false)

        // Verify no navigation occurs on failed biometric authentication and user stays on the same screen
        assertEquals(R.id.personalid_biometric_config, navController.currentDestination?.id)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun testFailedPinAuthentication_doesNotNavigateToOtpScreen() {
        // Setup and Act
        setUpAndClickPinButton(false)

        // Verify no navigation occurs on failed biometric authentication and user stays on the same screen
        assertEquals(R.id.personalid_biometric_config, navController.currentDestination?.id)
    }

    @Test
    fun testHandleFinishedPinActivity_whenFingerprintEnrolledSuccessfully_staysOnScreen() {
        // Setup: fingerprint not configured initially
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

        // Simulate: user enrolls fingerprint in system settings
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

        // Act: system calls back on return from settings (resultCode is unreliable, use RESULT_CANCELED)
        callHandleFinishedPinActivity()

        // Simulate onResume firing after onActivityResult (standard Android lifecycle order)
        activityController.pause().resume()
        ShadowLooper.idleMainLooper()

        // Verify: stays on biometric config screen and button updates to "Agree & Continue"
        assertEquals(R.id.personalid_biometric_config, navController.currentDestination?.id)
        verifyFingerButtonState(View.VISIBLE, R.string.connect_verify_agree)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun testHandleFinishedPinActivity_whenPinEnrolledSuccessfully_staysOnScreen() {
        // Setup: nothing configured initially
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        setUpBiometricFragment()

        // Simulate: user configures PIN in system settings
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

        // Act
        callHandleFinishedPinActivity()

        // Simulate onResume firing after onActivityResult (standard Android lifecycle order)
        activityController.pause().resume()
        ShadowLooper.idleMainLooper()

        // Verify: stays on biometric config screen;
        assertEquals(R.id.personalid_biometric_config, navController.currentDestination?.id)
        verifyPinButtonState(View.VISIBLE, R.string.connect_verify_agree)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun testHandleFinishedPinActivity_whenNothingConfiguredAfterEnrollment_navigatesToErrorScreen() {
        // Setup: nothing configured, user launches enrollment but does not complete it
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        setUpBiometricFragment()

        // Act: return from settings with still nothing configured
        callHandleFinishedPinActivity()

        // Verify: navigates to error message display since there is no fallback biometric
        assertEquals(R.id.personalid_message_display, navController.currentDestination?.id)
        val args = navController.backStack.last().arguments
        assertEquals(fragment.getString(R.string.connect_biometric_enroll_fail_title), args?.getString("title"))
        assertEquals(fragment.getString(R.string.connect_biometric_enroll_fail_message), args?.getString("message"))
        assertEquals(true, args?.getBoolean("isCancellable"))
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun testHandleFinishedPinActivity_whenPinAlreadyConfiguredAndFingerprintEnrollmentCancelled_staysOnScreen() {
        // Setup: PIN already configured, fingerprint not configured
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment()

        // Act: user cancels fingerprint enrollment; PIN remains configured as a fallback
        callHandleFinishedPinActivity()

        // Simulate onResume firing after onActivityResult (standard Android lifecycle order)
        activityController.pause().resume()
        ShadowLooper.idleMainLooper()

        // Verify: stays on screen — no error, user can authenticate via PIN "Agree & Continue"
        assertEquals(R.id.personalid_biometric_config, navController.currentDestination?.id)
        verifyPinButtonState(View.VISIBLE, R.string.connect_verify_agree)
    }

    @Test
    fun testHandleFinishedPinActivity_withUnrelatedRequestCode_doesNotNavigate() {
        // Setup
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

        // Act: an unrelated activity result should be completely ignored
        callHandleFinishedPinActivity(requestCode = 9999)

        // Verify: no navigation triggered
        assertEquals(R.id.personalid_biometric_config, navController.currentDestination?.id)
    }

    @Test
    fun `title asks to choose when both fingerprint and PIN are offered`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)

        setUpBiometricFragment()

        verifyTitle(R.string.connect_verify_title)
        assertEquals(View.VISIBLE, fragment.requireView().findViewById<View>(R.id.connect_verify_or).visibility)
    }

    @Test
    fun `title asks for fingerprint when only fingerprint is offered`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)

        setUpBiometricFragment()

        verifyTitle(R.string.connect_verify_use_fingerprint_long)
        assertEquals(View.INVISIBLE, fragment.requireView().findViewById<View>(R.id.connect_verify_or).visibility)
    }

    @Test
    fun `title asks for PIN when only PIN is offered`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)

        setUpBiometricFragment()

        verifyTitle(R.string.connect_verify_use_pin_long)
        assertEquals(View.INVISIBLE, fragment.requireView().findViewById<View>(R.id.connect_verify_or).visibility)
    }

    @Test
    fun `fingerprint prompt does not offer PIN when fingerprint is required`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

        clickFingerprintButton()

        biometricsHelperMock.verify {
            BiometricsHelper.authenticateFingerprint(any(), any(), any(), eq(false))
        }
    }

    @Test
    fun `fingerprint prompt offers PIN when PIN is enough`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment()

        clickFingerprintButton()

        biometricsHelperMock.verify {
            BiometricsHelper.authenticateFingerprint(any(), any(), any(), eq(true))
        }
    }

    @Test
    fun `fingerprint tap reports the continue click`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment()

        mockStatic(FirebaseAnalyticsUtil::class.java).use { analyticsMock ->
            clickFingerprintButton()

            analyticsMock.verify {
                FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(
                    TestablePersonalIdBiometricConfigFragment::class.java.simpleName,
                    AnalyticsParamValue.CONTINUE_WITH_FINGERPRINT,
                    PersonalIdWorkflow.CONFIGURATION,
                )
            }
        }
    }

    @Test
    fun `fingerprint tap with no way to enroll shows the enrollment failure`() {
        // SDK 23 has no enrollment screen, so configureFingerprint returns false
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

        mockStatic(FirebaseAnalyticsUtil::class.java).use { analyticsMock ->
            clickFingerprintButton()

            analyticsMock.verify {
                FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(
                    AnalyticsParamValue.BIOMETRIC_ENROLLMENT_FAILED,
                )
            }
        }
        verifyMessageDisplay(
            R.string.connect_biometric_enroll_fail_title,
            R.string.connect_biometric_enroll_fail_message,
            isCancellable = true,
            callingClass = ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL,
            buttonText = R.string.connect_biometric_enroll_fail_button,
        )
    }

    @Test
    fun `PIN tap with no way to enroll shows the enrollment failure`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)
        setUpBiometricFragment()

        clickPinButton()

        verifyMessageDisplay(
            R.string.connect_biometric_enroll_fail_title,
            R.string.connect_biometric_enroll_fail_message,
            isCancellable = true,
            callingClass = ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL,
            buttonText = R.string.connect_biometric_enroll_fail_button,
        )
    }

    @Test
    fun `fingerprint tap with hardware unavailable shows a retryable configuration failure`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE)
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

        mockStatic(FirebaseAnalyticsUtil::class.java).use { analyticsMock ->
            clickFingerprintButton()

            analyticsMock.verify {
                FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(
                    AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_UNAVAILABLE,
                )
            }
        }
        verifyMessageDisplay(
            R.string.personalid_configuration_process_failed_title,
            R.string.personalid_configuration_process_biometric_unavailable_message,
            isCancellable = false,
            callingClass = ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_ISSUE_WARNING,
            buttonText = R.string.ok,
        )
    }

    @Test
    fun `fingerprint tap needing a security update shows a retryable configuration failure`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED)
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

        mockStatic(FirebaseAnalyticsUtil::class.java).use { analyticsMock ->
            clickFingerprintButton()

            analyticsMock.verify {
                FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(
                    AnalyticsParamValue.MIN_BIOMETRIC_NEEDS_UPDATE,
                )
            }
        }
        verifyMessageDisplay(
            R.string.personalid_configuration_process_failed_title,
            R.string.personalid_configuration_process_biometric_needs_update_message,
            isCancellable = false,
            callingClass = ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_ISSUE_WARNING,
            buttonText = R.string.ok,
        )
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun `PIN tap with PIN unavailable shows a retryable configuration failure`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_HW_UNAVAILABLE)
        setUpBiometricFragment()

        mockStatic(FirebaseAnalyticsUtil::class.java).use { analyticsMock ->
            clickPinButton()

            analyticsMock.verify {
                FirebaseAnalyticsUtil.reportPersonalIDContinueClicked(
                    TestablePersonalIdBiometricConfigFragment::class.java.simpleName,
                    AnalyticsParamValue.CONTINUE_WITH_PIN,
                    PersonalIdWorkflow.CONFIGURATION,
                )
            }
            analyticsMock.verify {
                FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(
                    AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_ABSENT,
                )
            }
        }
        verifyMessageDisplay(
            R.string.personalid_configuration_process_failed_title,
            R.string.personalid_configuration_process_pin_unavailable_message,
            isCancellable = false,
            callingClass = ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_ISSUE_WARNING,
            buttonText = R.string.ok,
        )
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun `PIN tap needing a security update shows a retryable configuration failure`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_SECURITY_UPDATE_REQUIRED)
        setUpBiometricFragment()

        mockStatic(FirebaseAnalyticsUtil::class.java).use { analyticsMock ->
            clickPinButton()

            analyticsMock.verify {
                FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(
                    AnalyticsParamValue.MIN_BIOMETRIC_PIN_NEEDS_UPDATE,
                )
            }
        }
        verifyMessageDisplay(
            R.string.personalid_configuration_process_failed_title,
            R.string.personalid_configuration_process_pin_needs_update_message,
            isCancellable = false,
            callingClass = ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_ISSUE_WARNING,
            buttonText = R.string.ok,
        )
    }

    @Test
    fun `no fingerprint hardware with fingerprint required reports the missing hardware`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)

        mockStatic(FirebaseAnalyticsUtil::class.java, Mockito.CALLS_REAL_METHODS).use { analyticsMock ->
            setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

            analyticsMock.verify {
                FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(
                    AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_ABSENT,
                )
            }
        }
        verifyMessageDisplay(
            R.string.personalid_configuration_process_failed_title,
            R.string.personalid_configuration_process_biometric_no_hardware_message,
            isCancellable = false,
            callingClass = ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_FAILED,
            buttonText = R.string.ok,
        )
    }

    @Test
    fun `missing hardware error stays and is reported once when the app is resumed`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NO_HARDWARE)

        mockStatic(FirebaseAnalyticsUtil::class.java, Mockito.CALLS_REAL_METHODS).use { analyticsMock ->
            setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

            activityController.pause().resume()
            ShadowLooper.idleMainLooper()

            analyticsMock.verify {
                FirebaseAnalyticsUtil.reportPersonalIdConfigurationFailure(
                    AnalyticsParamValue.MIN_BIOMETRIC_HARDWARE_ABSENT,
                )
            }
        }
        assertEquals(R.id.personalid_message_display, navController.currentDestination?.id)
    }

    @Test
    fun `authentication error shows the error under the buttons`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment()

        simulateOnUiThread { fragment.simulateAuthenticationError(BiometricPrompt.ERROR_LOCKOUT, "Too many attempts") }

        val errorText = fragment.requireView().findViewById<TextView>(R.id.error_text_view)
        assertEquals(View.VISIBLE, errorText.visibility)
        assertEquals(fragment.getString(R.string.personalid_biometric_error_lockout), errorText.text.toString())
        assertEquals(R.id.personalid_biometric_config, navController.currentDestination?.id)
    }

    @Test
    fun `failed attempt after an error hides the error and shows a toast`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment()
        simulateOnUiThread { fragment.simulateAuthenticationError(BiometricPrompt.ERROR_TIMEOUT, "Timed out") }

        simulateOnUiThread { fragment.simulateFailedAuthentication() }

        assertEquals(View.GONE, fragment.requireView().findViewById<View>(R.id.error_text_view).visibility)
        assertEquals(fragment.getString(R.string.personalid_authentication_failed), ShadowToast.getTextOfLatestToast())
    }

    @Test
    fun `successful attempt after an error hides the error`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment()
        simulateOnUiThread { fragment.simulateAuthenticationError(BiometricPrompt.ERROR_CANCELED, "Cancelled") }

        simulateOnUiThread { fragment.simulateSuccessfulAuthentication() }

        assertEquals(View.GONE, fragment.requireView().findViewById<View>(R.id.error_text_view).visibility)
    }

    @Test
    fun `successful authentication for a demo user offers to skip to the name screen`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment(demoUser = true)

        simulateOnUiThread { fragment.simulateSuccessfulAuthentication() }

        assertEquals(R.id.personalid_biometric_config, navController.currentDestination?.id)
        val snackbarText = activity.findViewById<TextView>(com.google.android.material.R.id.snackbar_text)
        assertEquals(fragment.getString(R.string.connect_verify_skip_phone_number), snackbarText.text.toString())

        simulateOnUiThread {
            activity.findViewById<View>(com.google.android.material.R.id.snackbar_action).performClick()
        }

        assertEquals(R.id.personalid_name, navController.currentDestination?.id)
    }

    @Test
    fun `enrollment failure screen closes once fingerprint is enrolled`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)
        callHandleFinishedPinActivity()
        assertEquals(R.id.personalid_message_display, navController.currentDestination?.id)

        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        activityController.pause().resume()
        ShadowLooper.idleMainLooper()

        assertEquals(R.id.personalid_biometric_config, navController.currentDestination?.id)
    }

    @Test
    fun `enrollment failure screen stays while required fingerprint is still missing`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)
        callHandleFinishedPinActivity()

        activityController.pause().resume()
        ShadowLooper.idleMainLooper()

        assertEquals(R.id.personalid_message_display, navController.currentDestination?.id)
    }

    @Test
    fun `successful fingerprint authentication stores the biometric invalidation key`() {
        AndroidKeyStore.deleteKey(BIOMETRIC_INVALIDATION_KEY)

        setUpAndClickFingerprintButton(true)

        assertTrue(AndroidKeyStore.doesKeyExist(BIOMETRIC_INVALIDATION_KEY))
        AndroidKeyStore.deleteKey(BIOMETRIC_INVALIDATION_KEY)
    }

    @Test
    fun `successful fingerprint authentication replaces an unreadable biometric invalidation key`() {
        setUpAndClickFingerprintButton(true)
        MockKeyStore.makeUnreadable(BIOMETRIC_INVALIDATION_KEY)

        setUpAndClickFingerprintButton(true)

        assertEquals(R.id.personalid_otp_page, navController.currentDestination?.id)
        assertNotNull(AndroidKeyStore.instance.getEntry(BIOMETRIC_INVALIDATION_KEY, null))
        AndroidKeyStore.deleteKey(BIOMETRIC_INVALIDATION_KEY)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun `successful PIN authentication without fingerprint does not store the biometric invalidation key`() {
        AndroidKeyStore.deleteKey(BIOMETRIC_INVALIDATION_KEY)

        setUpAndClickPinButton(true)

        assertEquals(R.id.personalid_otp_page, navController.currentDestination?.id)
        assertFalse(AndroidKeyStore.doesKeyExist(BIOMETRIC_INVALIDATION_KEY))
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun `enrollment failure screen closes once PIN is set up when PIN is enough`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        setUpBiometricFragment()
        callHandleFinishedPinActivity()
        assertEquals(R.id.personalid_message_display, navController.currentDestination?.id)

        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        activityController.pause().resume()
        ShadowLooper.idleMainLooper()

        assertEquals(R.id.personalid_biometric_config, navController.currentDestination?.id)
    }

    @Test
    @Config(sdk = [Build.VERSION_CODES.R]) // BiometricManager.Authenticators.DEVICE_CREDENTIAL requires API 30+
    fun `returning from settings with only PIN set up shows the enrollment failure when fingerprint is required`() {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment(requiredLock = PersonalIdSessionData.BIOMETRIC_TYPE)

        callHandleFinishedPinActivity()

        verifyMessageDisplay(
            R.string.connect_biometric_enroll_fail_title,
            R.string.connect_biometric_enroll_fail_message,
            isCancellable = true,
            callingClass = ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL,
            buttonText = R.string.connect_biometric_enroll_fail_button,
        )
    }

    private fun simulateOnUiThread(action: () -> Unit) {
        activity.runOnUiThread(action)
        ShadowLooper.idleMainLooper()
    }

    private fun clickFingerprintButton() {
        simulateOnUiThread {
            fragment.requireView().findViewById<Button>(R.id.connect_verify_fingerprint_button).performClick()
        }
    }

    private fun clickPinButton() {
        simulateOnUiThread {
            fragment.requireView().findViewById<Button>(R.id.connect_verify_pin_button).performClick()
        }
    }

    private fun verifyTitle(expectedTitle: Int) {
        val title = fragment.requireView().findViewById<TextView>(R.id.connect_verify_title)
        assertEquals(fragment.getString(expectedTitle), title.text.toString())
    }

    private fun verifyMessageDisplay(
        expectedTitle: Int,
        expectedMessage: Int,
        isCancellable: Boolean,
        callingClass: Int,
        buttonText: Int,
    ) {
        assertEquals(R.id.personalid_message_display, navController.currentDestination?.id)
        val args = navController.backStack.last().arguments
        assertEquals(fragment.getString(expectedTitle), args?.getString("title"))
        assertEquals(fragment.getString(expectedMessage), args?.getString("message"))
        assertEquals(isCancellable, args?.getBoolean("isCancellable"))
        assertEquals(callingClass, args?.getInt("callingClass"))
        assertEquals(fragment.getString(buttonText), args?.getString("buttonText"))
    }

    private fun callHandleFinishedPinActivity(
        requestCode: Int = ConnectConstants.CONFIGURE_BIOMETRIC_REQUEST_CODE,
        resultCode: Int = Activity.RESULT_CANCELED,
    ) {
        activity.runOnUiThread {
            fragment.handleFinishedPinActivity(requestCode, resultCode)
        }
        ShadowLooper.idleMainLooper()
    }

    private fun verifyFingerButtonState(
        expectedVisibility: Int,
        expectedMessage: Int,
    ) {
        val fingerprintButton = fragment.view!!.findViewById<Button>(R.id.connect_verify_fingerprint_button)
        val fingerprintContainer = fragment.view!!.findViewById<View>(R.id.connect_verify_fingerprint_container)

        assertEquals(
            expectedVisibility,
            fingerprintContainer!!.visibility,
        )

        assertEquals(
            fragment.context!!.getString(expectedMessage),
            fingerprintButton.text,
        )
    }

    private fun verifyMessageState(
        expectedVisibility: Int,
        expectedMessage: Int,
    ) {
        val verifyMessage = fragment.view!!.findViewById<AppCompatTextView>(R.id.connect_verify_message)

        assertEquals(
            fragment.context!!.getString(expectedMessage),
            verifyMessage!!.text,
        )
        assertEquals(
            expectedVisibility,
            verifyMessage.visibility,
        )
    }

    private fun verifyPinButtonState(
        expectedVisibility: Int,
        expectedMessage: Int = R.string.connect_verify_configure_pin,
    ) {
        val verifyPinButton = fragment.view!!.findViewById<Button>(R.id.connect_verify_pin_button)
        val pinContainer = fragment.view!!.findViewById<View>(R.id.connect_verify_pin_container)

        assertEquals(
            expectedVisibility,
            pinContainer.visibility,
        )

        assertEquals(
            fragment.context!!.getString(expectedMessage),
            verifyPinButton.text,
        )
    }

    private fun setUpAndClickFingerprintButton(successfulAuth: Boolean) {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment()

        val fingerprintButton = fragment.view!!.findViewById<Button>(R.id.connect_verify_fingerprint_button)

        fingerprintButton.performClick()
        mockBiometricAuthentication(fragment, successfulAuth)
    }

    private fun setUpAndClickPinButton(successfulAuth: Boolean) {
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.BIOMETRIC_STRONG))
            .thenReturn(BiometricManager.BIOMETRIC_ERROR_NONE_ENROLLED)
        `when`(mockBiometricManager.canAuthenticate(BiometricManager.Authenticators.DEVICE_CREDENTIAL))
            .thenReturn(BiometricManager.BIOMETRIC_SUCCESS)
        setUpBiometricFragment()

        val pinButton = fragment.view!!.findViewById<Button>(R.id.connect_verify_pin_button)
        pinButton.performClick()
        mockBiometricAuthentication(fragment, successfulAuth)
    }

    private fun mockBiometricAuthentication(
        testableFragment: TestablePersonalIdBiometricConfigFragment,
        successfulAuth: Boolean,
    ) {
        activity.runOnUiThread {
            ShadowLooper.idleMainLooper()
            if (successfulAuth) {
                testableFragment.simulateSuccessfulAuthentication()
            } else {
                testableFragment.simulateFailedAuthentication()
            }
        }
        ShadowLooper.idleMainLooper()
    }
}
