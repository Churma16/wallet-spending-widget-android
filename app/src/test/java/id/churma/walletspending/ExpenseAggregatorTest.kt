package id.churma.walletspending

import id.churma.walletspending.data.CategoryGroupRef
import id.churma.walletspending.data.CategoryRef
import id.churma.walletspending.data.ExpenseAggregator
import id.churma.walletspending.data.MoneyValue
import id.churma.walletspending.data.WalletRecord
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class ExpenseAggregatorTest {

    @Test
    fun aggregatesNetSpendingWithRefundsAndExclusions() {
        val records = listOf(
            // Food expense: 100
            WalletRecord(
                id = "r1",
                recordDate = "2026-12-05T10:00:00Z",
                category = CategoryRef("c1", CategoryGroupRef("food_and_drinks", "Food & Drinks")),
                amount = MoneyValue(-100.0, "USD"),
            ),
            // Duplicate ID should be ignored
            WalletRecord(
                id = "r1",
                recordDate = "2026-12-05T10:00:00Z",
                category = CategoryRef("c1", CategoryGroupRef("food_and_drinks", "Food & Drinks")),
                amount = MoneyValue(-100.0, "USD"),
            ),
            // Food refund: +25 -> net Food = 75
            WalletRecord(
                id = "r2",
                recordDate = "2026-12-06T10:00:00Z",
                category = CategoryRef("c1", CategoryGroupRef("food_and_drinks", "Food & Drinks")),
                amount = MoneyValue(25.0, "USD"),
            ),
            // Void ignored
            WalletRecord(
                id = "r3",
                recordDate = "2026-12-07T10:00:00Z",
                recordState = "void",
                category = CategoryRef("c1", CategoryGroupRef("food_and_drinks", "Food & Drinks")),
                amount = MoneyValue(-50.0, "USD"),
            ),
            // Transfer flag ignored
            WalletRecord(
                id = "r4",
                recordDate = "2026-12-07T10:00:00Z",
                transfer = true,
                category = CategoryRef("c1", CategoryGroupRef("food_and_drinks", "Food & Drinks")),
                amount = MoneyValue(-500.0, "USD"),
            ),
            // Transfer category ID ignored
            WalletRecord(
                id = "r5",
                recordDate = "2026-12-07T10:00:00Z",
                category = CategoryRef(ExpenseAggregator.TRANSFER_CAT, CategoryGroupRef("system_categories")),
                amount = MoneyValue(-200.0, "USD"),
            ),
            // Income ignored
            WalletRecord(
                id = "r6",
                recordDate = "2026-12-07T10:00:00Z",
                category = CategoryRef("c-inc", CategoryGroupRef("income", "Income")),
                amount = MoneyValue(1000.0, "USD"),
            ),
            // Positive unknown_records ignored (ONLY_NEG)
            WalletRecord(
                id = "r7",
                recordDate = "2026-12-08T10:00:00Z",
                category = CategoryRef("c-unk", CategoryGroupRef("unknown_records")),
                amount = MoneyValue(40.0, "USD"),
            ),
            // Negative unknown_records merged into Other
            WalletRecord(
                id = "r8",
                recordDate = "2026-12-08T10:00:00Z",
                category = CategoryRef("c-unk", CategoryGroupRef("unknown_records")),
                amount = MoneyValue(-20.0, "USD"),
            ),
            // Out of month window ignored
            WalletRecord(
                id = "r9",
                recordDate = "2026-11-30T23:59:59Z",
                category = CategoryRef("c1", CategoryGroupRef("food_and_drinks")),
                amount = MoneyValue(-999.0, "USD"),
            ),
            // Next month boundary ignored
            WalletRecord(
                id = "r10",
                recordDate = "2027-01-01T00:00:00Z",
                category = CategoryRef("c1", CategoryGroupRef("food_and_drinks")),
                amount = MoneyValue(-999.0, "USD"),
            ),
        )

        val cache = ExpenseAggregator.aggregate(records, from = "2026-12-01", to = "2027-01-01", period = "2026-12")
        assertEquals("USD", cache.currency)
        assertEquals(0, cache.skipped)
        assertEquals(9500L, cache.totalCents)
        assertEquals(2, cache.groups.size)
        assertEquals("food_and_drinks", cache.groups[0].id)
        assertEquals(7500L, cache.groups[0].cents)
        assertEquals("other", cache.groups[1].id)
        assertEquals("Other", cache.groups[1].name)
        assertEquals(2000L, cache.groups[1].cents)
    }

    @Test
    fun usesConvertedCurrencyAndCountsUnconvertibleRecords() {
        val records = listOf(
            WalletRecord(
                id = "r1",
                recordDate = "2026-12-05T10:00:00Z",
                category = CategoryRef("c1", CategoryGroupRef("shopping")),
                amount = MoneyValue(-10.0, "EUR"),
                convertedAmount = MoneyValue(-180000.0, "IDR"),
            ),
            WalletRecord(
                id = "r2",
                recordDate = "2026-12-06T10:00:00Z",
                category = CategoryRef("c1", CategoryGroupRef("shopping")),
                amount = MoneyValue(-50.0, "JPY"),
            ),
        )

        val cache = ExpenseAggregator.aggregate(records, from = "2026-12-01", to = "2027-01-01")
        assertEquals("IDR", cache.currency)
        assertEquals(18_000_000L, cache.totalCents)
        assertEquals(1, cache.skipped)
    }

    @Test
    fun normalizesCurrencyAndComputesDateHelpers() {
        assertEquals("IDR", ExpenseAggregator.normalizeCurrency(" idr "))
        assertNull(ExpenseAggregator.normalizeCurrency("auto"))
        assertEquals("2026-12-01" to "2027-01-01", ExpenseAggregator.monthWindow(LocalDate.of(2026, 12, 27)))
        assertEquals(5, ExpenseAggregator.daysLeft(LocalDate.of(2026, 12, 27)))
        assertEquals("LAST DAY", ExpenseAggregator.daysLeftText(LocalDate.of(2026, 12, 31)))
        assertEquals(27, ExpenseAggregator.avgDays("2026-12", LocalDate.of(2026, 12, 27)))
        assertEquals(30, ExpenseAggregator.avgDays("2026-11", LocalDate.of(2026, 12, 27)))
    }
}
