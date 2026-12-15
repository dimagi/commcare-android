package org.commcare.connect

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import java.util.Locale

class ConnectMoneyUtilsTest {
    private val originalLocale = Locale.getDefault()

    @After
    fun restoreLocale() {
        Locale.setDefault(originalLocale)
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
