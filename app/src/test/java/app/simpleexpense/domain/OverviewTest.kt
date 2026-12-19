package app.simpleexpense.domain

import app.simpleexpense.data.DayTotal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class OverviewTest {
    private val today = LocalDate.of(2026, 12, 19) // a Saturday
    private fun d(m: Int, day: Int, y: Int = 2026) = LocalDate.of(y, m, day)

    @Test
    fun dailyTabIsFourteenDaysNewestFirstWithZeros() {
        val totals = listOf(DayTotal(today, 100, 5), DayTotal(today.minusDays(13), 700, 0), DayTotal(today.minusDays(14), 999, 0))
        val rows = Overview.buckets(PeriodType.DAY, totals, today)
        assertEquals(14, rows.size)
        assertEquals(today, rows.first().period.start)
        assertEquals(today.minusDays(13), rows.last().period.start)
        assertEquals(100L, rows.first().countedPaise)
        assertEquals(5L, rows.first().excludedPaise)
        assertEquals(700L, rows.last().countedPaise)
        assertEquals(0L, rows[1].countedPaise)
    }

    @Test
    fun weeklyTabIsTwelveSundayWeeks() {
        val totals = listOf(DayTotal(d(12, 13), 10, 0), DayTotal(d(12, 19), 20, 0), DayTotal(d(12, 12), 40, 0))
        val rows = Overview.buckets(PeriodType.WEEK, totals, today)
        assertEquals(12, rows.size)
        assertEquals(d(12, 13), rows[0].period.start) // Sun 13 .. Sat 19 Dec
        assertEquals(30L, rows[0].countedPaise)
        assertEquals(d(12, 6), rows[1].period.start)
        assertEquals(40L, rows[1].countedPaise)
    }

    @Test
    fun monthlyTabIsTwelveMonthsAndLeavesOutFutureDays() {
        assertEquals(d(1, 1), Overview.totalsStart(today))
        val totals = listOf(DayTotal(d(12, 1), 100, 0), DayTotal(d(12, 19), 50, 10), DayTotal(d(12, 25), 9999, 0), DayTotal(d(1, 1), 300, 0))
        val rows = Overview.buckets(PeriodType.MONTH, totals, today)
        assertEquals(12, rows.size)
        assertEquals(d(12, 1), rows.first().period.start)
        assertEquals(d(1, 1), rows.last().period.start)
        assertEquals(150L, rows.first().countedPaise)
        assertEquals(10L, rows.first().excludedPaise)
        assertEquals(300L, rows.last().countedPaise)
    }

    @Test
    fun openingAMonthListsItsDaysUpToToday() {
        val dec = Period.of(PeriodType.MONTH, today)
        val totals = listOf(DayTotal(d(12, 2), 5, 0), DayTotal(d(12, 30), 7, 0))
        val days = Overview.daysIn(dec, totals, today)
        assertEquals(19, days.size)
        assertEquals(today, days.first().period.start)
        assertEquals(d(12, 1), days.last().period.start)
        assertEquals(5L, days.single { it.period.start == d(12, 2) }.countedPaise)
        assertEquals(5L, Overview.total(dec, totals, today).countedPaise)
    }

    @Test
    fun openingAPastWeekListsAllSevenDays() {
        val week = Period.of(PeriodType.WEEK, d(11, 4))
        assertEquals(7, Overview.daysIn(week, emptyList(), today).size)
        assertTrue(Overview.daysIn(Period.of(PeriodType.WEEK, d(1, 1, 2027)), emptyList(), today).isEmpty())
    }

    @Test
    fun twelveMonthsFromJanuaryReachIntoLastYear() {
        val jan = LocalDate.of(2027, 1, 3)
        assertEquals(LocalDate.of(2026, 2, 1), Overview.totalsStart(jan))
        assertEquals(LocalDate.of(2026, 2, 1), Overview.buckets(PeriodType.MONTH, emptyList(), jan).last().period.start)
    }

    @Test
    fun cardPurchasesAreSummedPerPeriod() {
        val totals = listOf(DayTotal(d(12, 1), 500, 0, cardPaise = 300), DayTotal(d(12, 19), 100, 0, cardPaise = 100), DayTotal(d(11, 30), 50, 0, cardPaise = 50))
        val month = Overview.buckets(PeriodType.MONTH, totals, today)
        assertEquals(400L, month[0].cardPaise)
        assertEquals(50L, month[1].cardPaise)
        assertEquals(600L, month[0].countedPaise) // card purchases still count as spending
        assertEquals(100L, Overview.buckets(PeriodType.DAY, totals, today)[0].cardPaise)
    }
}
