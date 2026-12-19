package app.simpleexpense.domain

import app.simpleexpense.data.Category

/** One category as written to the backup's categories file. */
data class CategoryRow(
    val code: String,
    val name: String,
    val excludeFromTotals: Boolean,
    val sortOrder: Int,
    val archived: Boolean,
)

/**
 * The categories file in a backup: Code,Name,ExcludeFromTotals,SortOrder,Archived (RFC 4180,
 * booleans as true/false). The expenses CSV only names categories by code, so this file is what
 * brings back names, "excluded" flags, order and archiving when restoring.
 */
object CategoryCsv {
    val HEADER = listOf("Code", "Name", "ExcludeFromTotals", "SortOrder", "Archived")

    fun export(categories: List<Category>): String = buildString {
        append(HEADER.joinToString(",")).append("\r\n")
        for (c in categories.sortedWith(compareBy({ it.sortOrder }, { it.id }))) {
            append(
                listOf(c.code, c.name, c.excludeFromTotals.toString(), c.sortOrder.toString(), c.archived.toString())
                    .joinToString(",", transform = Csv::quote),
            ).append("\r\n")
        }
    }

    /** True when [records] start with this file's header, so Import can tell the two files apart. */
    fun isCategoryFile(records: List<Csv.Record>): Boolean =
        records.firstOrNull()?.fields?.map { it.trim().lowercase() } == HEADER.map { it.lowercase() }

    data class Parsed(val rows: List<CategoryRow>, val invalid: Int, val errors: List<String>)

    fun parse(records: List<Csv.Record>): Parsed {
        val rows = mutableListOf<CategoryRow>()
        val errors = mutableListOf<String>()
        var invalid = 0
        for (rec in records.drop(1)) {
            val f = rec.fields
            val code = f.getOrNull(0)?.trim()?.uppercase().orEmpty()
            val order = f.getOrNull(3)?.trim()?.toIntOrNull()
            if (f.size != HEADER.size || code.isEmpty() || order == null) {
                invalid++
                if (errors.size < CsvImport.MAX_ERRORS) errors.add("Line ${rec.line}: not a category row")
                continue
            }
            rows.add(
                CategoryRow(
                    code = code,
                    name = f[1].trim().ifEmpty { code },
                    excludeFromTotals = f[2].trim().equals("true", ignoreCase = true),
                    sortOrder = order,
                    archived = f[4].trim().equals("true", ignoreCase = true),
                ),
            )
        }
        return Parsed(rows, invalid, errors)
    }
}
