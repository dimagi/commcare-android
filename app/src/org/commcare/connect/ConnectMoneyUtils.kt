package org.commcare.connect

import java.util.Currency
import java.util.Locale

object ConnectMoneyUtils {
    @JvmStatic
    fun moneyStringWithSymbol(
        currency: String?,
        value: Int,
    ): String {
        if (currency.isNullOrEmpty()) {
            return value.toString()
        }
        val code = currency.uppercase(Locale.ROOT)
        val symbol =
            try {
                symbolFor(Currency.getInstance(code))
            } catch (_: IllegalArgumentException) {
                code
            }
        return if (symbol == code) {
            String.format(Locale.getDefault(), "%d %s", value, symbol)
        } else {
            String.format(Locale.getDefault(), "%s%d", symbol, value)
        }
    }

    /**
     * The currency's symbol in the user's language, or the root locale's when that language only knows the
     * code, so a currency such as INR reads ₹ in every language rather than INR in some.
     */
    private fun symbolFor(currency: Currency): String {
        val localSymbol = currency.getSymbol(Locale.getDefault())
        return if (localSymbol == currency.currencyCode) currency.getSymbol(Locale.ROOT) else localSymbol
    }
}
