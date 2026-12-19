package app.simpleexpense.domain

import app.simpleexpense.data.Card

/** One card as written to the backup's cards file. */
data class CardRow(val name: String, val statementDay: Int, val dueDay: Int?, val sortOrder: Int, val archived: Boolean)

/**
 * The cards file in a backup: Name,StatementDay,DueDay,SortOrder,Archived (DueDay may be empty).
 * Expenses name their card; this file brings back each card's billing days.
 */
object CardCsv {
    val HEADER = listOf("Name", "StatementDay", "DueDay", "SortOrder", "Archived")

    fun export(cards: List<Card>): String = buildString {
        append(HEADER.joinToString(",")).append("\r\n")
        for (c in cards.sortedWith(compareBy({ it.sortOrder }, { it.id }))) {
            append(
                listOf(c.name, c.statementDay.toString(), c.dueDay?.toString() ?: "", c.sortOrder.toString(), c.archived.toString())
                    .joinToString(",", transform = Csv::quote),
            ).append("\r\n")
        }
    }

    fun isCardFile(records: List<Csv.Record>): Boolean =
        records.firstOrNull()?.fields?.map { it.trim().lowercase() } == HEADER.map { it.lowercase() }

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
            if (f.size != HEADER.size || name.isEmpty() || day !in 1..31 || (dueText.isNotEmpty() && due !in 1..31) || order == null) {
                invalid++
                if (errors.size < CsvImport.MAX_ERRORS) errors.add("Line ${rec.line}: not a card row")
                continue
            }
            rows.add(CardRow(name, day!!, due, order, f[4].trim().equals("true", ignoreCase = true)))
        }
        return Parsed(rows, invalid, errors)
    }
}
