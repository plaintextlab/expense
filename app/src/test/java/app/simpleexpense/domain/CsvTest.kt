package app.simpleexpense.domain

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class CsvTest {
    private val d = LocalDate.of(2024, 3, 5)

    @Test
    fun quotingRules() {
        assertEquals("plain", Csv.quote("plain"))
        assertEquals("\"a,b\"", Csv.quote("a,b"))
        assertEquals("\"say \"\"hi\"\"\"", Csv.quote("say \"hi\""))
        assertEquals("\"two\nlines\"", Csv.quote("two\nlines"))
        assertEquals("", Csv.quote(""))
    }

    @Test
    fun exportFormat() {
        val text = Csv.export(listOf(CsvRow(d, 12050, "Tea, \"masala\"", "FF"), CsvRow(d, 999900, "Phone", "X", card = "HDFC")))
        assertEquals(
            "Date,Amount,Description,Category,Card,PaysCard\r\n" +
                "2024-03-05,120.50,\"Tea, \"\"masala\"\"\",FF,,\r\n" +
                "2024-03-05,9999,Phone,X,HDFC,\r\n",
            text,
        )
    }

    @Test
    fun parseQuotedFields() {
        val recs = Csv.parse("a,\"b,c\",\"d \"\"e\"\"\",\"\"\r\n\"multi\nline\",x,y,z\n")
        assertEquals(listOf("a", "b,c", "d \"e\"", ""), recs[0].fields)
        assertEquals(listOf("multi\nline", "x", "y", "z"), recs[1].fields)
        assertEquals(2, recs.size)
    }

    @Test
    fun parseToleratesBomLfAndMissingFinalNewline() {
        val recs = Csv.parse("\uFEFFDate,Amount,Description,Category\n2024-03-05,10,,F")
        assertEquals(2, recs.size)
        assertEquals("Date", recs[0].fields[0])
        assertEquals(listOf("2024-03-05", "10", "", "F"), recs[1].fields)
    }

    @Test
    fun roundTripIntoEmptyDatabaseGivesIdenticalRows() {
        val rows = listOf(
            CsvRow(LocalDate.of(2023, 12, 31), 1, "", "F"),
            CsvRow(d, 12050, "Tea, \"masala\" & samosa", "FF"),
            CsvRow(d, 12050, "Tea, \"masala\" & samosa", "FF"), // identical entries are both kept
            CsvRow(d, 99999999, "Rent\r\nMarch", "H"),
            CsvRow(d, 500000, "ATM", "W"),
            CsvRow(LocalDate.of(2024, 2, 29), 4200, "  ", "NEW"),
        )
        val plan = CsvImport.plan(Csv.export(rows), existing = emptyList(), existingCodes = listOf("F", "FF", "H", "W"))
        // Descriptions are trimmed on save, so compare against the trimmed form.
        assertEquals(rows.map { it.copy(description = it.description.trim()) }, plan.toInsert)
        assertEquals(listOf("NEW"), plan.newCategoryCodes)
        assertEquals(ImportResult(6, 0, 0, listOf("NEW"), emptyList()), plan.result)
    }

    @Test
    fun reimportingAnExportSkipsEverything() {
        val rows = listOf(CsvRow(d, 100, "x", "F"), CsvRow(d, 100, "x", "F"), CsvRow(d, 200, "y", "FF"))
        val plan = CsvImport.plan(Csv.export(rows), existing = rows, existingCodes = listOf("F", "FF"))
        assertEquals(0, plan.result.imported)
        assertEquals(3, plan.result.skipped)
    }

    @Test
    fun duplicatesMatchedAsMultiset() {
        val existing = listOf(CsvRow(d, 100, "x", "F"))
        val text = "2024-03-05,1,x,F\r\n2024-03-05,1,x,F\r\n2024-03-05,1,X,F\r\n"
        val plan = CsvImport.plan(text, existing, listOf("F"))
        assertEquals(1, plan.result.skipped)
        assertEquals(2, plan.result.imported) // second copy, and "X" differs from "x"
    }

    @Test
    fun categoryCodesCaseInsensitive() {
        val plan = CsvImport.plan("2024-03-05,1,,ff\r\n2024-03-05,2,,zz\r\n2024-03-05,3,,ZZ\r\n", emptyList(), listOf("FF"))
        assertEquals(listOf("ZZ"), plan.newCategoryCodes)
        assertEquals(listOf("FF", "ZZ", "ZZ"), plan.toInsert.map { it.categoryCode })
    }

    @Test
    fun invalidRowsReported() {
        val text = "Date,Amount,Description,Category\n" +
            "2024-13-01,10,,F\n" +
            "2024-03-05,abc,,F\n" +
            "2024-03-05,0,,F\n" +
            "2024-03-05,10,,\n" +
            "2024-03-05,10\n" +
            "2024-03-05,10,ok,F\n"
        val plan = CsvImport.plan(text, emptyList(), listOf("F"))
        assertEquals(1, plan.result.imported)
        assertEquals(5, plan.result.invalid)
        assertTrue(plan.result.errors[0].startsWith("Line 2:"))
    }

    @Test
    fun unterminatedQuoteIsReportedNotThrown() {
        val plan = CsvImport.plan("2024-03-05,10,\"oops,F\n", emptyList(), listOf("F"))
        assertEquals(0, plan.result.imported)
        assertEquals(1, plan.result.invalid)
    }

    @Test
    fun cardColumnRoundTripsAndIsOptional() {
        val rows = listOf(CsvRow(d, 100, "Shoes", "X", card = "Amex, gold"), CsvRow(d, 200, "Tea", "F"))
        val plan = CsvImport.plan(Csv.export(rows), emptyList(), listOf("F", "X"))
        assertEquals(rows, plan.toInsert)

        // Files without the Card column still import, as bank / cash; v0.1.10's "card" is kept for the repository to map.
        val old = "Date,Amount,Description,Category\r\n2024-03-05,1,a,F\r\n2024-03-05,2,b,F,yes\r\n"
        val p2 = CsvImport.plan(old, emptyList(), listOf("F"))
        assertEquals(listOf("", "yes"), p2.toInsert.map { it.card })
        assertTrue(Csv.isCardValue("yes") && Csv.isCardValue("Card") && !Csv.isCardValue("HDFC"))
        assertEquals(0, p2.result.invalid)
    }

    @Test
    fun paysCardColumnRoundTrips() {
        val rows = listOf(CsvRow(d, 500000, "HDFC bill", "CC", paysCard = "HDFC"), CsvRow(d, 100, "Tea", "F", card = "SBI"))
        assertEquals(rows, CsvImport.plan(Csv.export(rows), emptyList(), listOf("CC", "F")).toInsert)
    }

    @Test
    fun reimportingWithCardFlagSkipsDuplicates() {
        val existing = listOf(CsvRow(d, 100, "Shoes", "X"))
        val plan = CsvImport.plan(Csv.export(listOf(CsvRow(d, 100, "Shoes", "X", card = "HDFC"))), existing, listOf("X"))
        assertEquals(0, plan.result.imported)
        assertEquals(1, plan.result.skipped)
    }
}
