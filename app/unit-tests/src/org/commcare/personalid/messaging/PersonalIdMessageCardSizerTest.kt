package org.commcare.personalid.messaging

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class PersonalIdMessageCardSizerTest {
    @Test
    fun `a card is as wide as the bubble on a phone`() {
        assertEquals(840, PersonalIdMessageCardSizer.widthPx(840, DENSITY))
    }

    @Test
    fun `a card stops at 480dp on a wide screen`() {
        assertEquals(1260, PersonalIdMessageCardSizer.widthPx(2000, DENSITY))
    }

    @Test
    fun `S14 a reported height becomes pixels, with a minimum`() {
        assertEquals(1050, PersonalIdMessageCardSizer.contentHeightPx(400, DENSITY))
        assertEquals(126, PersonalIdMessageCardSizer.contentHeightPx(0, DENSITY))
    }

    @Test
    fun `S14 a negative height is ignored`() {
        assertNull(PersonalIdMessageCardSizer.contentHeightPx(-1, DENSITY))
    }

    @Test
    fun `S14 a height over the maximum is clamped to it`() {
        assertEquals(10500, PersonalIdMessageCardSizer.contentHeightPx(4400, DENSITY))
        assertEquals(10500, PersonalIdMessageCardSizer.contentHeightPx(Int.MAX_VALUE, DENSITY))
    }

    @Test
    fun `inline height stops at 60 percent of the window`() {
        assertEquals(500, PersonalIdMessageCardSizer.inlineHeightPx(500, 2000))
        assertEquals(1200, PersonalIdMessageCardSizer.inlineHeightPx(5000, 2000))
    }

    private companion object {
        const val DENSITY = 2.625f
    }
}
