package app.simpleexpense.domain

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class InputTest {
    @Test
    fun amountAcceptsDigitsAndOneDecimalPoint() {
        assertEquals("120", Input.sanitizeAmount("", "120"))
        assertEquals("120.5", Input.sanitizeAmount("120.", "120.5"))
        assertEquals(".5", Input.sanitizeAmount("", ".5"))
        assertEquals("1234", Input.sanitizeAmount("", "1,234"))
        assertEquals("99", Input.sanitizeAmount("", "₹ 99"))
    }

    @Test
    fun amountRejectsInvalidKeepingPrevious() {
        assertEquals("1.25", Input.sanitizeAmount("1.25", "1.255"))
        assertEquals("1.2", Input.sanitizeAmount("1.2", "1.2."))
        assertEquals("123456789", Input.sanitizeAmount("123456789", "1234567890"))
    }

    @Test
    fun periodLabels() {
        val today = LocalDate.of(2026, 12, 19)
        val l = Locale.UK
        fun week(y: Int, m: Int, d: Int) = Input.periodLabel(Period.of(PeriodType.WEEK, LocalDate.of(y, m, d)), today, l)
        assertEquals("14 – 20 Dec", week(2026, 12, 19))
        assertEquals("30 Nov – 6 Dec", week(2026, 12, 1))
        assertEquals("29 Dec 2025 – 4 Jan 2026", week(2026, 1, 1))
        assertEquals("December 2026", Input.periodLabel(Period.of(PeriodType.MONTH, today), today, l))
        assertEquals("Today, Sat 19 Dec", Input.periodLabel(Period.of(PeriodType.DAY, today), today, l))
    }

    @Test
    fun percentLabels() {
        assertEquals("", Input.percentLabel(null))
        assertEquals("0%", Input.percentLabel(0.0))
        assertEquals("<1%", Input.percentLabel(0.2))
        assertEquals("34%", Input.percentLabel(33.6))
        assertEquals("100%", Input.percentLabel(100.0))
    }

    @Test
    fun dateLabels() {
        val today = LocalDate.of(2026, 12, 19)
        val l = Locale.UK
        assertEquals("Today, Sat 19 Dec", Input.dateLabel(today, today, l))
        assertEquals("Yesterday, Fri 18 Dec", Input.dateLabel(today.minusDays(1), today, l))
        assertEquals("Tue 1 Dec", Input.dateLabel(LocalDate.of(2026, 12, 1), today, l))
        assertEquals("Wed 31 Dec 2025", Input.dateLabel(LocalDate.of(2025, 12, 31), today, l))
    }
}
