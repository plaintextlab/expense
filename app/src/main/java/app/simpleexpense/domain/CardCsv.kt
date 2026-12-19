package app.simpleexpense.domain

import app.simpleexpense.data.Card
import java.time.LocalDate
import java.time.format.DateTimeParseException

/** One card as written to the backup's cards file. */
data class CardRow(
    val name: String,
    val statementDay: Int,
    val dueDay: Int?,
    val sortOrder: Int,
    val archived: Boolean,
    val openingBalancePaise: Long = 0,
    val openingDate: LocalDate? = null,
)

/**
 * The cards file in a backup: Name,StatementDay,DueDay,SortOrder,Archived,OpeningBalance,OpeningDate
 * (DueDay and the opening fields may be empty; files without the last two columns still import).
 * Expenses name their card; this file brings back each card's billing days and starting balance.
 */
object CardCsv {
    val HEADER = listOf("Name", "StatementDay", "DueDay", "SortOrder", "Archived", "OpeningBalance", "OpeningDate")
    private const val BASIC = 5

    fun export(cards: List<Card>): String = buildString {
        append(HEADER.joinToString(",")).append("\r\n")
        for (c in cards.sortedWith(compareBy({ it.sortOrder }, { it.id }))) {
            append(
                listOf(
                    c.name, c.statementDay.toString(), c.dueDay?.toString() ?: "", c.sortOrder.toString(), c.archived.toString(),
                    if (c.openingDate != null) Money.toPlainRupees(c.openingBalancePaise) else "", c.openingDate?.toString() ?: "",
                ).joinToString(",", transform = Csv::quote),
            ).append("\r\n")
        }
    }

    fun isCardFile(records: List<Csv.Record>): Boolean {
        val header = records.firstOrNull()?.fields?.map { it.trim().lowercase() } ?: return false
        return header == HEADER.map { it.lowercase() } || header == HEADER.take(BASIC).map { it.lowercase() }
    }

    data class Parsed(val rows: List<CardRow>, val invalid: Int, val errors: List<String>)

    fun parse(records: List<Csv.Record>): Parsed {
        val rows = mutableListOf<CardRow>()
        val errors = mutableListOf<String>()
        var invalid = 0
        for (rec in records.drop(1)) {
            val f = rec.fields
            val name = f.getOrNull(0)?.trim().orEmpty()
            val day = f.getOrNull(1)?.trim()?.toIntOrNull()
            val dueText = f.getOrNull(2)?.trim().orEmpty()
            val due = dueText.toIntOrNull()
            val order = f.getOrNull(3)?.trim()?.toIntOrNull()
            val balanceText = f.getOrNull(5)?.trim().orEmpty()
            val dateText = f.getOrNull(6)?.trim().orEmpty()
            val balance = if (balanceText.isEmpty()) 0L else Money.parseRupees(balanceText)
            val date = if (dateText.isEmpty()) null else try { LocalDate.parse(dateText) } catch (e: DateTimeParseException) { null }
            val ok = (f.size == BASIC || f.size == HEADER.size) && name.isNotEmpty() && day in 1..31 &&
                (dueText.isEmpty() || due in 1..31) && order != null && balance != null && (dateText.isEmpty() || date != null) &&
                (balanceText.isEmpty() == dateText.isEmpty())
            if (!ok) {
                invalid++
                if (errors.size < CsvImport.MAX_ERRORS) errors.add("Line ${rec.line}: not a card row")
                continue
            }
            rows.add(CardRow(name, day!!, due, order!!, f[4].trim().equals("true", ignoreCase = true), balance ?: 0, date))
        }
        return Parsed(rows, invalid, errors)
    }
}
