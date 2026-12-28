package org.commcare.personalid.messaging

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.personalid.messaging.PersonalIdMessageCardSupportReport.DeviceSupport
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdMessageCardSupportReportTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val support = DeviceSupport(true, true, "com.google.android.webview", "141")
    private val reported = mutableListOf<DeviceSupport>()

    @Before
    fun clearPreferences() {
        context
            .getSharedPreferences(PersonalIdMessageCardProfiles.PREFERENCES, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .commit()
    }

    @Test
    fun `a PersonalID user's device is reported once`() {
        report(personalIdUser = true)
        report(personalIdUser = true)

        assertEquals(listOf(support), reported)
    }

    @Test
    fun `a device without a PersonalID user is not reported until it has one`() {
        report(personalIdUser = false)
        assertEquals(emptyList<DeviceSupport>(), reported)

        report(personalIdUser = true)
        assertEquals(listOf(support), reported)
    }

    @Test
    fun `a failed check is tried again at the next start`() {
        PersonalIdMessageCardSupportReport.reportIfDue(context, { true }, { throw IllegalStateException("No WebView provider") }) {
            reported += it
        }

        report(personalIdUser = true)

        assertEquals(listOf(support), reported)
    }

    private fun report(personalIdUser: Boolean) {
        PersonalIdMessageCardSupportReport.reportIfDue(context, { personalIdUser }, { support }) { reported += it }
    }
}
