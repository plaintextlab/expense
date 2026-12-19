package app.simpleexpense.domain

import org.junit.Assert.assertEquals
import org.junit.Test

class MoneyShortTest {
    @Test
    fun compactAmountsUseIndianUnits() {
        assertEquals("0", Money.short(0))
        assertEquals("450", Money.short(45050))
        assertEquals("999", Money.short(99999))
        assertEquals("1k", Money.short(100000))
        assertEquals("12.5k", Money.short(1250000))
        assertEquals("99.9k", Money.short(9999900))
        assertEquals("1L", Money.short(10000000))
        assertEquals("2.3L", Money.short(23456700))
        assertEquals("1.5Cr", Money.short(1500000000))
        assertEquals("-12.5k", Money.short(-1250000))
    }
}
