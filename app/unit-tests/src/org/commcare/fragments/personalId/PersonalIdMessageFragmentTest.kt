package org.commcare.fragments.personalId

import android.app.Activity
import android.content.Intent
import android.location.LocationManager
import android.net.Uri
import android.os.Bundle
import android.provider.Settings
import android.view.View
import android.widget.TextView
import androidx.activity.ComponentDialog
import androidx.annotation.IdRes
import androidx.core.content.getSystemService
import androidx.lifecycle.ViewModelProvider
import androidx.navigation.NavController
import androidx.navigation.fragment.NavHostFragment
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.google.android.material.button.MaterialButton
import org.commcare.CommCareTestApplication
import org.commcare.activities.connect.viewmodel.PersonalIdSessionDataViewModel
import org.commcare.android.database.connect.models.PersonalIdSessionData
import org.commcare.android.util.runTeardownSteps
import org.commcare.connect.ConnectConstants
import org.commcare.dalvik.R
import org.commcare.utils.MockAndroidKeyStoreProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowLooper

/**
 * Tests [PersonalIdMessageFragment] as a sheet over the phone page, opened through the real
 * PersonalID nav graph.
 */
@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdMessageFragmentTest : BasePersonalIdConfigurationTest<PersonalIdPhoneFragment>() {
    private val hostNavController: NavController get() = navHostFragment.navController

    private val messageSheet: PersonalIdMessageFragment
        get() =
            navHostFragment.childFragmentManager.fragments
                .filterIsInstance<PersonalIdMessageFragment>()
                .single()

    private val titleView: TextView get() = findView(R.id.connect_message_title)

    private val messageView: TextView get() = findView(R.id.connect_message_message)

    private val firstButton: MaterialButton get() = findView(R.id.connect_message_button)

    private val secondButton: MaterialButton get() = findView(R.id.connect_message_button2)

    @Before
    override fun setUp() {
        MockAndroidKeyStoreProvider.registerProvider()
        super.setUp()
    }

    @After
    override fun tearDown() {
        runTeardownSteps(
            { activityController.pause().stop().destroy() },
            { MockAndroidKeyStoreProvider.deregisterProvider() },
            { super.tearDown() },
        )
    }

    // ========== Content ==========

    @Test
    fun `shows the title, message and button text it was given`() {
        openMessageSheet()

        assertEquals(TITLE, titleView.text.toString())
        assertEquals(MESSAGE, messageView.text.toString())
        assertEquals(BUTTON_TEXT, firstButton.text.toString())
        assertEquals(View.VISIBLE, firstButton.visibility)
    }

    @Test
    fun `uses the bottom sheet dialog theme`() {
        openMessageSheet()

        assertEquals(
            com.google.android.material.R.style.ThemeOverlay_MaterialComponents_BottomSheetDialog,
            messageSheet.theme,
        )
    }

    @Test
    fun `second button is hidden without text for it`() {
        openMessageSheet(secondButtonText = null)

        assertEquals(View.GONE, secondButton.visibility)
    }

    @Test
    fun `second button is hidden when its text is empty`() {
        openMessageSheet(secondButtonText = "")

        assertEquals(View.GONE, secondButton.visibility)
    }

    @Test
    fun `second button shows its text`() {
        openMessageSheet(secondButtonText = SECOND_BUTTON_TEXT)

        assertEquals(View.VISIBLE, secondButton.visibility)
        assertEquals(SECOND_BUTTON_TEXT, secondButton.text.toString())
        assertEquals(BUTTON_TEXT, firstButton.text.toString())
    }

    @Test
    fun `opens and closes without session data`() {
        bootActivity()
        ViewModelProvider(activity)[PersonalIdSessionDataViewModel::class.java].let {
            assertNull(it.personalIdSessionData)
        }
        showMessageSheet(messageArguments(callingClass = UNHANDLED_CALLING_CLASS))

        clickButton(firstButton)

        assertSheetClosedToPhonePage()
    }

    // ========== Cancelling ==========

    @Test
    fun `back closes a cancellable sheet without finishing the activity`() {
        openMessageSheet(isCancellable = true)

        pressBack()

        assertSheetClosedToPhonePage()
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `tapping outside closes a cancellable sheet`() {
        openMessageSheet(isCancellable = true)

        tapOutside()

        assertSheetClosedToPhonePage()
    }

    @Test
    fun `sheet is cancellable when the argument is left out`() {
        openMessageSheet(isCancellable = null)

        assertTrue(messageSheet.isCancelable)
    }

    @Test
    fun `back and tapping outside leave a non-cancellable sheet open`() {
        openMessageSheet(isCancellable = false)

        pressBack()
        tapOutside()

        assertFalse(messageSheet.isCancelable)
        assertSheetOpen()
    }

    // ========== Buttons, by calling class ==========

    @Test
    fun `registration success finishes the activity with an OK result`() {
        openMessageSheet(callingClass = ConnectConstants.PERSONALID_REGISTRATION_SUCCESS)

        clickButton(firstButton)

        assertActivityFinishedWith(Activity.RESULT_OK)
    }

    @Test
    fun `recovery success finishes the activity with an OK result`() {
        openMessageSheet(callingClass = ConnectConstants.PERSONALID_RECOVERY_SUCCESS)

        clickButton(firstButton)

        assertActivityFinishedWith(Activity.RESULT_OK)
    }

    @Test
    fun `second button does the same as the first`() {
        openMessageSheet(
            callingClass = ConnectConstants.PERSONALID_RECOVERY_SUCCESS,
            secondButtonText = SECOND_BUTTON_TEXT,
        )

        clickButton(secondButton)

        assertActivityFinishedWith(Activity.RESULT_OK)
    }

    @Test
    fun `configuration failure finishes the activity without an OK result`() {
        openMessageSheet(callingClass = ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_FAILED)

        clickButton(firstButton)

        assertActivityFinishedWith(Activity.RESULT_CANCELED)
    }

    @Test
    fun `locked account finishes the activity without an OK result`() {
        openMessageSheet(callingClass = ConnectConstants.PERSONALID_RECOVERY_ACCOUNT_LOCKED)

        clickButton(firstButton)

        assertActivityFinishedWith(Activity.RESULT_CANCELED)
    }

    @Test
    fun `biometric enrollment failure opens security settings and stays open`() {
        openMessageSheet(callingClass = ConnectConstants.PERSONALID_BIOMETRIC_ENROLL_FAIL)
        clearStartedActivities()

        clickButton(firstButton)

        assertEquals(Settings.ACTION_SECURITY_SETTINGS, nextStartedActivity()?.action)
        assertSheetOpen()
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `wrong backup code goes to the backup code page and keeps the account`() {
        openMessageSheet(callingClass = ConnectConstants.PERSONALID_RECOVERY_WRONG_BACKUPCODE)

        clickButton(firstButton)

        assertOnBackupCodePage()
        assertEquals(true, currentSessionData().accountExists)
    }

    @Test
    fun `orphaned account goes to the backup code page as a new account`() {
        openMessageSheet(callingClass = ConnectConstants.PERSONALID_RECOVERY_ACCOUNT_ORPHANED)

        clickButton(firstButton)

        assertOnBackupCodePage()
        assertEquals(false, currentSessionData().accountExists)
    }

    @Test
    fun `location failure opens the app's settings when location is on, then finishes`() {
        openMessageSheet(callingClass = ConnectConstants.PERSONALID_LOCATION_PERMISSION_FAILURE)
        setLocationEnabled(true)
        clearStartedActivities()

        clickButton(firstButton)

        val settingsIntent = nextStartedActivity()
        assertEquals(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, settingsIntent?.action)
        assertEquals(Uri.fromParts("package", activity.packageName, null), settingsIntent?.data)
        assertEquals(R.id.personalid_phone_fragment, hostNavController.currentDestination?.id)
        assertActivityFinishedWith(Activity.RESULT_CANCELED)
    }

    @Test
    fun `location failure opens location settings when location is off, then finishes`() {
        openMessageSheet(callingClass = ConnectConstants.PERSONALID_LOCATION_PERMISSION_FAILURE)
        setLocationEnabled(false)
        clearStartedActivities()

        clickButton(firstButton)

        assertEquals(Settings.ACTION_LOCATION_SOURCE_SETTINGS, nextStartedActivity()?.action)
        assertEquals(R.id.personalid_phone_fragment, hostNavController.currentDestination?.id)
        assertActivityFinishedWith(Activity.RESULT_CANCELED)
    }

    @Test
    fun `configuration warning closes the sheet and stays in the activity`() {
        openMessageSheet(callingClass = ConnectConstants.PERSONALID_DEVICE_CONFIGURATION_ISSUE_WARNING)

        clickButton(firstButton)

        assertSheetClosedToPhonePage()
        assertFalse(activity.isFinishing)
    }

    @Test
    fun `unhandled calling class closes the sheet and stays in the activity`() {
        openMessageSheet(callingClass = UNHANDLED_CALLING_CLASS)

        clickButton(firstButton)

        assertSheetClosedToPhonePage()
        assertFalse(activity.isFinishing)
    }

    // ========== Recreation ==========

    @Test
    fun `keeps its content, cancellability and action when the activity is recreated`() {
        openMessageSheet(
            callingClass = ConnectConstants.PERSONALID_RECOVERY_SUCCESS,
            secondButtonText = SECOND_BUTTON_TEXT,
            isCancellable = false,
        )

        recreateActivity()

        assertEquals(TITLE, titleView.text.toString())
        assertEquals(MESSAGE, messageView.text.toString())
        assertEquals(BUTTON_TEXT, firstButton.text.toString())
        assertEquals(View.VISIBLE, secondButton.visibility)
        assertEquals(SECOND_BUTTON_TEXT, secondButton.text.toString())
        assertFalse(messageSheet.isCancelable)

        clickButton(firstButton)

        assertActivityFinishedWith(Activity.RESULT_OK)
    }

    // ========== Helpers ==========

    private fun openMessageSheet(
        callingClass: Int = UNHANDLED_CALLING_CLASS,
        secondButtonText: String? = null,
        isCancellable: Boolean? = false,
    ) {
        bootActivityAndSeedSession(
            PersonalIdSessionData(
                requiredLock = PersonalIdSessionData.PIN,
                demoUser = false,
                accountExists = true,
            ),
        )
        showMessageSheet(messageArguments(callingClass, secondButtonText, isCancellable))
    }

    private fun messageArguments(
        callingClass: Int,
        secondButtonText: String? = null,
        isCancellable: Boolean? = false,
    ) = Bundle().apply {
        putString("title", TITLE)
        putString("message", MESSAGE)
        putInt("callingClass", callingClass)
        putString("buttonText", BUTTON_TEXT)
        putString("button2Text", secondButtonText)
        isCancellable?.let { putBoolean("isCancellable", it) }
    }

    private fun showMessageSheet(arguments: Bundle) {
        assertEquals(R.id.personalid_phone_fragment, hostNavController.currentDestination?.id)
        hostNavController.navigate(R.id.personalid_message_display, arguments)
        ShadowLooper.idleMainLooper()
        assertSheetOpen()
    }

    private fun recreateActivity() {
        activityController.recreate()
        activity = activityController.get()
        navHostFragment =
            activity.supportFragmentManager
                .findFragmentById(R.id.nav_host_fragment_connectid) as NavHostFragment
        ShadowLooper.idleMainLooper()
    }

    private fun clickButton(button: MaterialButton) {
        button.performClick()
        ShadowLooper.idleMainLooper()
    }

    private fun pressBack() {
        (messageSheet.requireDialog() as ComponentDialog).onBackPressedDispatcher.onBackPressed()
        ShadowLooper.idleMainLooper()
    }

    private fun tapOutside() {
        messageSheet
            .requireDialog()
            .findViewById<View>(com.google.android.material.R.id.touch_outside)
            .performClick()
        ShadowLooper.idleMainLooper()
    }

    private fun setLocationEnabled(enabled: Boolean) {
        val locationManager = shadowOf(activity.getSystemService<LocationManager>())
        locationManager.setProviderEnabled(LocationManager.GPS_PROVIDER, enabled)
        locationManager.setProviderEnabled(LocationManager.NETWORK_PROVIDER, enabled)
    }

    private fun clearStartedActivities() = shadowOf(activity).clearNextStartedActivities()

    private fun nextStartedActivity(): Intent? = shadowOf(activity).nextStartedActivity

    private fun currentSessionData(): PersonalIdSessionData =
        ViewModelProvider(activity)[PersonalIdSessionDataViewModel::class.java].personalIdSessionData

    private fun assertSheetOpen() {
        assertEquals(R.id.personalid_message_display, hostNavController.currentDestination?.id)
        assertTrue(messageSheet.requireDialog().isShowing)
    }

    private fun assertSheetClosedToPhonePage() {
        assertEquals(R.id.personalid_phone_fragment, hostNavController.currentDestination?.id)
        assertNoMessageSheet()
    }

    private fun assertOnBackupCodePage() {
        assertEquals(R.id.personalid_backup_code, hostNavController.currentDestination?.id)
        assertNoMessageSheet()
        assertFalse(activity.isFinishing)
    }

    private fun assertNoMessageSheet() {
        assertTrue(
            navHostFragment.childFragmentManager.fragments
                .none { it is PersonalIdMessageFragment },
        )
    }

    private fun assertActivityFinishedWith(resultCode: Int) {
        assertTrue(activity.isFinishing)
        assertEquals(resultCode, shadowOf(activity).resultCode)
    }

    private fun <T : View> findView(
        @IdRes id: Int,
    ): T = messageSheet.requireView().findViewById(id)

    companion object {
        private const val TITLE = "Test title"
        private const val MESSAGE = "Test message"
        private const val BUTTON_TEXT = "First"
        private const val SECOND_BUTTON_TEXT = "Second"
        private const val UNHANDLED_CALLING_CLASS = -1
    }
}
