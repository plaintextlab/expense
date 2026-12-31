package app.simpleexpense.data

import androidx.room.withTransaction
import app.simpleexpense.domain.CardCsv
import app.simpleexpense.domain.CategoryColors
import app.simpleexpense.domain.CategoryCsv
import app.simpleexpense.domain.ImportKind
import app.simpleexpense.domain.Csv
import app.simpleexpense.domain.CsvImport
import app.simpleexpense.domain.CsvRow
import app.simpleexpense.domain.ImportResult
import app.simpleexpense.domain.Period
import app.simpleexpense.domain.DescriptionUse
import app.simpleexpense.domain.Suggestions
import kotlinx.coroutines.Dispatchers
import app.simpleexpense.domain.Billing
import app.simpleexpense.domain.CardStatus
import app.simpleexpense.domain.Cycle
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import app.simpleexpense.domain.IncomeCsv
import app.simpleexpense.domain.IncomeRow
import app.simpleexpense.domain.PayPeriod
import java.time.LocalDate

class ExpenseRepository(
    private val db: AppDatabase,
    private val pay: PaySettings,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val categories = db.categoryDao()
    private val expenses = db.expenseDao()
    private val cards = db.cardDao()
    private val incomes = db.incomeDao()

    // ---- pay period: from the salary day (or the last salary received) to the next ----

    val salaryDay: StateFlow<Int> get() = pay.salaryDay

    fun setSalaryDay(day: Int) = pay.setSalaryDay(day)

    /** The pay period containing [today], kept live as the salary day or salary entries change. */
    fun observePayPeriod(today: LocalDate): Flow<PayPeriod> =
        combine(pay.salaryDay, incomes.observeLastSalary(today)) { day, last -> PayPeriod.current(today, day, last) }
            .distinctUntilChanged()

    suspend fun payPeriod(today: LocalDate): PayPeriod = PayPeriod.current(today, pay.salaryDay.value, incomes.lastSalary(today))

    /** Counted spending per category over a range, for the ring and budgets: every category, largest first. */
    fun observeCategoryTotals(start: LocalDate, endInclusive: LocalDate): Flow<List<CategoryTotal>> =
        expenses.observeTopCategories(start, endInclusive, Int.MAX_VALUE)

    suspend fun countedTotal(start: LocalDate, endInclusive: LocalDate): Long = expenses.countedTotal(start, endInclusive)

    // ---- investments: only what was put in, kept out of every spending total ----

    fun observeInvested(start: LocalDate, endInclusive: LocalDate): Flow<Long> = expenses.observeInvested(start, endInclusive)

    fun observeInvestments(): Flow<List<Expense>> = expenses.observeInvestments()

    // ---- income ----

    fun observeIncome(start: LocalDate, endInclusive: LocalDate): Flow<List<Income>> = incomes.observeRange(start, endInclusive)

    fun observeRecentIncome(limit: Int): Flow<List<Income>> = incomes.observeRecent(limit)

    suspend fun addIncome(date: LocalDate, amountPaise: Long, description: String, isSalary: Boolean): Long {
        require(amountPaise > 0) { "Amount must be positive" }
        return incomes.insert(Income(date = date, amountPaise = amountPaise, description = description.trim(), isSalary = isSalary, createdAt = clock()))
    }

    suspend fun updateIncome(income: Income) {
        require(income.amountPaise > 0) { "Amount must be positive" }
        incomes.update(income.copy(description = income.description.trim()))
    }

    suspend fun deleteIncome(income: Income) = incomes.delete(income)

    suspend fun deleteIncomeById(id: Long) = incomes.deleteById(id)

    /** Re-inserts a deleted income entry with its original id (for Undo). */
    suspend fun restoreIncome(income: Income) {
        incomes.insert(income)
    }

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

    fun observeTopExpenses(start: LocalDate, endInclusive: LocalDate, limit: Int): Flow<List<Expense>> =
        expenses.observeTopExpenses(start, endInclusive, limit)

    fun observeCategoryExpenses(categoryId: Long, start: LocalDate, endInclusive: LocalDate): Flow<List<Expense>> =
        expenses.observeCategoryExpenses(categoryId, start, endInclusive)

    /** Period total with excluded categories left out, same rule as History. */
    suspend fun countedTotal(period: Period): Long = expenses.countedTotal(period.start, period.endInclusive)

    // ---- credit cards ----

    fun observeCards(): Flow<List<Card>> = cards.observeAll()

    /** Every card's last statement and unbilled amount as of [today], kept live. */
    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeCardStatuses(today: LocalDate): Flow<List<CardStatus>> =
        // The range depends on the cards' opening dates, so re-query when the cards change.
        cards.observeAll().flatMapLatest { list ->
            val (start, end) = Billing.rangeFor(today, list)
            combine(expenses.observeCardDayTotals(start, end), expenses.observeCardPaymentDayTotals(start, end)) { bought, paid ->
                list.map { Billing.status(it, bought, paid, today) }
            }
        }

    suspend fun cardStatuses(today: LocalDate): List<CardStatus> {
        val list = cards.getAll()
        val (start, end) = Billing.rangeFor(today, list)
        val bought = expenses.cardDayTotals(start, end)
        val paid = expenses.cardPaymentDayTotals(start, end)
        return list.map { Billing.status(it, bought, paid, today) }
    }

    fun observeCardExpenses(cardId: Long, cycle: Cycle): Flow<List<Expense>> =
        expenses.observeCardExpenses(cardId, cycle.start, cycle.end)

    /** Where card bill payments go: the CC category if there is one, else the first excluded one that isn't an investment. */
    suspend fun billCategory(): Category? {
        val active = categories.getAll().filter { !it.archived }
        return active.firstOrNull { it.code == "CC" && it.excludeFromTotals } ?: active.firstOrNull { it.excludeFromTotals && !it.isInvestment }
    }

    /** Logs a bill payment to [card] from the bank, in the bill category. Returns it, or null if no such category. */
    suspend fun recordCardPayment(card: Card, date: LocalDate, amountPaise: Long): Expense? {
        val category = billCategory() ?: return null
        val id = addExpense(date, amountPaise, "${card.name} bill", category.id, paysCardId = card.id)
        return expenses.get(id)
    }

    /**
     * The card for a purchase ticked "Credit card" on [date] with none chosen: the first active one,
     * or, for someone who never set one up, a new card that keeps a running total.
     */
    suspend fun defaultCard(date: LocalDate): Long = db.withTransaction {
        val all = cards.getAll()
        val active = all.firstOrNull { !it.archived }
        val old = all.firstOrNull { it.name.equals(DEFAULT_CARD_NAME, ignoreCase = true) }
        when {
            active != null -> active.id
            old != null -> {
                cards.update(old.copy(archived = false))
                old.id
            }
            else -> addCard(Card(name = DEFAULT_CARD_NAME, statementDay = 31, openingDate = Billing.runningFrom(date)))
        }
    }

    suspend fun addCard(card: Card): Long = cards.insert(card.copy(id = 0, name = card.name.trim(), sortOrder = cards.maxSortOrder() + 1))

    suspend fun updateCard(card: Card) = cards.update(card.copy(name = card.name.trim()))

    /** @return true if deleted, false if archived because purchases use it. */
    suspend fun deleteOrArchiveCard(card: Card): Boolean = cards.deleteOrArchive(card)

    suspend fun addExpense(date: LocalDate, amountPaise: Long, description: String, categoryId: Long, cardId: Long? = null, paysCardId: Long? = null): Long {
        require(amountPaise > 0) { "Amount must be positive" }
        return expenses.insert(
            Expense(
                date = date,
                amountPaise = amountPaise,
                description = description.trim(),
                categoryId = categoryId,
                createdAt = clock(),
                cardId = cardId,
                paysCardId = paysCardId,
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

    // ---- category colours: every category has its own, and no two are ever the same ----

    /** Gives a colour to every category without one; needed after an update from before colours. */
    suspend fun ensureColors() = db.withTransaction { fillColors() }

    /** Fills in missing colours and separates shared ones. [keep] have first say in keeping theirs. */
    private suspend fun fillColors(keep: Set<Long> = emptySet()) {
        val order = compareByDescending<Category> { it.id in keep }.thenBy { it.archived }.thenBy { it.excludeFromTotals }.thenBy { it.sortOrder }
        CategoryColors.missing(categories.getAll().sortedWith(order)).forEach { (id, color) -> categories.setColor(id, color) }
    }

    /** Gives [id] this colour; a category that already has it takes [id]'s old one in exchange. */
    private suspend fun giveColor(id: Long, color: Int) {
        val all = categories.getAll()
        val old = all.first { it.id == id }.color
        all.firstOrNull { it.id != id && it.color == color }?.let { categories.setColor(it.id, old) }
        categories.setColor(id, color)
    }

    /** [color] null picks a free one. */
    suspend fun addCategory(code: String, name: String, excludeFromTotals: Boolean, budgetPaise: Long? = null, color: Int? = null, isInvestment: Boolean = false): Long =
        db.withTransaction {
            val id = categories.insert(
                Category(
                    code = normalizeCode(code),
                    name = name.trim(),
                    excludeFromTotals = excludeFromTotals || isInvestment,
                    isInvestment = isInvestment,
                    sortOrder = categories.maxSortOrder() + 1,
                    budgetPaise = budgetPaise,
                ),
            )
            fillColors()
            if (color != null) giveColor(id, color)
            id
        }

    /** Moves every entry of [from] into [into], then deletes [from]. @return how many entries moved. */
    suspend fun mergeCategory(from: Category, into: Category): Int = categories.merge(from, into)

    /** Saves a category. If its new colour belongs to another category, the two swap. */
    suspend fun updateCategory(category: Category) = db.withTransaction {
        val old = categories.getAll().firstOrNull { it.id == category.id }?.color
        categories.update(category.copy(code = normalizeCode(category.code), name = category.name.trim(), color = old))
        if (category.color != null && category.color != old) giveColor(category.id, category.color)
    }

    suspend fun reorderCategories(idsInOrder: List<Long>) = categories.reorder(idsInOrder)

    /** @return true if deleted, false if it had expenses and was archived instead. */
    suspend fun deleteOrArchiveCategory(category: Category): Boolean = categories.deleteOrArchive(category)

    suspend fun expenseCount(categoryId: Long): Int = categories.expenseCount(categoryId)

    /** @return the CSV text and the number of entries in it. */
    suspend fun exportCsv(): Pair<String, Int> {
        val byId = categories.getAll().associateBy { it.id }
        val cardName = cards.getAll().associate { it.id to it.name }
        val rows = expenses.getAll().map { e ->
            CsvRow(e.date, e.amountPaise, e.description, byId.getValue(e.categoryId).code, e.cardId?.let(cardName::get).orEmpty(), e.paysCardId?.let(cardName::get).orEmpty())
        }
        return Csv.export(rows) to rows.size
    }

    /** The backup's categories file: names, flags, order and archiving for every category. */
    suspend fun exportCategoriesCsv(): String = CategoryCsv.export(categories.getAll())

    /** The backup's cards file: names and billing days. */
    suspend fun exportCardsCsv(): String = CardCsv.export(cards.getAll())

    /** The backup's income file. */
    suspend fun exportIncomeCsv(): String = IncomeCsv.export(incomes.getAll())

    /**
     * Imports either kind of file: an expenses CSV, or a backup's categories file (recognised by
     * its header). Categories are matched by code; existing ones get the file's name, flags and
     * order, unknown ones are created. Nothing is deleted.
     */
    suspend fun importCsv(text: String): ImportResult {
        val records = runCatching { Csv.parse(text) }.getOrNull()
        return when {
            records != null && CategoryCsv.isCategoryFile(records) -> importCategories(CategoryCsv.parse(records))
            records != null && CardCsv.isCardFile(records) -> importCards(CardCsv.parse(records))
            records != null && IncomeCsv.isIncomeFile(records) -> importIncome(IncomeCsv.parse(records))
            else -> importExpenses(text)
        }
    }

    private suspend fun importCategories(parsed: CategoryCsv.Parsed): ImportResult = db.withTransaction {
        val byCode = categories.getAll().associateBy { it.code.uppercase() }
        var added = 0
        var updated = 0
        val newCodes = mutableListOf<String>()
        val withColor = mutableSetOf<Long>()
        for (r in parsed.rows) {
            val existing = byCode[r.code]
            if (existing == null) {
                val id = categories.insert(
                    Category(
                        code = r.code, name = r.name, excludeFromTotals = r.excludeFromTotals || r.isInvestment, sortOrder = r.sortOrder, archived = r.archived,
                        budgetPaise = r.budgetPaise, color = r.color, isInvestment = r.isInvestment,
                    ),
                )
                if (r.color != null) withColor.add(id)
                added++
                newCodes.add(r.code)
            } else {
                val investment = if (parsed.hasInvestments) r.isInvestment else existing.isInvestment
                val restored = existing.copy(
                    name = r.name, excludeFromTotals = r.excludeFromTotals || investment, isInvestment = investment, sortOrder = r.sortOrder, archived = r.archived,
                    // A file from before budgets says nothing about them: keep what is set.
                    budgetPaise = if (parsed.hasBudgets) r.budgetPaise else existing.budgetPaise,
                    color = r.color ?: existing.color,
                )
                if (r.color != null) withColor.add(existing.id)
                if (restored != existing) {
                    categories.update(restored)
                    updated++
                }
            }
        }
        // The file's colours win; anything else that had one of them gets another.
        fillColors(keep = withColor)
        ImportResult(
            imported = added,
            skipped = parsed.rows.size - added - updated,
            invalid = parsed.invalid,
            newCategories = newCodes,
            errors = parsed.errors,
            kind = ImportKind.CATEGORIES,
            updated = updated,
        )
    }

    private suspend fun importCards(parsed: CardCsv.Parsed): ImportResult = db.withTransaction {
        val byName = cards.getAll().associateBy { it.name.lowercase() }
        var added = 0
        var updated = 0
        for (r in parsed.rows) {
            val existing = byName[r.name.lowercase()]
            if (existing == null) {
                cards.insert(
                    Card(
                        name = r.name, statementDay = r.statementDay, dueDay = r.dueDay, sortOrder = r.sortOrder, archived = r.archived,
                        openingBalancePaise = r.openingBalancePaise, openingDate = r.openingDate,
                    ),
                )
                added++
            } else {
                val restored = existing.copy(
                    statementDay = r.statementDay, dueDay = r.dueDay, sortOrder = r.sortOrder, archived = r.archived,
                    openingBalancePaise = r.openingBalancePaise, openingDate = r.openingDate,
                )
                if (restored != existing) {
                    cards.update(restored)
                    updated++
                }
            }
        }
        ImportResult(
            imported = added,
            skipped = parsed.rows.size - added - updated,
            invalid = parsed.invalid,
            newCategories = emptyList(),
            errors = parsed.errors,
            kind = ImportKind.CARDS,
            updated = updated,
        )
    }

    private suspend fun importIncome(parsed: IncomeCsv.Parsed): ImportResult = db.withTransaction {
        val existing = incomes.getAll().map { IncomeRow(it.date, it.amountPaise, it.description, it.isSalary) }
        val fresh = IncomeCsv.newRows(parsed.rows, existing)
        val now = clock()
        incomes.insertAll(fresh.map { Income(date = it.date, amountPaise = it.amountPaise, description = it.description, isSalary = it.isSalary, createdAt = now) })
        ImportResult(
            imported = fresh.size,
            skipped = parsed.rows.size - fresh.size,
            invalid = parsed.invalid,
            newCategories = emptyList(),
            errors = parsed.errors,
            kind = ImportKind.INCOME,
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
        fillColors()
        // Card names: an unknown one is added with a month-end statement day (edit it in Settings).
        // A bare "card" / "yes" (from v0.1.10, before cards had names) goes to the first card.
        val existingCards = cards.getAll()
        val cardIdByName = existingCards.associate { it.name.lowercase() to it.id }.toMutableMap()
        val newCards = mutableListOf<String>()
        var nextCardSort = cards.maxSortOrder() + 1
        suspend fun cardFor(value: String): Long? {
            if (value.isBlank()) return null
            cardIdByName[value.lowercase()]?.let { return it }
            val name = if (Csv.isCardValue(value)) {
                existingCards.firstOrNull { !it.archived }?.let { return it.id }
                DEFAULT_CARD_NAME
            } else {
                value.trim()
            }
            cardIdByName[name.lowercase()]?.let { return it }
            val id = cards.insert(Card(name = name, statementDay = 31, sortOrder = nextCardSort++))
            cardIdByName[name.lowercase()] = id
            newCards.add(name)
            return id
        }
        val now = clock()
        val cardIds = plan.toInsert.map { cardFor(it.card) }
        // A payment names its card plainly; v0.1.10's bare "card" values never appear here.
        val paysIds = plan.toInsert.map { row -> row.paysCard.takeIf { it.isNotBlank() }?.let { cardFor(it) } }
        expenses.insertAll(
            plan.toInsert.mapIndexed { i, row ->
                Expense(
                    date = row.date,
                    amountPaise = row.amountPaise,
                    description = row.description,
                    categoryId = idByCode.getValue(row.categoryCode.uppercase()),
                    createdAt = now,
                    cardId = cardIds[i],
                    paysCardId = paysIds[i],
                )
            },
        )
        plan.result.copy(newCards = newCards)
    }

    companion object {
        const val DEFAULT_CARD_NAME = "Credit card"

        fun normalizeCode(code: String): String = code.trim().uppercase()
    }
}
