package org.commcare.personalid.messaging

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.commcare.personalid.messaging.PersonalIdMessagingPreferences.AttachmentAutoDownload
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdMessagingPreferencesTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        PersonalIdMessagingPreferences.clear(context)
    }

    @Test
    fun `attachments download automatically on any network by default`() {
        assertEquals(AttachmentAutoDownload.ANY_NETWORK, PersonalIdMessagingPreferences.getAttachmentAutoDownload(context))
        assertTrue(PersonalIdMessagingPreferences.isAutomaticDownloadEnabled(context))
    }

    @Test
    fun `chosen setting is remembered`() {
        PersonalIdMessagingPreferences.setAttachmentAutoDownload(context, AttachmentAutoDownload.LARGE_ON_WIFI_ONLY)

        assertEquals(AttachmentAutoDownload.LARGE_ON_WIFI_ONLY, PersonalIdMessagingPreferences.getAttachmentAutoDownload(context))
    }

    @Test
    fun `manual only turns automatic download off`() {
        PersonalIdMessagingPreferences.setAttachmentAutoDownload(context, AttachmentAutoDownload.MANUAL_ONLY)

        assertFalse(PersonalIdMessagingPreferences.isAutomaticDownloadEnabled(context))
    }

    @Test
    fun `clearing returns to the default`() {
        PersonalIdMessagingPreferences.setAttachmentAutoDownload(context, AttachmentAutoDownload.MANUAL_ONLY)

        PersonalIdMessagingPreferences.clear(context)

        assertEquals(AttachmentAutoDownload.ANY_NETWORK, PersonalIdMessagingPreferences.getAttachmentAutoDownload(context))
    }
}
