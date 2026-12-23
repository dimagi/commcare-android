package org.commcare.connect.core.utils

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.math.BigDecimal
import java.util.Locale

class ConnectMoneyUtilsTest {
    private lateinit var originalLocale: Locale

    @Before
    fun setUp() {
        originalLocale = Locale.getDefault()
        Locale.setDefault(Locale.US)
    }

    @After
    fun tearDown() {
        Locale.setDefault(originalLocale)
    }

    @Test
    fun `a decimal amount keeps its fractional part`() {
        assertEquals("$12.46", ConnectMoneyUtils.moneyStringWithSymbol("USD", BigDecimal("12.46")))
    }

    @Test
    fun `a single decimal digit is padded to two places`() {
        assertEquals("$12.50", ConnectMoneyUtils.moneyStringWithSymbol("USD", BigDecimal("12.5")))
    }

    @Test
    fun `a whole amount with zero cents drops the decimal part`() {
        assertEquals("$12", ConnectMoneyUtils.moneyStringWithSymbol("USD", BigDecimal("12.00")))
    }

    @Test
    fun `an integer amount is shown without a decimal part`() {
        assertEquals("$500", ConnectMoneyUtils.moneyStringWithSymbol("USD", 500))
    }

    @Test
    fun `a currency without its own symbol is shown as a code before the amount in English`() {
        assertEquals("XYZ 12.46", ConnectMoneyUtils.moneyStringWithSymbol("xyz", BigDecimal("12.46")))
    }

    @Test
    fun `a missing currency shows the amount alone`() {
        assertEquals("12.46", ConnectMoneyUtils.moneyStringWithSymbol(null, BigDecimal("12.46")))
    }

    @Test
    fun usesTheLocalSymbolWhenTheLanguageHasOne() {
        Locale.setDefault(Locale.ENGLISH)
        assertEquals("₹500", ConnectMoneyUtils.moneyStringWithSymbol("inr", 500))
    }

    @Test
    fun fallsBackToTheRootSymbolWhenTheLanguageOnlyKnowsTheCode() {
        Locale.setDefault(Locale.forLanguageTag("es"))
        assertEquals("500 ₹", ConnectMoneyUtils.moneyStringWithSymbol("INR", 500))
    }

    @Test
    fun showsTheCodeBeforeTheValueInAPrefixLanguage() {
        Locale.setDefault(Locale.ENGLISH)
        assertEquals("KES 500", ConnectMoneyUtils.moneyStringWithSymbol("KES", 500))
    }

    @Test
    fun showsTheCodeForAnUnknownCurrency() {
        assertEquals("XYZ1 500", ConnectMoneyUtils.moneyStringWithSymbol("XYZ1", 500))
    }

    @Test
    fun showsTheBareValueWithoutACurrency() {
        assertEquals("500", ConnectMoneyUtils.moneyStringWithSymbol(null, 500))
    }

    @Test
    fun placesTheSymbolBeforeTheValueInPrefixLanguages() {
        val expected =
            mapOf(
                "en" to "₹1,500",
                "am" to "₹1,500",
                "hi" to "₹1,500",
                "ti" to "₹1,500",
                "ha" to "₹ 1,500",
                "sw" to "₹ 1,500",
                "pt" to "₹ 1.500",
                "ne" to "₹ १,५००",
            )
        assertEquals(expected, expected.keys.associateWith { formatIn(it, "INR", "1500") })
    }

    @Test
    fun placesTheSymbolAfterTheValueInSuffixLanguages() {
        val expected =
            mapOf(
                "es" to "15.000 ₹",
                "fr" to "15\u202F000 ₹",
                "lt" to "15\u00A0000 ₹",
            )
        assertEquals(expected, expected.keys.associateWith { formatIn(it, "INR", "15000") })
    }

    @Test
    fun placesACodeWhereTheLanguagePlacesASymbol() {
        assertEquals("500 KES", formatIn("fr", "KES", "500"))
        assertEquals("KES 500", formatIn("ha", "KES", "500"))
    }

    @Test
    fun keepsTheDecimalPartInASuffixLanguage() {
        assertEquals("12,50 €", formatIn("fr", "EUR", "12.5"))
    }

    @Test
    fun roundsHalfACentUp() {
        assertEquals("$0.13", formatIn("en", "USD", "0.125"))
    }

    @Test
    fun groupsAnAmountWithoutACurrency() {
        assertEquals("1,500", ConnectMoneyUtils.moneyStringWithSymbol(null, 1500))
    }

    private fun formatIn(
        languageTag: String,
        currency: String,
        value: String,
    ): String {
        Locale.setDefault(Locale.forLanguageTag(languageTag))
        return ConnectMoneyUtils.moneyStringWithSymbol(currency, BigDecimal(value))
    }
}
