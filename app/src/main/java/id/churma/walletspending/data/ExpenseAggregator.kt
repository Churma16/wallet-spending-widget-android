package id.churma.walletspending.data

import java.time.LocalDate
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import kotlin.math.roundToLong

/**
 * 1:1 port of GrayNeel's Scriptable gist (u/Fun-Frosting-3057) aggregate(), palette, and date helpers.
 * Original: https://gist.github.com/GrayNeel/70c778dd006f1ed551ec7ada06f80ecd
 */
object ExpenseAggregator {
    const val TRANSFER_CAT = "5c5c4e21-00c8-8000-8000-000000000000"
    const val OTHER_ID = "other"
    const val COLOR_CARD = 0xFF1C1C1E.toInt()
    const val COLOR_OTHER = 0xFFAEAEB2.toInt()
    const val COLOR_GREY = 0xFF6C6C70.toInt()
    const val COLOR_AMBER = 0xFFFF9F0A.toInt()
    const val COLOR_RED = 0xFFFF453A.toInt()
    const val COLOR_GREEN = 0xFF30D158.toInt()
    const val COLOR_LABEL = 0xFF8E9BB5.toInt()

    private val PALETTE = intArrayOf(
        0xFFFF9F0A.toInt(),
        0xFFFF375F.toInt(),
        0xFF0A84FF.toInt(),
        0xFF34C759.toInt(),
        0xFFBF5AF2.toInt(),
        0xFFFFD60A.toInt(),
        0xFF64D2FF.toInt(),
        0xFFC69C6D.toInt(),
    )

    private val GROUPS: Map<String, Pair<String, Int>> = mapOf(
        "food_and_drinks" to ("Food" to 0),
        "shopping" to ("Shopping" to 1),
        "housing" to ("Housing" to 2),
        "transportation" to ("Transport" to 3),
        "vehicle" to ("Vehicle" to 4),
        "life_entertainment" to ("Leisure" to 5),
        "communication_pc" to ("Phone & Internet" to 6),
        "financial_expenses" to ("Finance" to 7),
        "investments" to ("Investments" to 7),
    )

    private val ONLY_NEG = setOf("unknown_records", "system_categories")
    private val MERGED = setOf("others", "unknown_records", "system_categories")
    private val ISO_CURRENCY_REGEX = Regex("^[A-Z]{3}$")

    fun normalizeCurrency(raw: String?): String? {
        val candidate = raw?.trim()?.uppercase() ?: return null
        return if (ISO_CURRENCY_REGEX.matches(candidate)) candidate else null
    }

    fun groupColor(id: String, muted: Boolean = false): Int {
        val base = when {
            id == OTHER_ID -> COLOR_OTHER
            id == "_more" -> COLOR_GREY
            GROUPS.containsKey(id) -> PALETTE[GROUPS.getValue(id).second]
            else -> {
                var h = 0
                for (ch in id) h = (h * 31 + ch.code) % 997
                PALETTE[h % PALETTE.size]
            }
        }
        if (!muted || id == "_more") return base
        return blend(base, COLOR_CARD, 0.4f)
    }

    private fun blend(fg: Int, bg: Int, ratio: Float): Int {
        val inv = 1f - ratio
        val r = (((fg shr 16) and 0xFF) * ratio + ((bg shr 16) and 0xFF) * inv).roundToLong().toInt()
        val g = (((fg shr 8) and 0xFF) * ratio + ((bg shr 8) and 0xFF) * inv).roundToLong().toInt()
        val b = ((fg and 0xFF) * ratio + (bg and 0xFF) * inv).roundToLong().toInt()
        return (0xFF shl 24) or (r shl 16) or (g shl 8) or b
    }

    fun monthWindow(today: LocalDate = LocalDate.now()): Pair<String, String> {
        val ym = YearMonth.from(today)
        val from = ym.atDay(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        val to = ym.plusMonths(1).atDay(1).format(DateTimeFormatter.ISO_LOCAL_DATE)
        return from to to
    }

    fun currentPeriod(today: LocalDate = LocalDate.now()): String =
        YearMonth.from(today).toString()

    fun daysLeft(today: LocalDate = LocalDate.now()): Int =
        today.lengthOfMonth() - today.dayOfMonth + 1

    fun daysLeftText(today: LocalDate = LocalDate.now()): String {
        val n = daysLeft(today)
        return if (n <= 1) "LAST DAY" else "$n DAYS LEFT"
    }

    fun avgDays(period: String, today: LocalDate = LocalDate.now()): Int {
        val current = currentPeriod(today)
        if (period == current) return today.dayOfMonth.coerceAtLeast(1)
        return runCatching { YearMonth.parse(period).lengthOfMonth() }.getOrDefault(30)
    }

    fun monthLabel(period: String, today: LocalDate = LocalDate.now()): String {
        val ym = runCatching { YearMonth.parse(period) }.getOrNull() ?: return ""
        val name = ym.month.name
        return if (ym.year != today.year) "$name ${ym.year}" else name
    }

    fun aggregate(
        records: List<WalletRecord>,
        from: String,
        to: String,
        fixedCurrency: String? = null,
        period: String = from.take(7),
        fetchedAt: Long = System.currentTimeMillis(),
    ): SpendingCache {
        val fixed = normalizeCurrency(fixedCurrency)
        val seen = HashSet<String>()
        val rows = ArrayList<WalletRecord>(records.size)

        for (r in records) {
            if (r.id != null && !seen.add(r.id)) continue
            val rd = r.recordDate ?: continue
            if (rd < from || rd >= to) continue
            if (r.recordState == "void" || r.transfer) continue
            if (r.category?.id == TRANSFER_CAT) continue
            if (r.category?.group?.id == "income") continue
            rows.add(r)
        }

        // Report currency: fixed override -> first convertedAmount -> most frequent original currency.
        var reportCur = fixed
        if (reportCur == null) {
            for (r in rows) {
                val ca = r.convertedAmount
                if (ca != null && ca.value.isFinite() && normalizeCurrency(ca.currencyCode) != null) {
                    reportCur = ca.currencyCode.uppercase()
                    break
                }
            }
        }
        if (reportCur == null) {
            reportCur = rows
                .mapNotNull { r ->
                    val a = r.amount
                    if (a != null && normalizeCurrency(a.currencyCode) != null) a.currencyCode.uppercase() else null
                }
                .groupingBy { it }
                .eachCount()
                .maxByOrNull { it.value }
                ?.key
        }

        val acc = LinkedHashMap<String, CategoryGroupTotal>()
        var skipped = 0

        for (r in rows) {
            val g = r.category?.group
            val v: Double? = when {
                reportCur != null && r.convertedAmount != null &&
                    r.convertedAmount.value.isFinite() &&
                    r.convertedAmount.currencyCode.equals(reportCur, ignoreCase = true) -> r.convertedAmount.value
                reportCur != null && r.amount != null &&
                    r.amount.value.isFinite() &&
                    r.amount.currencyCode.equals(reportCur, ignoreCase = true) -> r.amount.value
                else -> null
            }
            if (v == null) {
                skipped++
                continue
            }
            val cents = (-v * 100.0).roundToLong() // spending positive, refund negative
            if (cents < 0 && (g == null || ONLY_NEG.contains(g.id))) continue

            val id = if (g == null || MERGED.contains(g.id)) OTHER_ID else g.id
            val displayName = when {
                id == OTHER_ID -> "Other"
                GROUPS.containsKey(id) -> GROUPS.getValue(id).first
                !g?.name.isNullOrBlank() -> g!!.name!!
                else -> id
            }
            val existing = acc[id]
            acc[id] = if (existing == null) {
                CategoryGroupTotal(id = id, name = displayName, cents = cents)
            } else {
                existing.copy(cents = existing.cents + cents)
            }
        }

        val sortedGroups = acc.values
            .filter { it.cents != 0L }
            .sortedByDescending { it.cents }

        return SpendingCache(
            v = 1,
            fetchedAt = fetchedAt,
            period = period,
            currency = reportCur ?: "",
            skipped = skipped,
            groups = sortedGroups,
        )
    }
}
