package id.churma.walletspending.data

import java.text.NumberFormat
import java.util.Currency
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

object MoneyFormatter {
    fun formatCents(cents: Long, currencyCode: String, compact: Boolean = false): String {
        val value = cents / 100.0
        val isIdr = currencyCode.equals("IDR", ignoreCase = true)
        if (compact && abs(value) >= 1_000.0) {
            return formatCompact(value, currencyCode, isIdr)
        }
        return runCatching {
            val locale = if (isIdr) Locale("id", "ID") else Locale.getDefault()
            val nf = NumberFormat.getCurrencyInstance(locale)
            if (currencyCode.isNotBlank()) {
                nf.currency = Currency.getInstance(currencyCode)
            }
            nf.maximumFractionDigits = 0
            nf.minimumFractionDigits = 0
            nf.format(value.roundToLong())
        }.getOrElse {
            val sign = if (value < 0) "−" else ""
            val rounded = abs(value).roundToLong()
            val formatted = String.format(Locale.US, "%,d", rounded)
            if (currencyCode.isNotBlank()) "$sign$formatted $currencyCode" else "$sign$formatted"
        }
    }

    private fun formatCompact(value: Double, currencyCode: String, isIdr: Boolean): String {
        val sign = if (value < 0) "−" else ""
        val a = abs(value)
        val num = when {
            a >= 1_000_000.0 -> {
                val m = (a / 100_000.0).roundToLong() / 10.0
                val s = if (m >= 10.0) m.roundToLong().toString() else String.format(Locale.US, "%.1f", m)
                if (isIdr) "$s jt" else "${s}M"
            }
            else -> {
                val k = (a / 100.0).roundToLong() / 10.0
                val s = if (k >= 10.0) k.roundToLong().toString() else String.format(Locale.US, "%.1f", k)
                if (isIdr) "$s rb" else "${s}k"
            }
        }
        return when {
            isIdr -> "${sign}Rp$num"
            currencyCode.isNotBlank() -> "$sign$num $currencyCode"
            else -> "$sign$num"
        }
    }
}
