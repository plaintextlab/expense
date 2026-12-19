package app.simpleexpense.domain

import app.simpleexpense.data.Category
import app.simpleexpense.data.Expense
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

class TotalsTest {
    private val food = Category(id = 1, code = "F", name = "Food", sortOrder = 0)
    private val fast = Category(id = 2, code = "FF", name = "Fast food", sortOrder = 1)
    private val cash = Category(id = 3, code = "W", name = "Cash withdrawal", excludeFromTotals = true, sortOrder = 2)
    private val card = Category(id = 4, code = "CC", name = "Card bill", excludeFromTotals = true, sortOrder = 3)
    private val cats = listOf(food, fast, cash, card)

    private val d1 = LocalDate.of(2024, 3, 4)
    private val d2 = LocalDate.of(2024, 3, 5)
    private var nextId = 1L
    private fun e(date: LocalDate, paise: Long, cat: Category) =
        Expense(id = nextId, date = date, amountPaise = paise, categoryId = cat.id, createdAt = nextId++)

    @Test
    fun totalExcludesFlaggedCategories() {
        val s = Totals.summarize(
            listOf(e(d1, 30000, food), e(d1, 10000, fast), e(d1, 500000, cash), e(d2, 2500000, card)),
            cats,
        )
        assertEquals(40000, s.totalPaise)
        assertEquals(3000000, s.excludedPaise)
    }

    @Test
    fun breakdownSortedByAmountWithPercentOfCountedTotal() {
        val s = Totals.summarize(
            listOf(e(d1, 10000, food), e(d1, 30000, fast), e(d2, 500000, cash)),
            cats,
        )
        assertEquals(listOf("FF", "F", "W"), s.breakdown.map { it.category.code })
        assertEquals(75.0, s.breakdown[0].percent!!, 1e-9)
        assertEquals(25.0, s.breakdown[1].percent!!, 1e-9)
        assertNull("excluded categories carry no percentage", s.breakdown[2].percent)
    }

    @Test
    fun dailySubtotalsIgnoreExcludedAndNewestDayFirst() {
        val s = Totals.summarize(
            listOf(e(d1, 10000, food), e(d1, 900000, cash), e(d2, 2000, fast), e(d2, 3000, food)),
            cats,
        )
        assertEquals(listOf(d2, d1), s.days.map { it.date })
        assertEquals(5000, s.days[0].subtotalPaise)
        assertEquals(10000, s.days[1].subtotalPaise)
        assertEquals(2, s.days[1].entries.size)
    }

    @Test
    fun onlyExcludedExpensesGiveZeroTotal() {
        val s = Totals.summarize(listOf(e(d1, 100000, cash)), cats)
        assertEquals(0, s.totalPaise)
        assertEquals(100000, s.excludedPaise)
    }

    @Test
    fun emptyPeriod() {
        val s = Totals.summarize(emptyList(), cats)
        assertEquals(0, s.totalPaise)
        assertEquals(0, s.excludedPaise)
        assertEquals(emptyList<CategoryShare>(), s.breakdown)
        assertEquals(emptyList<DayGroup>(), s.days)
    }
}
