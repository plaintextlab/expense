package app.simpleexpense.domain

import app.simpleexpense.data.Category
import app.simpleexpense.data.DayTotal
import app.simpleexpense.data.Expense
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

class OverviewTest {
    private val today = LocalDate.of(2026, 12, 19)
    private val food = Category(id = 1, code = "F", name = "Food")
    private val cash = Category(id = 2, code = "W", name = "Cash", excludeFromTotals = true)

    @Test
    fun recentDaysAreTodayAndTwoBeforeIncludingEmptyOnes() {
        val expenses = listOf(
            Expense(id = 1, date = today, amountPaise = 1000, categoryId = 1, createdAt = 1),
            Expense(id = 2, date = today, amountPaise = 50000, categoryId = 2, createdAt = 2),
            Expense(id = 3, date = today.minusDays(2), amountPaise = 300, categoryId = 1, createdAt = 3),
        )
        val days = Overview.recentDays(expenses, listOf(food, cash), today)
        assertEquals(listOf(today, today.minusDays(1), today.minusDays(2)), days.map { it.date })
        assertEquals(listOf(1000L, 0L, 300L), days.map { it.subtotalPaise }) // excluded category not counted
        assertEquals(listOf(2, 0, 1), days.map { it.entries.size }) // but its entry is still listed
        assertEquals(today.minusDays(2), Overview.recentStart(today))
    }

    @Test
    fun dailyTotalsCoverSevenDaysNewestFirstWithZeros() {
        val totals = listOf(DayTotal(today, 100, 5), DayTotal(today.minusDays(6), 700, 0), DayTotal(today.minusDays(7), 999, 0))
        val daily = Overview.dailyTotals(totals, today)
        assertEquals(7, daily.size)
        assertEquals((0L..6L).map { today.minusDays(it) }, daily.map { it.date })
        assertEquals(listOf(100L, 0, 0, 0, 0, 0, 700), daily.map { it.countedPaise })
        assertEquals(5L, daily[0].excludedPaise)
    }

    @Test
    fun monthlyTotalsCoverTwelveMonthsAcrossTheYear() {
        assertEquals(LocalDate.of(2026, 1, 1), Overview.totalsStart(today))
        val totals = listOf(
            DayTotal(LocalDate.of(2026, 12, 1), 100, 0),
            DayTotal(LocalDate.of(2026, 12, 19), 50, 10),
            DayTotal(LocalDate.of(2026, 2, 28), 200, 0),
            DayTotal(LocalDate.of(2026, 1, 1), 300, 0),
            DayTotal(LocalDate.of(2026, 12, 25), 9999, 0), // future: left out
        )
        val months = Overview.monthlyTotals(totals, today)
        assertEquals(12, months.size)
        assertEquals(YearMonth.of(2026, 12), months.first().month)
        assertEquals(YearMonth.of(2026, 1), months.last().month)
        assertEquals(150L, months[0].countedPaise)
        assertEquals(10L, months[0].excludedPaise)
        assertEquals(200L, months.single { it.month == YearMonth.of(2026, 2) }.countedPaise)
        assertEquals(300L, months.last().countedPaise)
        assertEquals(0L, months.single { it.month == YearMonth.of(2026, 6) }.countedPaise)
    }

    @Test
    fun twelveMonthsFromJanuaryReachIntoLastYear() {
        val jan = LocalDate.of(2027, 1, 3)
        assertEquals(LocalDate.of(2026, 2, 1), Overview.totalsStart(jan))
        assertEquals(YearMonth.of(2026, 2), Overview.monthlyTotals(emptyList(), jan).last().month)
    }
}
