package app.simpleexpense.data

import androidx.room.withTransaction
import app.simpleexpense.domain.CategoryCsv
import app.simpleexpense.domain.Csv
import app.simpleexpense.domain.CsvImport
import app.simpleexpense.domain.CsvRow
import app.simpleexpense.domain.ImportResult
import app.simpleexpense.domain.Period
import app.simpleexpense.domain.DescriptionUse
import app.simpleexpense.domain.Suggestions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.LocalDate

class ExpenseRepository(
    private val db: AppDatabase,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val categories = db.categoryDao()
    private val expenses = db.expenseDao()

    fun observeCategories(): Flow<List<Category>> = categories.observeAll()

    suspend fun getExpense(id: Long): Expense? = expenses.get(id)

    fun observeExpenses(start: LocalDate, endInclusive: LocalDate): Flow<List<Expense>> =
        expenses.observeRange(start, endInclusive)

    /** Entries per category, so the category search can put the ones used most on top. */
    fun observeCategoryUsage(): Flow<Map<Long, Int>> =
        expenses.observeCategoryUsage().map { list -> list.associate { it.categoryId to it.uses } }

    /** Past descriptions, one per text, for suggestions while typing. */
    fun observeDescriptionUses(): Flow<List<DescriptionUse>> =
        expenses.observeDescriptionCounts().map(Suggestions::descriptionUses).flowOn(Dispatchers.Default)

    fun observeDailyTotals(start: LocalDate, endInclusive: LocalDate): Flow<List<DayTotal>> =
        expenses.observeDailyTotals(start, endInclusive)

    /** Period total with excluded categories left out, same rule as History. */
    suspend fun countedTotal(period: Period): Long = expenses.countedTotal(period.start, period.endInclusive)

    /** Card purchases in an inclusive date range, newest first. */
    fun observeCardExpenses(start: LocalDate, endInclusive: LocalDate): Flow<List<Expense>> =
        expenses.observeCardExpenses(start, endInclusive)

    suspend fun cardTotal(period: Period): Long = expenses.cardTotal(period.start, period.endInclusive)

    suspend fun addExpense(date: LocalDate, amountPaise: Long, description: String, categoryId: Long, paidByCard: Boolean = false): Long {
        require(amountPaise > 0) { "Amount must be positive" }
        return expenses.insert(
            Expense(
                date = date,
                amountPaise = amountPaise,
                description = description.trim(),
                categoryId = categoryId,
                createdAt = clock(),
                paidByCard = paidByCard,
            ),
        )
    }

    suspend fun updateExpense(expense: Expense) {
        require(expense.amountPaise > 0) { "Amount must be positive" }
        expenses.update(expense.copy(description = expense.description.trim()))
    }

    suspend fun deleteExpense(expense: Expense) = expenses.delete(expense)

    /** Re-inserts a deleted expense with its original id (for Undo). */
    suspend fun restoreExpense(expense: Expense) {
        expenses.insert(expense)
    }

    suspend fun addCategory(code: String, name: String, excludeFromTotals: Boolean): Long =
        db.withTransaction {
            categories.insert(
                Category(
                    code = normalizeCode(code),
                    name = name.trim(),
                    excludeFromTotals = excludeFromTotals,
                    sortOrder = categories.maxSortOrder() + 1,
                ),
            )
        }

    suspend fun updateCategory(category: Category) =
        categories.update(category.copy(code = normalizeCode(category.code), name = category.name.trim()))

    suspend fun reorderCategories(idsInOrder: List<Long>) = categories.reorder(idsInOrder)

    /** @return true if deleted, false if it had expenses and was archived instead. */
    suspend fun deleteOrArchiveCategory(category: Category): Boolean = categories.deleteOrArchive(category)

    suspend fun expenseCount(categoryId: Long): Int = categories.expenseCount(categoryId)

    /** @return the CSV text and the number of entries in it. */
    suspend fun exportCsv(): Pair<String, Int> {
        val byId = categories.getAll().associateBy { it.id }
        val rows = expenses.getAll().map { e ->
            CsvRow(e.date, e.amountPaise, e.description, byId.getValue(e.categoryId).code, e.paidByCard)
        }
        return Csv.export(rows) to rows.size
    }

    /** The backup's categories file: names, flags, order and archiving for every category. */
    suspend fun exportCategoriesCsv(): String = CategoryCsv.export(categories.getAll())

    /**
     * Imports either kind of file: an expenses CSV, or a backup's categories file (recognised by
     * its header). Categories are matched by code; existing ones get the file's name, flags and
     * order, unknown ones are created. Nothing is deleted.
     */
    suspend fun importCsv(text: String): ImportResult {
        val records = runCatching { Csv.parse(text) }.getOrNull()
        return if (records != null && CategoryCsv.isCategoryFile(records)) importCategories(CategoryCsv.parse(records)) else importExpenses(text)
    }

    private suspend fun importCategories(parsed: CategoryCsv.Parsed): ImportResult = db.withTransaction {
        val byCode = categories.getAll().associateBy { it.code.uppercase() }
        var added = 0
        var updated = 0
        val newCodes = mutableListOf<String>()
        for (r in parsed.rows) {
            val existing = byCode[r.code]
            if (existing == null) {
                categories.insert(Category(code = r.code, name = r.name, excludeFromTotals = r.excludeFromTotals, sortOrder = r.sortOrder, archived = r.archived))
                added++
                newCodes.add(r.code)
            } else {
                val restored = existing.copy(name = r.name, excludeFromTotals = r.excludeFromTotals, sortOrder = r.sortOrder, archived = r.archived)
                if (restored != existing) {
                    categories.update(restored)
                    updated++
                }
            }
        }
        ImportResult(
            imported = added,
            skipped = parsed.rows.size - added - updated,
            invalid = parsed.invalid,
            newCategories = newCodes,
            errors = parsed.errors,
            categoriesFile = true,
            updated = updated,
        )
    }

    private suspend fun importExpenses(text: String): ImportResult = db.withTransaction {
        val existingCategories = categories.getAll()
        val byId = existingCategories.associateBy { it.id }
        val existingRows = expenses.getAll().map { e ->
            CsvRow(e.date, e.amountPaise, e.description, byId.getValue(e.categoryId).code)
        }
        val plan = CsvImport.plan(text, existingRows, existingCategories.map { it.code })

        val idByCode = existingCategories.associate { it.code.uppercase() to it.id }.toMutableMap()
        var nextSort = categories.maxSortOrder() + 1
        for (code in plan.newCategoryCodes) {
            idByCode[code] = categories.insert(Category(code = code, name = code, sortOrder = nextSort++))
        }
        val now = clock()
        expenses.insertAll(
            plan.toInsert.map { row ->
                Expense(
                    date = row.date,
                    amountPaise = row.amountPaise,
                    description = row.description,
                    categoryId = idByCode.getValue(row.categoryCode.uppercase()),
                    createdAt = now,
                    paidByCard = row.paidByCard,
                )
            },
        )
        plan.result
    }

    companion object {
        fun normalizeCode(code: String): String = code.trim().uppercase()
    }
}
