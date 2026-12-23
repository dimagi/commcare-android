package org.commcare.connect.core.utils

import java.math.BigDecimal
import java.math.RoundingMode
import java.text.DecimalFormat
import java.text.NumberFormat
import java.util.Currency
import java.util.Locale

object ConnectMoneyUtils {
    /**
     * Returns [value] with its currency, placed and grouped the way the user's language writes amounts.
     */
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
        if (currency.isNullOrEmpty()) {
            return formatAmount(NumberFormat.getNumberInstance(Locale.getDefault()), value)
        }
        val format = NumberFormat.getCurrencyInstance(Locale.getDefault()) as DecimalFormat
        applyCurrency(format, currency.uppercase(Locale.ROOT))
        return spaceCurrency(formatAmount(format, value), format.decimalFormatSymbols.currencySymbol)
    }

    /**
     * Formats [value] without a decimal part when it is a whole number, otherwise rounded to two decimal places.
     */
    private fun formatAmount(
        format: NumberFormat,
        value: BigDecimal,
    ): String {
        val fractionDigits = if (isWholeAmount(value)) 0 else 2
        format.minimumFractionDigits = fractionDigits
        format.maximumFractionDigits = fractionDigits
        format.roundingMode = RoundingMode.HALF_UP
        return format.format(value)
    }

    private fun isWholeAmount(value: BigDecimal): Boolean = value.remainder(BigDecimal.ONE).signum() == 0

    private fun applyCurrency(
        format: DecimalFormat,
        code: String,
    ) {
        val symbol =
            try {
                val currency = Currency.getInstance(code)
                format.currency = currency
                symbolFor(currency)
            } catch (_: IllegalArgumentException) {
                code
            }
        format.decimalFormatSymbols = format.decimalFormatSymbols.apply { currencySymbol = symbol }
    }

    /**
     * Adds a space after a currency such as KES in languages that write symbols right next to the amount, so
     * it reads "KES 500" where ₹ reads "₹500". The space can break, so a narrow card wraps there and not
     * inside the number.
     */
    private fun spaceCurrency(
        amount: String,
        symbol: String,
    ): String {
        val breakable = amount.replace("$symbol\u00A0", "$symbol ").replace("\u00A0$symbol", " $symbol")
        return if (symbol.last().isLetterOrDigit()) {
            breakable.replace(Regex("(?<=${Regex.escape(symbol)})(?=\\p{Nd})"), " ")
        } else {
            breakable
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
