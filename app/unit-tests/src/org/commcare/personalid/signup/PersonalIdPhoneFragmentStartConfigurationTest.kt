package org.commcare.fragments.personalId

import android.view.View
import android.view.inputmethod.EditorInfo
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import okhttp3.mockwebserver.MockResponse
import org.commcare.CommCareTestApplication
import org.commcare.android.logging.ReportingUtils
import org.commcare.connect.network.personalId.PersonalIdApiClient
import org.commcare.dalvik.BuildConfig
import org.commcare.dalvik.R
import org.commcare.utils.HashUtils
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assume.assumeFalse
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper
import java.util.concurrent.TimeUnit

/**
 * Tests for start_configuration HTTP request using MockWebServer.
 * Intercepts actual HTTP calls to verify request payload and test different response scenarios.
 */
@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdPhoneFragmentStartConfigurationTest : BasePersonalIdPhoneFragmentTest() {
    // ========== Request Payload Tests ==========

    @Test
    fun `start configuration request payload contains all fields`() {
        // Arrange
        setupFragmentForRequest()
        mockWebServer.enqueue(createSuccessResponse())

        // Act
        clickContinueButton()

        // Assert
        val request = mockWebServer.takeRequest()
        assertNotNull("Request should be received", request)
        assertEquals("/users/start_configuration", request.path)
        assertEquals("POST", request.method)

        val requestBody = JSONObject(request.body.readUtf8())
        assertEquals(
            "Phone number should be formatted correctly",
            "+919876543210",
            requestBody.getString("phone_number"),
        )

        assertEquals(
            "Application ID should match package name",
            activity.packageName,
            requestBody.getString("application_id"),
        )

        val gpsLocation = requestBody.getString("gps_location")
        assertTrue("GPS location should contain latitude", gpsLocation.contains("37.7749"))
        assertTrue("GPS location should contain longitude", gpsLocation.contains("-122.4194"))

        assertEquals(
            "Device ID should match ReportingUtils",
            ReportingUtils.getDeviceId(),
            requestBody.getString("cc_device_id"),
        )
    }

    @Test
    fun `start configuration request headers contain the essential values`() {
        // Arrange
        setupFragmentForRequest()
        mockWebServer.enqueue(createSuccessResponse())

        // Act
        clickContinueButton()

        // Assert
        val request = mockWebServer.takeRequest()
        assertTrue(
            "Request should have CC-Integrity-Token header",
            request.headers["CC-Integrity-Token"] == "$TEST_INTEGRITY_TOKEN",
        )

        val requestBody = request.body.readUtf8()
        val expectedRequestHash = HashUtils.computeHash(requestBody, HashUtils.HashAlgorithm.SHA256)
        val actualRequestHash = request.headers["CC-Request-Hash"]
        assertEquals(
            "CC-Request-Hash should match computed hash of request body",
            expectedRequestHash,
            actualRequestHash,
        )

        val acceptHeader = request.headers["Accept"]
        assertNotNull("Accept header should be present", acceptHeader)
        assertTrue(
            "Accept header should contain API version",
            acceptHeader!!.contains("version=" + PersonalIdApiClient.API_VERSION),
        )
    }

    // ========== Response Handling Tests ==========

    @Test
    fun `start configuration success moves to biometric setup`() {
        assumeFalse(
            "Biometric navigation is bypassed under the qaAutomation build type",
            BuildConfig.IS_QA_AUTOMATION,
        )

        // Arrange
        setupFragmentForRequest()
        mockWebServer.enqueue(createSuccessResponse())

        // Act
        clickContinueButton()

        // Assert
        drainHttp()

        assertEquals(
            "Should navigate to biometric config fragment on success",
            R.id.personalid_biometric_config,
            navController.currentDestination!!.id,
        )
    }

    @Test
    fun `start configuration forbidden response shows an error`() {
        // Arrange
        setupFragmentForRequest()
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setBody("""{"error_code": "PHONE_NOT_VALIDATED"}"""),
        )

        // Act
        clickContinueButton()

        // Assert
        drainHttp()

        assertEquals(
            "Should navigate to message display screen on forbidden error",
            R.id.personalid_message_display,
            navController.currentDestination!!.id,
        )

        // Verify the exact error message displayed
        val expectedMessage = activity.getString(R.string.personalid_configuration_process_failed_subtitle)
        val actualMessage = navController.currentBackStackEntry!!.arguments!!.getString("message")
        assertEquals(
            "Error message should match forbidden error message",
            expectedMessage,
            actualMessage,
        )
    }

    @Test
    fun `start configuration network error allows a retry`() {
        // Arrange
        setupFragmentForRequest()
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(500)
                .setBody("Internal Server Error"),
        )

        // Act
        clickContinueButton()

        // Assert
        drainHttp()

        val errorView = fragment.view!!.findViewById<android.widget.TextView>(R.id.personalid_phone_error)
        assertEquals(
            "Error should be visible after network error",
            View.VISIBLE,
            errorView!!.visibility,
        )
        val expectedMessage = activity.getString(R.string.recovery_network_server_error)
        assertEquals(
            "Error message should match network error string",
            expectedMessage,
            errorView.text!!.toString(),
        )

        val continueButton = fragment.view!!.findViewById<Button>(R.id.personalid_phone_continue_button)
        assertTrue(
            "Button should be re-enabled for retry on network error",
            continueButton!!.isEnabled,
        )
    }

    @Test
    fun `start configuration network error after location is lost keeps continue disabled`() {
        setupFragmentForRequest()
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(500)
                .setBody("Internal Server Error"),
        )

        clickContinueButton()
        fragment.onLocationServiceChange(false)
        drainHttp()

        val continueButton = fragment.view!!.findViewById<Button>(R.id.personalid_phone_continue_button)
        assertFalse(
            "Button should stay disabled without a location",
            continueButton!!.isEnabled,
        )
    }

    @Test
    fun `start configuration account locked response shows the locked account message`() {
        // Arrange
        setupFragmentForRequest()
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(401)
                .setBody("""{"error_code": "LOCKED_ACCOUNT"}"""),
        )

        // Act
        clickContinueButton()

        // Assert
        drainHttp()

        // Verify navigation to message display occurred
        assertEquals(
            "Should navigate to message display screen on account locked",
            R.id.personalid_message_display,
            navController.currentDestination!!.id,
        )

        // Verify the message contains the locked account error
        val expectedMessage = activity.getString(R.string.personalid_configuration_locked_account)
        val actualMessage = navController.currentBackStackEntry!!.arguments!!.getString("message")

        assertEquals(
            "Message should indicate account is locked",
            expectedMessage,
            actualMessage,
        )
    }

    @Test
    fun `start configuration with a token but missing integrity headers does not retry`() {
        setupFragmentForRequest()

        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("""{"error_code": "MISSING_DATA", "error_sub_code": "INTEGRITY_HEADERS"}"""),
        )

        clickContinueButton()

        drainHttp()

        assertEquals(
            "Should navigate to failure screen",
            R.id.personalid_message_display,
            navController.currentDestination!!.id,
        )
    }

    @Test
    fun `success response arriving after the fragment view is destroyed is dropped`() {
        setupFragmentForRequest()
        mockWebServer.enqueue(createSuccessResponse())

        clickContinueButton()
        destroyFragmentView()

        drainHttp()

        assertEquals(
            "Navigation should be skipped once the fragment view is gone",
            R.id.personalid_phone_fragment,
            navController.currentDestination!!.id,
        )
    }

    @Test
    fun `error response arriving after the fragment view is destroyed is dropped`() {
        setupFragmentForRequest()
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(403)
                .setBody("""{"error_code": "PHONE_NOT_VALIDATED"}"""),
        )

        clickContinueButton()
        destroyFragmentView()

        drainHttp()

        assertEquals(
            "Navigation should be skipped once the fragment view is gone",
            R.id.personalid_phone_fragment,
            navController.currentDestination!!.id,
        )
    }

    @Test
    fun `start configuration error is cleared on retry`() {
        setupFragmentForRequest()
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(500)
                .setBody("Internal Server Error"),
        )
        clickContinueButton()
        drainHttp()

        val errorView = fragment.view!!.findViewById<TextView>(R.id.personalid_phone_error)
        assertEquals("Error should be visible after first request", View.VISIBLE, errorView.visibility)

        mockWebServer.enqueue(createSuccessResponse())
        clickContinueButton()

        assertEquals("Error should be cleared on retry", View.GONE, errorView.visibility)
        assertEquals("Error text should be empty on retry", "", errorView.text.toString())
    }

    @Test
    fun `start configuration success without a token shows configuration failure`() {
        setupFragmentForRequest()
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(200)
                .setBody("""{"failure_code": "UNSUPPORTED_COUNTRY"}"""),
        )

        clickContinueButton()
        drainHttp()

        assertConfigurationFailureMessageShown()
    }

    @Test
    fun `start configuration integrity error with a subcode shows configuration failure`() {
        setupFragmentForRequest()
        mockWebServer.enqueue(
            MockResponse()
                .setResponseCode(400)
                .setBody("""{"error_code": "INTEGRITY_ERROR", "error_sub_code": "DEVICE_INTEGRITY_ERROR"}"""),
        )

        clickContinueButton()
        drainHttp()

        assertConfigurationFailureMessageShown()
    }

    @Test
    fun `keyboard enter with all requirements met starts configuration`() {
        setupFragmentForRequest()
        mockWebServer.enqueue(createSuccessResponse())

        pressEnterOnPhoneInput()

        val request = mockWebServer.takeRequest(5, TimeUnit.SECONDS)
        assertNotNull("Enter should send the start_configuration request", request)
        assertEquals("/users/start_configuration", request!!.path)
    }

    @Test
    fun `keyboard enter without requirements met sends nothing`() {
        pressEnterOnPhoneInput()

        assertNull(
            "Enter should not send a request when requirements are unmet",
            mockWebServer.takeRequest(500, TimeUnit.MILLISECONDS),
        )
    }

    // ========== Helper Methods ==========

    private fun pressEnterOnPhoneInput() {
        val phoneInput = fragment.view!!.findViewById<EditText>(R.id.connect_primary_phone_input)
        phoneInput.onEditorAction(EditorInfo.IME_ACTION_DONE)
        ShadowLooper.idleMainLooper()
    }

    private fun assertConfigurationFailureMessageShown() {
        assertEquals(
            "Should navigate to message display screen",
            R.id.personalid_message_display,
            navController.currentDestination!!.id,
        )
        assertEquals(
            activity.getString(R.string.personalid_configuration_process_failed_subtitle),
            navController.currentBackStackEntry!!.arguments!!.getString("message"),
        )
    }

    private fun destroyFragmentView() {
        activity.runOnUiThread {
            navHostFragment.childFragmentManager
                .beginTransaction()
                .remove(fragment)
                .commitNow()
        }
        ShadowLooper.idleMainLooper()
    }

    private fun setupFragmentForRequest() {
        val phoneInput = fragment.view!!.findViewById<EditText>(R.id.connect_primary_phone_input)
        phoneInput.setText("9876543210")

        val countryCodeInput = fragment.view!!.findViewById<EditText>(R.id.countryCode)
        countryCodeInput.setText("+91")

        val consentCheckbox = fragment.view!!.findViewById<CheckBox>(R.id.connect_consent_check)
        consentCheckbox!!.isChecked = true

        val continueButton = fragment.view!!.findViewById<Button>(R.id.personalid_phone_continue_button)
        fragment.onLocationResult(mockLocation)

        assertTrue(
            "Continue button should be enabled with all requirements",
            continueButton!!.isEnabled,
        )
    }

    private fun clickContinueButton() {
        val continueButton = fragment.view!!.findViewById<Button>(R.id.personalid_phone_continue_button)
        continueButton!!.performClick()
    }

    private fun createSuccessResponse(): MockResponse =
        MockResponse()
            .setResponseCode(200)
            .setBody(
                """
                {
                    "token": "test_token_123",
                    "required_lock": "biometric",
                    "demo_user": false,
                    "account_exists": false
                }
                """.trimIndent(),
            )
}
