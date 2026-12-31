package app.simpleexpense.domain

import app.simpleexpense.data.Category

/** One category as written to the backup's categories file. */
data class CategoryRow(
    val code: String,
    val name: String,
    val excludeFromTotals: Boolean,
    val sortOrder: Int,
    val archived: Boolean,
    /** Budget per pay period, or null for none. */
    val budgetPaise: Long? = null,
    /** One of CategoryColors.ALL, or null when the file has none. */
    val color: Int? = null,
    val isInvestment: Boolean = false,
)

/**
 * The categories file in a backup: Code,Name,ExcludeFromTotals,SortOrder,Archived,Budget,Color,Investment (RFC
 * 4180, booleans as true/false, Budget in rupees or empty, Color like #E02020 or empty). The expenses CSV only names categories by
 * code, so this file is what brings back names, "excluded" flags, order, archiving, budgets and
 * colours when restoring. Older files without the Budget, Color or Investment column still import and leave
 * those alone.
 */
object CategoryCsv {
    val HEADER = listOf("Code", "Name", "ExcludeFromTotals", "SortOrder", "Archived", "Budget", "Color", "Investment")
    private const val BASIC = 5
    private const val WITH_BUDGET = 6

    fun export(categories: List<Category>): String = buildString {
        append(HEADER.joinToString(",")).append("\r\n")
        for (c in categories.sortedWith(compareBy({ it.sortOrder }, { it.id }))) {
            append(
                listOf(
                    c.code, c.name, c.excludeFromTotals.toString(), c.sortOrder.toString(), c.archived.toString(),
                    c.budgetPaise?.let(Money::toPlainRupees).orEmpty(), CategoryColors.hexOf(c.color), c.isInvestment.toString(),
                ).joinToString(",", transform = Csv::quote),
            ).append("\r\n")
        }
    }

    private fun header(records: List<Csv.Record>): List<String>? = records.firstOrNull()?.fields?.map { it.trim().lowercase() }

    /** True when [records] start with this file's header (with or without the later columns), so Import can tell the files apart. */
    fun isCategoryFile(records: List<Csv.Record>): Boolean {
        val h = header(records) ?: return false
        return h.size in BASIC..HEADER.size && h == HEADER.take(h.size).map { it.lowercase() }
    }

    /** [hasBudgets] and [hasInvestments] are false for files from before those: importing must not clear them. */
    data class Parsed(val rows: List<CategoryRow>, val invalid: Int, val errors: List<String>, val hasBudgets: Boolean = true, val hasInvestments: Boolean = true)

    fun parse(records: List<Csv.Record>): Parsed {
        val columns = header(records)?.size?.coerceIn(BASIC, HEADER.size) ?: HEADER.size
        val rows = mutableListOf<CategoryRow>()
        val errors = mutableListOf<String>()
        var invalid = 0
        for (rec in records.drop(1)) {
            val f = rec.fields
            val code = f.getOrNull(0)?.trim()?.uppercase().orEmpty()
            val order = f.getOrNull(3)?.trim()?.toIntOrNull()
            val budgetText = f.getOrNull(5)?.trim().orEmpty()
            val budget = if (budgetText.isEmpty()) null else Money.parseRupees(budgetText)
            if (f.size != columns || code.isEmpty() || order == null || (budgetText.isNotEmpty() && (budget == null || budget < 0))) {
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
                    budgetPaise = budget?.takeIf { it > 0 },
                    color = f.getOrNull(6)?.let(CategoryColors::parse),
                    isInvestment = f.getOrNull(7)?.trim().equals("true", ignoreCase = true),
                ),
            )
        }
        return Parsed(rows, invalid, errors, hasBudgets = columns >= WITH_BUDGET, hasInvestments = columns == HEADER.size)
    }
}
