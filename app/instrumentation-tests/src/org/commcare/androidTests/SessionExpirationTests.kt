package org.commcare.androidTests

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.filters.LargeTest
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.Until
import org.commcare.AppUtils
import org.commcare.annotations.BrowserstackTests
import org.commcare.dalvik.test.BuildConfig
import org.commcare.utils.InstrumentationUtility
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
@LargeTest
@BrowserstackTests
class SessionExpirationTests : BaseTest() {
    companion object {
        const val CCZ_NAME = "session_expiration_test.ccz"
        const val APP_NAME = "Session Expiration Test"
    }

    @Before
    fun setup() {
        installApp(APP_NAME, CCZ_NAME)
        InstrumentationUtility.login("test_session_1", "123")
    }

    @After
    fun closeNotificationShade() {
        UiDevice.getInstance(InstrumentationRegistry.getInstrumentation()).executeShellCommand("cmd statusbar collapse")
    }

    @Test
    fun testRestoreUser() {
        val uiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
        uiDevice.openNotification()
        if (BuildConfig.DEBUG || AppUtils.getInstalledAppRecords().size <= 1) {
            uiDevice.wait(Until.hasObject(By.textStartsWith("Logged Into Commcare")), 5000)
        } else {
            uiDevice.wait(Until.hasObject(By.textStartsWith("Logged Into $APP_NAME")), 5000)
        }
        uiDevice.findObject(By.textStartsWith("Session Expires:")).click()
        uiDevice.wait(Until.hasObject(By.textStartsWith("Welcome")), 45000)

        // after the user is logged out, verifies the login expired notification
        uiDevice.openNotification()
        uiDevice.wait(Until.hasObject(By.textEndsWith("Login Expire")), 1000)

        // Dismiss the notification drawer by going back
        uiDevice.pressBack()
    }
}
