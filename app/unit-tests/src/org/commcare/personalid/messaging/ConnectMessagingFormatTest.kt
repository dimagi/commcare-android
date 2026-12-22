package org.commcare.personalid.messaging

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ConnectMessagingFormatTest {
    @Test
    fun `messages with no format, or the gallery under any of its names, are shown as the attachment list`() {
        for (format in listOf(null, "", "attachment", "gallery", "media-gallery")) {
            assertTrue("$format", ConnectMessagingFormat.isShownAsGallery(format))
            assertTrue("$format", ConnectMessagingFormat.canShow(format))
        }
    }

    @Test
    fun `an unknown media format falls back to the attachment list`() {
        assertTrue(ConnectMessagingFormat.isShownAsGallery("media-carousel"))
        assertTrue(ConnectMessagingFormat.canShow("media-carousel"))
    }

    @Test
    fun `card-html is shown, but not as the attachment list`() {
        assertTrue(ConnectMessagingFormat.canShow("card-html"))
        assertFalse(ConnectMessagingFormat.isShownAsGallery("card-html"))
    }

    @Test
    fun `any other format needs a newer app`() {
        for (format in listOf("card-quiz", "markdown", "media", "Gallery", "CARD-HTML", "null")) {
            assertFalse("$format", ConnectMessagingFormat.canShow(format))
        }
    }
}
