package org.commcare.personalid.messaging

import org.commcare.dalvik.R
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.UUID

class PersonalIdMessageCardSupportTest {
    private val messageId = UUID.randomUUID().toString()

    @Test
    fun `only card-html is a card`() {
        assertTrue(PersonalIdMessageCardSupport.isCard("card-html"))
        assertFalse(PersonalIdMessageCardSupport.isCard("attachment"))
        assertFalse(PersonalIdMessageCardSupport.isCard(null))
    }

    @Test
    fun `a card with an entry point on a capable device is shown`() {
        assertNull(PersonalIdMessageCardSupport.unavailableNotice(messageId, listOf("index.html", "data.json"), true))
    }

    @Test
    fun `S10 a device that cannot sandbox cards gets the device notice`() {
        assertEquals(
            R.string.connect_messaging_card_unsupported_device,
            PersonalIdMessageCardSupport.unavailableNotice(messageId, listOf("index.html"), false),
        )
    }

    @Test
    fun `a card without index html cannot be shown`() {
        assertEquals(
            R.string.connect_messaging_card_missing_entry,
            PersonalIdMessageCardSupport.unavailableNotice(messageId, listOf("card.html", "style.css"), true),
        )
    }

    @Test
    fun `S11 a card that stopped stays stopped`() {
        PersonalIdMessageCardSupport.markStopped(messageId)

        assertEquals(
            R.string.connect_messaging_card_stopped,
            PersonalIdMessageCardSupport.unavailableNotice(messageId, listOf("index.html"), true),
        )
    }
}
