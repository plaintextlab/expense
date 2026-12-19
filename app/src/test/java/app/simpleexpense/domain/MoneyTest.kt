package app.simpleexpense.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MoneyTest {
    @Test
    fun indianGrouping() {
        assertEquals("0", Money.groupIndian(0))
        assertEquals("999", Money.groupIndian(999))
        assertEquals("1,000", Money.groupIndian(1000))
        assertEquals("12,345", Money.groupIndian(12345))
        assertEquals("1,23,456", Money.groupIndian(123456))
        assertEquals("12,34,567", Money.groupIndian(1234567))
        assertEquals("1,23,45,67,890", Money.groupIndian(1234567890))
    }

    @Test
    fun format() {
        assertEquals("₹1,23,456", Money.format(12345600))
        assertEquals("₹1,23,456.50", Money.format(12345650))
        assertEquals("₹0.05", Money.format(5))
        assertEquals("₹0", Money.format(0))
        assertEquals("-₹1,500", Money.format(-150000))
    }

    @Test
    fun parse() {
        assertEquals(12000L, Money.parseRupees("120"))
        assertEquals(12050L, Money.parseRupees("120.5"))
        assertEquals(12005L, Money.parseRupees("120.05"))
        assertEquals(50L, Money.parseRupees(".5"))
        assertEquals(12345675L, Money.parseRupees("₹ 1,23,456.75"))
        assertEquals(12000L, Money.parseRupees("120."))
        assertNull(Money.parseRupees(""))
        assertNull(Money.parseRupees("."))
        assertNull(Money.parseRupees("1.234"))
        assertNull(Money.parseRupees("12a"))
        assertNull(Money.parseRupees("1.2.3"))
    }

    @Test
    fun plainRupeesRoundTrip() {
        for (p in listOf(1L, 5L, 99L, 100L, 12345L, 9999999999L)) {
            assertEquals(p, Money.parseRupees(Money.toPlainRupees(p)))
        }
        assertEquals("1234.50", Money.toPlainRupees(123450))
        assertEquals("1234", Money.toPlainRupees(123400))
    }
}
