package app.simpleexpense.domain

import java.time.LocalDate
import java.time.format.DateTimeParseException

/** One expense as it appears in CSV: the category is referenced by its code. */
data class CsvRow(
    val date: LocalDate,
    val amountPaise: Long,
    val description: String,
    val categoryCode: String,
    /** Name of the credit card it was bought on, or empty (the optional 5th column, Card). */
    val card: String = "",
    /** For a card bill payment: the name of the card it pays (the optional 6th column, PaysCard). */
    val paysCard: String = "",
)

/**
 * RFC 4180 CSV: comma-separated, CRLF line endings, fields containing a comma, double quote,
 * CR or LF are enclosed in double quotes, and embedded quotes are doubled.
 * Format: Date,Amount,Description,Category,Card,PaysCard (yyyy-MM-dd, rupees, free text, category
 * code, card bought on, card a bill payment pays). The last two are optional on import, so 4- and
 * 5-column files still work.
 */
object Csv {
    val HEADER = listOf("Date", "Amount", "Description", "Category", "Card", "PaysCard")

    /** Headers of shorter files: older exports or hand-made ones. */
    val SHORT_HEADERS = listOf(HEADER.take(4), HEADER.take(5))
    private const val EOL = "\r\n"

    /** Values v0.1.10 wrote (or a person might type) to mean "on the card" before cards had names. */
    fun isCardValue(field: String): Boolean = field.trim().lowercase() in setOf("card", "yes", "y", "true", "1")

    fun export(rows: List<CsvRow>): String = buildString {
        appendRecord(HEADER)
        for (r in rows) {
            appendRecord(
                listOf(r.date.toString(), Money.toPlainRupees(r.amountPaise), r.description, r.categoryCode, r.card, r.paysCard),
            )
        }
    }

    private fun StringBuilder.appendRecord(fields: List<String>) {
        fields.forEachIndexed { i, f ->
            if (i > 0) append(',')
            append(quote(f))
        }
        append(EOL)
    }

    fun quote(field: String): String =
        if (field.any { it == ',' || it == '"' || it == '\r' || it == '\n' }) {
            "\"" + field.replace("\"", "\"\"") + "\""
        } else {
            field
        }

    data class Record(val line: Int, val fields: List<String>)

    /**
     * Parses CSV text into records. Accepts CRLF or LF line endings, a leading UTF-8 BOM,
     * and quoted fields spanning lines. Blank lines are skipped.
     * @throws IllegalArgumentException on an unterminated quoted field.
     */
    fun parse(text: String): List<Record> {
        val s = text.removePrefix("\uFEFF")
        val records = mutableListOf<Record>()
        val fields = mutableListOf<String>()
        val field = StringBuilder()
        var inQuotes = false
        var line = 1
        var recordLine = 1
        var i = 0

        fun endRecord() {
            fields.add(field.toString())
            field.setLength(0)
            val blank = fields.size == 1 && fields[0].isEmpty()
            if (!blank) records.add(Record(recordLine, fields.toList()))
            fields.clear()
        }

        while (i < s.length) {
            val c = s[i]
            if (inQuotes) {
                when {
                    c == '"' && i + 1 < s.length && s[i + 1] == '"' -> { field.append('"'); i++ }
                    c == '"' -> inQuotes = false
                    else -> { if (c == '\n') line++; field.append(c) }
                }
            } else {
                when (c) {
                    '"' -> if (field.isEmpty()) inQuotes = true else field.append(c)
                    ',' -> { fields.add(field.toString()); field.setLength(0) }
                    '\r' -> {
                        if (i + 1 < s.length && s[i + 1] == '\n') i++
                        endRecord(); line++; recordLine = line
                    }
                    '\n' -> { endRecord(); line++; recordLine = line }
                    else -> field.append(c)
                }
            }
            i++
        }
        require(!inQuotes) { "Unterminated quoted field starting on line $recordLine" }
        if (field.isNotEmpty() || fields.isNotEmpty()) endRecord()
        return records
    }
}

data class ImportResult(
    val imported: Int,
    /** Exact duplicates of rows already in the database. */
    val skipped: Int,
    /** Rows that could not be read (bad date, amount, or column count). */
    val invalid: Int,
    val newCategories: List<String>,
    /** Up to [CsvImport.MAX_ERRORS] human-readable problems, e.g. "Line 7: bad date '2024-13-01'". */
    val errors: List<String>,
    val kind: ImportKind = ImportKind.EXPENSES,
    /** Categories or cards file: existing ones whose details were restored from the file. */
    val updated: Int = 0,
    /** Expenses file: card names that were not in the app and were added. */
    val newCards: List<String> = emptyList(),
)

enum class ImportKind { EXPENSES, CATEGORIES, CARDS, INCOME }

object CsvImport {
    const val MAX_ERRORS = 10

    data class Plan(
        val toInsert: List<CsvRow>,
        /** Upper-case codes to create, in first-seen order. */
        val newCategoryCodes: List<String>,
        val result: ImportResult,
    )

    private data class Key(val date: LocalDate, val amountPaise: Long, val description: String, val code: String)

    private fun CsvRow.key() = Key(date, amountPaise, description.trim(), categoryCode.trim().uppercase())

    /**
     * Decides what to insert. A row is skipped when it is an exact duplicate
     * (same date, amount, description and category) of a row already stored. Duplicates are
     * matched as a multiset: if the database holds the same row twice and the file has it three
     * times, one is imported. So re-importing an export changes nothing, and importing an export
     * into an empty database reproduces it exactly, repeated identical entries included.
     */
    fun plan(text: String, existing: List<CsvRow>, existingCodes: List<String>): Plan {
        val remaining = existing.groupingBy { it.key() }.eachCount().toMutableMap()
        val knownCodes = existingCodes.map { it.trim().uppercase() }.toMutableSet()
        val newCodes = mutableListOf<String>()
        val toInsert = mutableListOf<CsvRow>()
        val errors = mutableListOf<String>()
        var skipped = 0
        var invalid = 0

        fun fail(line: Int, msg: String) {
            invalid++
            if (errors.size < MAX_ERRORS) errors.add("Line $line: $msg")
        }

        val records = try {
            Csv.parse(text)
        } catch (e: IllegalArgumentException) {
            return Plan(emptyList(), emptyList(), ImportResult(0, 0, 1, emptyList(), listOf(e.message ?: "Invalid CSV")))
        }

        records.forEachIndexed { index, rec ->
            val f = rec.fields
            val lower = f.map { it.trim().lowercase() }
            val isHeader = (Csv.SHORT_HEADERS + listOf(Csv.HEADER)).any { h -> lower == h.map { it.lowercase() } }
            if (index == 0 && isHeader) return@forEachIndexed
            if (f.size !in 4..6) return@forEachIndexed fail(rec.line, "expected 4 to 6 columns, found ${f.size}")
            val date = try {
                LocalDate.parse(f[0].trim())
            } catch (e: DateTimeParseException) {
                return@forEachIndexed fail(rec.line, "bad date '${f[0]}'")
            }
            val amount = Money.parseRupees(f[1])
            if (amount == null || amount <= 0) return@forEachIndexed fail(rec.line, "bad amount '${f[1]}'")
            val code = f[3].trim().uppercase()
            if (code.isEmpty()) return@forEachIndexed fail(rec.line, "missing category")

            val row = CsvRow(date, amount, f[2].trim(), code, card = f.getOrNull(4)?.trim().orEmpty(), paysCard = f.getOrNull(5)?.trim().orEmpty())
            val key = row.key()
            val left = remaining[key] ?: 0
            if (left > 0) {
                remaining[key] = left - 1
                skipped++
                return@forEachIndexed
            }
            if (knownCodes.add(code)) newCodes.add(code)
            toInsert.add(row)
        }

        return Plan(
            toInsert = toInsert,
            newCategoryCodes = newCodes,
            result = ImportResult(toInsert.size, skipped, invalid, newCodes, errors),
        )
    }
}
