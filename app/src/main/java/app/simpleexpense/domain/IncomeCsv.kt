package app.simpleexpense.domain

import app.simpleexpense.data.Income
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** One income entry as written to the backup's income file. */
data class IncomeRow(val date: LocalDate, val amountPaise: Long, val description: String, val isSalary: Boolean)

/**
 * The income file in a backup: Date,Amount,Description,Salary (yyyy-MM-dd, rupees, free text,
 * true/false). Import skips exact duplicates of entries already in the app, counted per copy, the
 * same way the expenses file does.
 */
object IncomeCsv {
    val HEADER = listOf("Date", "Amount", "Description", "Salary")

    fun export(list: List<Income>): String = buildString {
        append(HEADER.joinToString(",")).append("\r\n")
        for (i in list) {
            append(
                listOf(i.date.toString(), Money.toPlainRupees(i.amountPaise), i.description, i.isSalary.toString())
                    .joinToString(",", transform = Csv::quote),
            ).append("\r\n")
        }
    }

    fun isIncomeFile(records: List<Csv.Record>): Boolean =
        records.firstOrNull()?.fields?.map { it.trim().lowercase() } == HEADER.map { it.lowercase() }

    data class Parsed(val rows: List<IncomeRow>, val invalid: Int, val errors: List<String>)

    fun parse(records: List<Csv.Record>): Parsed {
        val rows = mutableListOf<IncomeRow>()
        val errors = mutableListOf<String>()
        var invalid = 0
        for (rec in records.drop(1)) {
            val f = rec.fields
            val date = try { f.getOrNull(0)?.trim()?.let(LocalDate::parse) } catch (e: DateTimeParseException) { null }
            val amount = f.getOrNull(1)?.let(Money::parseRupees)
            if (f.size != HEADER.size || date == null || amount == null || amount <= 0) {
                invalid++
                if (errors.size < CsvImport.MAX_ERRORS) errors.add("Line ${rec.line}: not an income row")
                continue
            }
            rows.add(IncomeRow(date, amount, f[2].trim(), f[3].trim().equals("true", ignoreCase = true)))
        }
        return Parsed(rows, invalid, errors)
    }

    /** The rows not already present: exact duplicates are matched per copy, like the expenses import. */
    fun newRows(rows: List<IncomeRow>, existing: List<IncomeRow>): List<IncomeRow> {
        val remaining = existing.groupingBy { it }.eachCount().toMutableMap()
        return rows.filter { r ->
            val left = remaining[r] ?: 0
            if (left > 0) {
                remaining[r] = left - 1
                false
            } else {
                true
            }
        }
    }
}
