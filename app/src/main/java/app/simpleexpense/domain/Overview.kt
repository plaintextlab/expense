package app.simpleexpense.domain

import app.simpleexpense.data.Category
import app.simpleexpense.data.DayTotal
import app.simpleexpense.data.Expense
import java.time.LocalDate
import java.time.YearMonth

data class MonthTotal(val month: YearMonth, val countedPaise: Long, val excludedPaise: Long)

/**
 * History's overview: every entry of the last [RECENT_DAYS] days, daily totals for the last
 * [DAILY_DAYS] days, and monthly totals for the last [MONTHS] months. Anything older is looked
 * up one day at a time. All lists are newest first and include empty days/months as zero.
 */
object Overview {
    const val RECENT_DAYS = 3
    const val DAILY_DAYS = 7
    const val MONTHS = 12

    /** First day covered by the overview's totals query: the 1st of the month 11 months ago. */
    fun totalsStart(today: LocalDate): LocalDate = YearMonth.from(today).minusMonths(MONTHS - 1L).atDay(1)

    fun recentStart(today: LocalDate): LocalDate = today.minusDays(RECENT_DAYS - 1L)

    /** The last [RECENT_DAYS] days with their entries; a day with none is present and empty. */
    fun recentDays(expenses: List<Expense>, categories: List<Category>, today: LocalDate): List<DayGroup> {
        val byDate = Totals.summarize(expenses, categories).days.associateBy { it.date }
        return (0 until RECENT_DAYS).map { today.minusDays(it.toLong()) }
            .map { d -> byDate[d] ?: DayGroup(d, 0, emptyList()) }
    }

    fun dailyTotals(totals: List<DayTotal>, today: LocalDate): List<DayTotal> {
        val byDate = totals.associateBy { it.date }
        return (0 until DAILY_DAYS).map { today.minusDays(it.toLong()) }
            .map { d -> byDate[d] ?: DayTotal(d, 0, 0) }
    }

    /** Entries dated after today are left out; they can still be found by date. */
    fun monthlyTotals(totals: List<DayTotal>, today: LocalDate): List<MonthTotal> {
        val byMonth = totals.filter { !it.date.isAfter(today) }.groupBy { YearMonth.from(it.date) }
        val thisMonth = YearMonth.from(today)
        return (0 until MONTHS).map { thisMonth.minusMonths(it.toLong()) }.map { m ->
            val days = byMonth[m].orEmpty()
            MonthTotal(m, days.sumOf { it.countedPaise }, days.sumOf { it.excludedPaise })
        }
    }
}
