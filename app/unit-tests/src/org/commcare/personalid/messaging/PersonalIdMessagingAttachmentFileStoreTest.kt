package org.commcare.personalid.messaging

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.commcare.CommCareTestApplication
import org.junit.After
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.annotation.Config
import java.io.File

@Config(application = CommCareTestApplication::class)
@RunWith(AndroidJUnit4::class)
class PersonalIdMessagingAttachmentFileStoreTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    @After
    fun tearDown() {
        PersonalIdMessagingAttachmentFileStore.deleteAll(context)
    }

    @Test
    fun `write stores the contents under the attachment id and leaves no partial file`() {
        val contents = byteArrayOf(1, 2, 3)

        PersonalIdMessagingAttachmentFileStore.write(context, "attachment-1", contents)

        val directory = PersonalIdMessagingAttachmentFileStore.directory(context)
        assertArrayEquals(contents, PersonalIdMessagingAttachmentFileStore.fileFor(context, "attachment-1").readBytes())
        assertFalse(File(directory, "attachment-1.part").exists())
    }

    @Test
    fun `write replaces an existing file for the same attachment`() {
        PersonalIdMessagingAttachmentFileStore.write(context, "attachment-1", byteArrayOf(1))

        PersonalIdMessagingAttachmentFileStore.write(context, "attachment-1", byteArrayOf(2, 2))

        assertArrayEquals(byteArrayOf(2, 2), PersonalIdMessagingAttachmentFileStore.fileFor(context, "attachment-1").readBytes())
    }

    @Test
    fun `deleteAll removes the attachment directory`() {
        PersonalIdMessagingAttachmentFileStore.write(context, "attachment-1", byteArrayOf(1))
        assertTrue(PersonalIdMessagingAttachmentFileStore.directory(context).exists())

        PersonalIdMessagingAttachmentFileStore.deleteAll(context)

        assertFalse(PersonalIdMessagingAttachmentFileStore.directory(context).exists())
    }
}
