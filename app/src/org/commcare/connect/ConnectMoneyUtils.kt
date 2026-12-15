package org.commcare.connect

import java.math.BigDecimal
import java.util.Currency
import java.util.Locale

object ConnectMoneyUtils {
    @JvmStatic
    fun moneyStringWithSymbol(
        currency: String?,
        value: Int,
    ): String = moneyStringWithSymbol(currency, value.toBigDecimal())

    @JvmStatic
    fun moneyStringWithSymbol(
        currency: String?,
        value: BigDecimal,
    ): String {
        val amount = formatAmount(value)
        if (currency.isNullOrEmpty()) {
            return amount
        }
        val code = currency.uppercase(Locale.ROOT)
        val symbol =
            try {
                Currency.getInstance(code).symbol
            } catch (_: IllegalArgumentException) {
                code
            }
        return if (symbol == code) {
            "$amount $symbol"
        } else {
            "$symbol$amount"
        }
    }

    /**
     * Returns [value] formatted for the default locale: without a decimal part when it is a whole number,
     * otherwise rounded to two decimal places.
     */
    private fun formatAmount(value: BigDecimal): String =
        if (isWholeAmount(value)) {
            String.format(Locale.getDefault(), "%d", value.toBigInteger())
        } else {
            String.format(Locale.getDefault(), "%.2f", value)
        }

    private fun isWholeAmount(value: BigDecimal): Boolean = value.remainder(BigDecimal.ONE).signum() == 0
}
