package app.simpleexpense.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PayPeriodTest {
    private fun d(m: Int, day: Int, y: Int = 2026) = LocalDate.of(y, m, day)

    @Test
    fun noSalaryDayIsTheCalendarMonth() {
        val p = PayPeriod.current(d(12, 20), 1, null)
        assertEquals(PayPeriod(d(12, 1), d(12, 31)), p)
        assertTrue(p.isCalendarMonth)
    }

    @Test
    fun salaryDayRunsToTheDayBeforeTheNext() {
        assertEquals(PayPeriod(d(11, 25), d(12, 24)), PayPeriod.current(d(12, 20), 25, null))
        assertEquals(PayPeriod(d(12, 25), d(1, 24, 2027)), PayPeriod.current(d(12, 25), 25, null))
        assertFalse(PayPeriod.current(d(12, 25), 25, null).isCalendarMonth)
    }

    @Test
    fun aDayPastTheMonthEndMeansItsLastDay() {
        // Salary on the 31st: February's is the 28th.
        assertEquals(PayPeriod(d(2, 28), d(3, 30)), PayPeriod.current(d(3, 10), 31, null))
        assertEquals(PayPeriod(d(1, 31), d(2, 27)), PayPeriod.current(d(2, 27), 31, null))
    }

    @Test
    fun earlySalaryStartsThePeriodAndDoesNotRestartOnTheSalaryDay() {
        // Salary day 1, paid on 30 Dec.
        val early = PayPeriod(d(12, 30), d(1, 31, 2027))
        assertEquals(early, PayPeriod.current(d(12, 30), 1, d(12, 30)))
        assertEquals(early, PayPeriod.current(d(1, 1, 2027), 1, d(12, 30)))
        assertEquals(early, PayPeriod.current(d(1, 20, 2027), 1, d(12, 30)))
    }

    @Test
    fun lateSalaryStartsThePeriodOnTheDayItCame() {
        // Salary day 1: before it arrives the period follows the salary day; on 3 Jan it restarts.
        assertEquals(PayPeriod(d(1, 1, 2027), d(1, 31, 2027)), PayPeriod.current(d(1, 2, 2027), 1, d(12, 1)))
        assertEquals(PayPeriod(d(1, 3, 2027), d(1, 31, 2027)), PayPeriod.current(d(1, 3, 2027), 1, d(1, 3, 2027)))
    }

    @Test
    fun anOldSalaryIsIgnoredOnceTheNextSalaryDayPasses() {
        // Last salary recorded 30 Nov; on 15 Jan the period is January's, from the salary day.
        assertEquals(PayPeriod(d(1, 1, 2027), d(1, 31, 2027)), PayPeriod.current(d(1, 15, 2027), 1, d(11, 30)))
    }

    @Test
    fun daysLeftCountsToday() {
        val p = PayPeriod(d(12, 1), d(12, 31))
        assertEquals(31, p.daysLeft(d(12, 1)))
        assertEquals(1, p.daysLeft(d(12, 31)))
    }

    @Test
    fun labels() {
        val today = d(12, 20)
        assertEquals("This month", Input.payPeriodShortLabel(PayPeriod(d(12, 1), d(12, 31)), today, java.util.Locale.UK))
        assertEquals("Since 25 Nov", Input.payPeriodShortLabel(PayPeriod(d(11, 25), d(12, 24)), today, java.util.Locale.UK))
        assertEquals("25 Nov – 24 Dec", Input.payPeriodLabel(PayPeriod(d(11, 25), d(12, 24)), today, java.util.Locale.UK))
    }
}
