package app.simpleexpense.domain

import app.simpleexpense.data.Category
import app.simpleexpense.data.CategoryTotal
import app.simpleexpense.data.Income
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BudgetsTest {
    private val food = Category(id = 1, code = "F", name = "Food", sortOrder = 0, budgetPaise = 500_000)
    private val fun_ = Category(id = 2, code = "O", name = "Outing", sortOrder = 1, budgetPaise = 100_000)
    private val misc = Category(id = 3, code = "X", name = "Misc", sortOrder = 2)
    private val cash = Category(id = 4, code = "W", name = "Cash", sortOrder = 3, excludeFromTotals = true, budgetPaise = 999)

    @Test
    fun leftOverAndTotals() {
        val s = Budgets.summarize(
            listOf(food, fun_, misc, cash),
            listOf(CategoryTotal(1, 320_000, 10), CategoryTotal(2, 140_000, 3), CategoryTotal(3, 50_000, 2), CategoryTotal(4, 1_000_000, 1)),
        )
        // Over budget comes first; transfers never get a line.
        assertEquals(listOf("O", "F"), s.lines.map { it.category.code })
        val outing = s.lines[0]
        assertTrue(outing.over)
        assertEquals(-40_000, outing.leftPaise)
        assertEquals(180_000, s.lines[1].leftPaise)
        assertFalse(s.lines[1].over)
        assertEquals(600_000, s.totalBudgetPaise)
        assertEquals(460_000, s.budgetedSpentPaise)
        assertEquals(140_000, s.totalLeftPaise)
        assertEquals(40_000, s.overPaise)
        assertEquals(50_000, s.unbudgetedSpentPaise)
    }

    @Test
    fun aBudgetWithNothingSpentShowsInFull() {
        val s = Budgets.summarize(listOf(food), emptyList())
        assertEquals(500_000, s.lines.single().leftPaise)
    }

    @Test
    fun statusAndPerDay() {
        assertEquals("₹1,800 left", Budgets.status(180_000))
        assertEquals("Nothing left", Budgets.status(0))
        assertEquals("₹400 over", Budgets.status(-40_000))
        assertEquals(10_000, Budgets.perDay(100_000, 10))
        assertEquals(0, Budgets.perDay(-5, 10))
    }

    @Test
    fun incomeFileRoundTripAndDuplicates() {
        val list = listOf(
            Income(id = 1, date = LocalDate.of(2026, 12, 1), amountPaise = 5_000_000, description = "Salary, Dec", isSalary = true, createdAt = 0),
            Income(id = 2, date = LocalDate.of(2026, 12, 9), amountPaise = 25_050, description = "", isSalary = false, createdAt = 0),
        )
        val records = Csv.parse(IncomeCsv.export(list))
        assertTrue(IncomeCsv.isIncomeFile(records))
        assertFalse(CategoryCsv.isCategoryFile(records))
        val parsed = IncomeCsv.parse(records)
        assertEquals(0, parsed.invalid)
        val rows = list.map { IncomeRow(it.date, it.amountPaise, it.description, it.isSalary) }
        assertEquals(rows, parsed.rows)
        assertEquals(emptyList<IncomeRow>(), IncomeCsv.newRows(parsed.rows, rows))
        assertEquals(rows.take(1), IncomeCsv.newRows(parsed.rows, rows.drop(1)))
    }

    @Test
    fun categoriesFileKeepsBudgetsAndReadsOldFiles() {
        val records = Csv.parse(CategoryCsv.export(listOf(food, misc)))
        val parsed = CategoryCsv.parse(records)
        assertTrue(parsed.hasBudgets)
        assertEquals(listOf(500_000L, null), parsed.rows.map { it.budgetPaise })

        val old = Csv.parse("Code,Name,ExcludeFromTotals,SortOrder,Archived\r\nF,Food,false,0,false\r\n")
        assertTrue(CategoryCsv.isCategoryFile(old))
        val oldParsed = CategoryCsv.parse(old)
        assertFalse(oldParsed.hasBudgets)
        assertEquals(0, oldParsed.invalid)
        assertEquals("Food", oldParsed.rows.single().name)
    }

    @Test
    fun investmentsTravelInTheCategoriesFile() {
        val inv = Category(id = 9, code = "INV", name = "Investment", excludeFromTotals = true, isInvestment = true)
        val parsed = CategoryCsv.parse(Csv.parse(CategoryCsv.export(listOf(food, inv))))
        assertTrue(parsed.hasInvestments)
        assertEquals(listOf(true, false), parsed.rows.sortedByDescending { it.isInvestment }.map { it.isInvestment })
        val old = CategoryCsv.parse(Csv.parse("Code,Name,ExcludeFromTotals,SortOrder,Archived,Budget,Color\r\nF,Food,false,0,false,,#E02020\r\n"))
        assertEquals(0, old.invalid)
        assertFalse(old.hasInvestments)
        assertTrue(old.hasBudgets)
    }
}
