package org.commcare.fragments.personalId

import android.view.View
import android.widget.Button
import android.widget.CheckBox
import android.widget.EditText
import android.widget.TextView
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.dalvik.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Unit tests for PersonalIdPhoneFragment using Robolectric to test actual fragment UI and behavior.
 * Tests the real fragment instantiation and UI state changes.
 */
@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdPhoneFragmentTest : BasePersonalIdPhoneFragmentTest() {
    // ========== UI Initial State Tests ==========

    @Test
    fun `continue button starts disabled`() {
        val continueButton = fragment.view?.findViewById<Button>(R.id.personalid_phone_continue_button)
        assertFalse("Continue button should be disabled initially", continueButton!!.isEnabled)
    }

    @Test
    fun `phone input starts empty`() {
        val phoneInput = fragment.view?.findViewById<EditText>(R.id.connect_primary_phone_input)
        assertTrue("Phone input should be empty at start", phoneInput!!.text.toString().isEmpty())
    }

    @Test
    fun `consent checkbox starts unchecked`() {
        val consentCheckbox = fragment.view?.findViewById<CheckBox>(R.id.connect_consent_check)
        assertFalse("Consent checkbox should be unchecked at start", consentCheckbox!!.isChecked)
    }

    @Test
    fun `country code starts set`() {
        val countryCode = fragment.view?.findViewById<EditText>(R.id.countryCode)
        assertTrue("Country code should start with +", countryCode!!.text.toString().startsWith("+"))
    }

    @Test
    fun `country code is filled in from the locale`() {
        // Robolectric default locale is en_US, so country code should be +1
        val countryCode = fragment.view?.findViewById<EditText>(R.id.countryCode)
        assertEquals("+1", countryCode!!.text.toString())
    }

    @Test
    fun `location tooltip starts hidden`() {
        val tooltipGroup = fragment.view?.findViewById<View>(R.id.group_tooltip)
        assertEquals("Tooltip should be invisible at start", View.GONE, tooltipGroup!!.visibility)
    }

    // ==========  Input Tests ==========

    @Test
    fun `phone input updates the continue button state`() {
        // Arrange
        val phoneInput = fragment.view?.findViewById<EditText>(R.id.connect_primary_phone_input)
        val continueButton = fragment.view?.findViewById<Button>(R.id.personalid_phone_continue_button)

        // Act - Enter text
        activity.runOnUiThread {
            phoneInput?.setText("1234567890")
        }
        ShadowLooper.idleMainLooper()

        // Assert - Button should still be disabled (need consent + location)
        assertFalse("Button should remain disabled without all requirements", continueButton!!.isEnabled)
    }

    @Test
    fun `checking the consent checkbox updates the state`() {
        // Arrange
        val consentCheckbox = fragment.view?.findViewById<CheckBox>(R.id.connect_consent_check)
        val continueButton = fragment.view?.findViewById<Button>(R.id.personalid_phone_continue_button)

        // Act
        activity.runOnUiThread {
            consentCheckbox?.isChecked = true
        }
        ShadowLooper.idleMainLooper()

        // Assert
        assertTrue("Checkbox should be checked", consentCheckbox!!.isChecked)
        // Button still disabled - need valid phone + location
        assertFalse("Button should remain disabled without phone and location", continueButton!!.isEnabled)
    }

    // ========== Location Callback Tests ==========

    @Test
    fun `location callback updates the tooltip`() {
        // Act
        activity.runOnUiThread {
            fragment.onLocationResult(mockLocation)
        }
        ShadowLooper.idleMainLooper()

        // Assert - Tooltip should be visible
        val tooltipGroup = fragment.view?.findViewById<View>(R.id.group_tooltip)
        assertEquals("Tooltip should be visible", View.VISIBLE, tooltipGroup!!.visibility)
    }

    @Test
    fun `location callback toggles the button once all requirements are met`() {
        // Arrange
        val continueButton = fragment.view?.findViewById<Button>(R.id.personalid_phone_continue_button)
        val phoneInput = fragment.view?.findViewById<EditText>(R.id.connect_primary_phone_input)
        val countryCode = fragment.view?.findViewById<EditText>(R.id.countryCode)
        val consentCheckbox = fragment.view?.findViewById<CheckBox>(R.id.connect_consent_check)

        // Set phone and consent first
        activity.runOnUiThread {
            countryCode?.setText("+91") // Set India country code
            phoneInput?.setText("9876543210")
            consentCheckbox?.isChecked = true
        }
        ShadowLooper.idleMainLooper()

        assertFalse("Button should be disable without location", continueButton!!.isEnabled)

        // Act - Add location (final requirement)
        activity.runOnUiThread {
            fragment.onLocationResult(mockLocation)
        }
        ShadowLooper.idleMainLooper()

        // Assert - Now with all requirements, button should be enabled
        assertTrue("Button should be enabled with all requirements", continueButton!!.isEnabled)

        // Act - Disable location service
        activity.runOnUiThread {
            fragment.onLocationServiceChange(false)
        }
        ShadowLooper.idleMainLooper()

        // Assert - Button should now be disabled again
        assertFalse("Button should be disabled when location service is off", continueButton.isEnabled)
    }

    @Test
    fun `disabled location service shows the no location found tooltip`() {
        activity.runOnUiThread {
            fragment.onLocationResult(mockLocation)
            fragment.onLocationServiceChange(false)
        }
        ShadowLooper.idleMainLooper()

        val tooltipGroup = fragment.view?.findViewById<View>(R.id.group_tooltip)
        assertEquals("Tooltip group should be visible", View.VISIBLE, tooltipGroup!!.visibility)
        val locationText = fragment.view?.findViewById<TextView>(R.id.tv_location)
        assertEquals(
            activity.getString(R.string.personalid_no_location_found),
            locationText!!.text.toString(),
        )
    }

    // ========== Tooltip Info Tests ==========

    @Test
    fun `location info button toggles the tooltip info`() {
        val infoButton = fragment.view?.findViewById<View>(R.id.iv_location_info)
        val tooltipInfoGroup = fragment.view?.findViewById<View>(R.id.group_tooltip_info)
        assertEquals("Tooltip info should be hidden initially", View.GONE, tooltipInfoGroup!!.visibility)

        infoButton!!.performClick()
        ShadowLooper.idleMainLooper()
        assertEquals("Tooltip info should show after click", View.VISIBLE, tooltipInfoGroup.visibility)

        infoButton.performClick()
        ShadowLooper.idleMainLooper()
        assertEquals("Tooltip info should hide after second click", View.GONE, tooltipInfoGroup.visibility)
    }

    @Test
    fun `tapping outside hides the tooltip info`() {
        val infoButton = fragment.view?.findViewById<View>(R.id.iv_location_info)
        val tooltipInfoGroup = fragment.view?.findViewById<View>(R.id.group_tooltip_info)
        val firstLayout = fragment.view?.findViewById<View>(R.id.firstLayout)

        infoButton!!.performClick()
        firstLayout!!.performClick()
        ShadowLooper.idleMainLooper()

        assertEquals("Tooltip info should hide on outside tap", View.GONE, tooltipInfoGroup!!.visibility)
    }

    // ========== Complete Flow with all inputs ==========

    @Test
    fun `missing consent keeps the button disabled`() {
        // Arrange
        val continueButton = fragment.view?.findViewById<Button>(R.id.personalid_phone_continue_button)
        val phoneInput = fragment.view?.findViewById<EditText>(R.id.connect_primary_phone_input)

        // Act - Set phone and location but no consent
        activity.runOnUiThread {
            phoneInput?.setText("9876543210")
            fragment.onLocationResult(mockLocation)
            // No consent checked
        }
        ShadowLooper.idleMainLooper()

        // Assert
        assertFalse("Button should be disabled without consent", continueButton!!.isEnabled)
    }

    @Test
    fun `invalid phone number keeps the button disabled`() {
        // Arrange
        val continueButton = fragment.view?.findViewById<Button>(R.id.personalid_phone_continue_button)
        val phoneInput = fragment.view?.findViewById<EditText>(R.id.connect_primary_phone_input)
        val consentCheckbox = fragment.view?.findViewById<CheckBox>(R.id.connect_consent_check)

        // Act - Set invalid phone + consent + location
        activity.runOnUiThread {
            phoneInput?.setText("123") // Too short
            consentCheckbox?.isChecked = true
            fragment.onLocationResult(mockLocation)
        }
        ShadowLooper.idleMainLooper()

        // Assert
        assertFalse("Button should be disabled with invalid phone", continueButton!!.isEnabled)
    }
}
