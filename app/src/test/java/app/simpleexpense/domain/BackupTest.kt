package app.simpleexpense.domain

import app.simpleexpense.data.Category
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class BackupTest {
    private val today = LocalDate.of(2026, 12, 19)

    @Test
    fun fileNamesCarryTheDate() {
        assertEquals("expense-backup-2026-12-19.csv", BackupFiles.expensesName(today))
        assertEquals("expense-categories-2026-12-19.csv", BackupFiles.categoriesName(today))
        assertEquals(today, BackupFiles.dateOf(BackupFiles.cardsName(today)))
        assertEquals(today, BackupFiles.dateOf("expense-backup-2026-12-19.csv"))
        assertEquals(today, BackupFiles.dateOf("expense-categories-2026-12-19.csv"))
        assertNull(BackupFiles.dateOf("expenses-2026-12-19.csv")) // a manual export: not ours to prune
        assertNull(BackupFiles.dateOf("expense-backup-notadate.csv"))
        assertNull(BackupFiles.dateOf("holiday.jpg"))
    }

    @Test
    fun keepsTheNewestFourteenDaysAndNeverTouchesOtherFiles() {
        val days = (0L until 20L).map { today.minusDays(it) }
        val names = days.flatMap { listOf(BackupFiles.expensesName(it), BackupFiles.categoriesName(it)) } +
            listOf("expenses-2026-01-01.csv", "notes.txt")
        val gone = BackupFiles.toDelete(names, today)
        assertEquals(12, gone.size) // 6 oldest days x 2 files
        assertTrue(gone.all { BackupFiles.dateOf(it)!!.isBefore(today.minusDays(13)) })
        assertFalse("expenses-2026-01-01.csv" in gone)
        assertFalse("notes.txt" in gone)
    }

    @Test
    fun gapsDoNotShortenRetention() {
        // Phone off for a month: the 14 newest backup days are kept even though they are spread out.
        val names = (0L until 14L).map { BackupFiles.expensesName(today.minusDays(it * 3)) }
        assertEquals(emptyList<String>(), BackupFiles.toDelete(names, today))
    }

    @Test
    fun categoriesFileRoundTrip() {
        val cats = listOf(
            Category(id = 1, code = "F", name = "Food, \"home\"", sortOrder = 0),
            Category(id = 2, code = "W", name = "Cash withdrawal", excludeFromTotals = true, sortOrder = 1),
            Category(id = 3, code = "OLD", name = "Old stuff", sortOrder = 2, archived = true),
        )
        val records = Csv.parse(CategoryCsv.export(cats))
        assertTrue(CategoryCsv.isCategoryFile(records))
        val parsed = CategoryCsv.parse(records)
        assertEquals(0, parsed.invalid)
        assertEquals(
            cats.map { CategoryRow(it.code, it.name, it.excludeFromTotals, it.sortOrder, it.archived) },
            parsed.rows,
        )
    }

    @Test
    fun expensesFileIsNotMistakenForCategories() {
        val records = Csv.parse(Csv.export(listOf(CsvRow(today, 100, "x", "F"))))
        assertFalse(CategoryCsv.isCategoryFile(records))
    }
}
