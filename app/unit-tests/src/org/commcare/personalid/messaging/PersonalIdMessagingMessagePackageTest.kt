package org.commcare.personalid.messaging

import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState.AVAILABLE
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState.DOWNLOADING
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState.EXPIRED
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState.FAILED
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState.QUEUED
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState.REQUESTED
import org.commcare.android.database.connect.models.ConnectMessagingAttachmentState.WAITING
import org.junit.Assert.assertEquals
import org.junit.Test

class PersonalIdMessagingMessagePackageTest {
    @Test
    fun `message without attachments is complete`() {
        assertEquals(AVAILABLE, PersonalIdMessagingMessagePackage.stateOf(emptyList()))
    }

    @Test
    fun `message is complete only once every attachment is available`() {
        assertEquals(AVAILABLE, PersonalIdMessagingMessagePackage.stateOf(listOf(AVAILABLE, AVAILABLE)))
        assertEquals(QUEUED, PersonalIdMessagingMessagePackage.stateOf(listOf(AVAILABLE, QUEUED)))
    }

    @Test
    fun `any expired attachment means the message can no longer be shown`() {
        assertEquals(EXPIRED, PersonalIdMessagingMessagePackage.stateOf(listOf(AVAILABLE, DOWNLOADING, EXPIRED)))
    }

    @Test
    fun `a download in progress or about to start outranks a failed part`() {
        assertEquals(DOWNLOADING, PersonalIdMessagingMessagePackage.stateOf(listOf(FAILED, DOWNLOADING)))
        assertEquals(DOWNLOADING, PersonalIdMessagingMessagePackage.stateOf(listOf(FAILED, REQUESTED)))
    }

    @Test
    fun `a failed part with nothing in progress fails the message`() {
        assertEquals(FAILED, PersonalIdMessagingMessagePackage.stateOf(listOf(AVAILABLE, FAILED, WAITING)))
        assertEquals(FAILED, PersonalIdMessagingMessagePackage.stateOf(listOf(FAILED, QUEUED)))
    }

    @Test
    fun `parts not being downloaded leave the message ready to download`() {
        assertEquals(WAITING, PersonalIdMessagingMessagePackage.stateOf(listOf(AVAILABLE, WAITING)))
        assertEquals(QUEUED, PersonalIdMessagingMessagePackage.stateOf(listOf(WAITING, QUEUED)))
    }
}
