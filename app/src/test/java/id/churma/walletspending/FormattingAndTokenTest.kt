package id.churma.walletspending

import id.churma.walletspending.data.MoneyFormatter
import id.churma.walletspending.data.TokenStore
import org.junit.Assert.assertEquals
import org.junit.Test

class FormattingAndTokenTest {

    @Test
    fun cleansBearerPrefixAndWhitespace() {
        assertEquals("abc123", TokenStore.cleanToken("Bearer abc123"))
        assertEquals("abc123", TokenStore.cleanToken("  bearer   abc 123 \n"))
        assertEquals("", TokenStore.cleanToken("Bearer   "))
        assertEquals("", TokenStore.cleanToken("bearer"))
        assertEquals("", TokenStore.cleanToken(null))
    }

    @Test
    fun formatsCompactBoundaryAndNegativeAmounts() {
        assertEquals("Rp1.0 jt", MoneyFormatter.formatCents(99_950_000L, "IDR", compact = true))
        assertEquals("Rp1.0 jt", MoneyFormatter.formatCents(99_995_000L, "IDR", compact = true))
        assertEquals("Rp450 rb", MoneyFormatter.formatCents(45_000_000L, "IDR", compact = true))
        assertEquals("−Rp2.5 jt", MoneyFormatter.formatCents(-250_000_000L, "IDR", compact = true))
        assertEquals("1.0M USD", MoneyFormatter.formatCents(99_995_000L, "USD", compact = true))
        assertEquals("9.5k USD", MoneyFormatter.formatCents(950_000L, "USD", compact = true))
        assertEquals("13k USD", MoneyFormatter.formatCents(1_250_000L, "USD", compact = true))
    }
}
