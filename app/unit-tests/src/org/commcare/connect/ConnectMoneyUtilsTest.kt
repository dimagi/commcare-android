package org.commcare.connect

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
    fun `a currency without its own symbol is shown as a code after the amount`() {
        assertEquals("12.46 XYZ", ConnectMoneyUtils.moneyStringWithSymbol("xyz", BigDecimal("12.46")))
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
        assertEquals("₹500", ConnectMoneyUtils.moneyStringWithSymbol("INR", 500))
    }

    @Test
    fun showsTheCodeAfterTheValueWhenNoSymbolExists() {
        Locale.setDefault(Locale.ENGLISH)
        assertEquals("500 KES", ConnectMoneyUtils.moneyStringWithSymbol("KES", 500))
    }

    @Test
    fun showsTheCodeForAnUnknownCurrency() {
        assertEquals("500 XYZ1", ConnectMoneyUtils.moneyStringWithSymbol("XYZ1", 500))
    }

    @Test
    fun showsTheBareValueWithoutACurrency() {
        assertEquals("500", ConnectMoneyUtils.moneyStringWithSymbol(null, 500))
    }
}
