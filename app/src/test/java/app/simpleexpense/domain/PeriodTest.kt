package app.simpleexpense.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class PeriodTest {
    private fun d(y: Int, m: Int, day: Int) = LocalDate.of(y, m, day)

    @Test
    fun weekStartsMonday() {
        // 2024-03-10 is a Sunday: it belongs to the week starting Monday 2024-03-04.
        val w = Period.of(PeriodType.WEEK, d(2024, 3, 10))
        assertEquals(d(2024, 3, 4), w.start)
        assertEquals(d(2024, 3, 10), w.endInclusive)
        assertEquals(DayOfWeek.MONDAY, w.start.dayOfWeek)
        // Monday itself starts its own week.
        assertEquals(d(2024, 3, 11), Period.of(PeriodType.WEEK, d(2024, 3, 11)).start)
    }

    @Test
    fun sundayStartWeekForWidget() {
        // Sat 2024-03-09 -> Sun 2024-03-03 .. Sat 2024-03-09; Sun 2024-03-10 starts the next one.
        val w = Period.of(PeriodType.WEEK, d(2024, 3, 9), DayOfWeek.SUNDAY)
        assertEquals(d(2024, 3, 3), w.start)
        assertEquals(d(2024, 3, 9), w.endInclusive)
        assertEquals(d(2024, 3, 10), Period.of(PeriodType.WEEK, d(2024, 3, 10), DayOfWeek.SUNDAY).start)
    }

    @Test
    fun widgetPeriodsAreTodaySundayWeekAndMonth() {
        // Thu 2027-01-07: week from Sun 2027-01-03, month from 2027-01-01.
        val (day, week, month) = Period.widgetPeriods(d(2027, 1, 7))
        assertEquals(d(2027, 1, 7), day.start)
        assertEquals(d(2027, 1, 7), day.endInclusive)
        assertEquals(d(2027, 1, 3), week.start)
        assertEquals(d(2027, 1, 9), week.endInclusive)
        assertEquals(d(2027, 1, 1), month.start)
        assertEquals(d(2027, 1, 31), month.endInclusive)
        // Sun 2027-01-03 itself starts a widget week.
        assertEquals(d(2027, 1, 3), Period.widgetPeriods(d(2027, 1, 3))[1].start)
        // Sat 2027-01-02 belongs to the week that began Sun 2026-12-27.
        assertEquals(d(2026, 12, 27), Period.widgetPeriods(d(2027, 1, 2))[1].start)
    }

    @Test
    fun weekSpanningMonthAndYearBoundary() {
        // Wed 2025-01-01 -> Mon 2024-12-30 .. Sun 2025-01-05
        val w = Period.of(PeriodType.WEEK, d(2025, 1, 1))
        assertEquals(d(2024, 12, 30), w.start)
        assertEquals(d(2025, 1, 5), w.endInclusive)
        assertTrue(d(2024, 12, 31) in w)
        assertFalse(d(2024, 12, 29) in w)
        assertFalse(d(2025, 1, 6) in w)
    }

    @Test
    fun weekNavigation() {
        val w = Period.of(PeriodType.WEEK, d(2024, 3, 6))
        assertEquals(d(2024, 3, 11), w.next().start)
        assertEquals(d(2024, 2, 26), w.previous().start)
    }

    @Test
    fun monthBoundaries() {
        val feb = Period.of(PeriodType.MONTH, d(2024, 2, 17))
        assertEquals(d(2024, 2, 1), feb.start)
        assertEquals(d(2024, 2, 29), feb.endInclusive) // leap year
        assertEquals(d(2023, 2, 28), Period.of(PeriodType.MONTH, d(2023, 2, 1)).endInclusive)
        assertEquals(d(2024, 12, 31), Period.of(PeriodType.MONTH, d(2024, 12, 5)).endInclusive)
        assertFalse(d(2024, 3, 1) in feb)
        assertFalse(d(2024, 1, 31) in feb)
    }

    @Test
    fun monthNavigationAcrossYear() {
        val dec = Period.of(PeriodType.MONTH, d(2024, 12, 31))
        assertEquals(d(2025, 1, 1), dec.next().start)
        assertEquals(d(2025, 1, 31), dec.next().endInclusive)
        // From 31 Jan, previous/next never skip a month.
        val jan = Period.of(PeriodType.MONTH, d(2025, 1, 31))
        assertEquals(d(2025, 2, 1), jan.next().start)
        assertEquals(d(2024, 12, 1), jan.previous().start)
    }

    @Test
    fun dayPeriod() {
        val p = Period.of(PeriodType.DAY, d(2024, 2, 29))
        assertEquals(p.start, p.endInclusive)
        assertEquals(d(2024, 3, 1), p.next().start)
    }

    @Test
    fun switchingTypeKeepsAnchor() {
        val day = Period.of(PeriodType.DAY, d(2024, 3, 10))
        assertEquals(d(2024, 3, 4), day.withType(PeriodType.WEEK).start)
        assertEquals(d(2024, 3, 1), day.withType(PeriodType.MONTH).start)
    }
}
