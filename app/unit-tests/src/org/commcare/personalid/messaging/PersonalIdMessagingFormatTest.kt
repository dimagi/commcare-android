package org.commcare.personalid.messaging

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PersonalIdMessagingFormatTest {
    @Test
    fun `messages with no format, or the gallery under any of its names, are shown as the attachment list`() {
        for (format in listOf(null, "", "attachment", "gallery", "media-gallery")) {
            assertTrue("$format", PersonalIdMessagingFormat.isShownAsGallery(format))
            assertTrue("$format", PersonalIdMessagingFormat.canShow(format))
        }
    }

    @Test
    fun `an unknown media format falls back to the attachment list`() {
        assertTrue(PersonalIdMessagingFormat.isShownAsGallery("media-carousel"))
        assertTrue(PersonalIdMessagingFormat.canShow("media-carousel"))
    }

    @Test
    fun `card-html is shown, but not as the attachment list`() {
        assertTrue(PersonalIdMessagingFormat.canShow("card-html"))
        assertFalse(PersonalIdMessagingFormat.isShownAsGallery("card-html"))
    }

    @Test
    fun `any other format needs a newer app`() {
        for (format in listOf("card-quiz", "markdown", "media", "Gallery", "CARD-HTML", "null")) {
            assertFalse("$format", PersonalIdMessagingFormat.canShow(format))
        }
    }
}
