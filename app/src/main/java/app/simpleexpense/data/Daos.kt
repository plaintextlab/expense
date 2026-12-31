package app.simpleexpense.data

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

@Dao
interface CategoryDao {
    /** All categories, archived included (history needs them). */
    @Query("SELECT * FROM category ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<Category>>

    @Query("SELECT * FROM category ORDER BY sortOrder, id")
    suspend fun getAll(): List<Category>

    @Query("SELECT * FROM category WHERE code = :code COLLATE NOCASE LIMIT 1")
    suspend fun findByCode(code: String): Category?

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM category")
    suspend fun maxSortOrder(): Int

    @Insert
    suspend fun insert(category: Category): Long

    @Insert
    suspend fun insertAll(categories: List<Category>): List<Long>

    @Update
    suspend fun update(category: Category)

    @Delete
    suspend fun delete(category: Category)

    @Query("UPDATE category SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun setSortOrder(id: Long, sortOrder: Int)

    @Query("UPDATE category SET color = :color WHERE id = :id")
    suspend fun setColor(id: Long, color: Int?)

    @Query("SELECT COUNT(*) FROM expense WHERE categoryId = :categoryId")
    suspend fun expenseCount(categoryId: Long): Int

    /** Writes sortOrder 0..n-1 in the given order. */
    @Transaction
    suspend fun reorder(idsInOrder: List<Long>) {
        idsInOrder.forEachIndexed { index, id -> setSortOrder(id, index) }
    }

    @Query("UPDATE expense SET categoryId = :toId WHERE categoryId = :fromId")
    suspend fun moveExpenses(fromId: Long, toId: Long): Int

    /** Moves every entry of [from] into [into] and deletes [from]. @return entries moved. */
    @Transaction
    suspend fun merge(from: Category, into: Category): Int {
        val moved = moveExpenses(from.id, into.id)
        delete(from)
        return moved
    }

    /**
     * Deletes the category if nothing references it, otherwise archives it.
     * @return true if it was deleted, false if archived.
     */
    @Transaction
    suspend fun deleteOrArchive(category: Category): Boolean {
        return if (expenseCount(category.id) == 0) {
            delete(category)
            true
        } else {
            update(category.copy(archived = true))
            false
        }
    }
}

@Dao
interface ExpenseDao {
    /** Inclusive range, newest first. */
    @Query(
        "SELECT * FROM expense WHERE date BETWEEN :start AND :endInclusive " +
            "ORDER BY date DESC, createdAt DESC, id DESC",
    )
    fun observeRange(start: LocalDate, endInclusive: LocalDate): Flow<List<Expense>>

    @Query("SELECT * FROM expense ORDER BY date, createdAt, id")
    suspend fun getAll(): List<Expense>

    /**
     * One row per day that has entries: the counted total and the excluded (transfer) total.
     * Aggregated in SQLite, so the overview never loads individual entries for months of data.
     */
    @Query(
        "SELECT e.date AS date, " +
            "SUM(CASE WHEN c.excludeFromTotals = 0 THEN e.amountPaise ELSE 0 END) AS countedPaise, " +
            "SUM(CASE WHEN c.excludeFromTotals = 1 THEN e.amountPaise ELSE 0 END) AS excludedPaise, " +
            "SUM(CASE WHEN e.cardId IS NOT NULL THEN e.amountPaise ELSE 0 END) AS cardPaise " +
            "FROM expense e JOIN category c ON c.id = e.categoryId " +
            "WHERE e.date BETWEEN :start AND :endInclusive GROUP BY e.date",
    )
    fun observeDailyTotals(start: LocalDate, endInclusive: LocalDate): Flow<List<DayTotal>>

    /** The biggest counted entries in a range (transfers left out), largest first. */
    @Query(
        "SELECT e.* FROM expense e JOIN category c ON c.id = e.categoryId " +
            "WHERE c.excludeFromTotals = 0 AND e.date BETWEEN :start AND :endInclusive " +
            "ORDER BY e.amountPaise DESC, e.date DESC, e.id DESC LIMIT :limit",
    )
    fun observeTopExpenses(start: LocalDate, endInclusive: LocalDate, limit: Int): Flow<List<Expense>>

    /** Counted spending per category in a range, largest first. */
    @Query(
        "SELECT e.categoryId AS categoryId, SUM(e.amountPaise) AS paise, COUNT(*) AS entries " +
            "FROM expense e JOIN category c ON c.id = e.categoryId " +
            "WHERE c.excludeFromTotals = 0 AND e.date BETWEEN :start AND :endInclusive " +
            "GROUP BY e.categoryId ORDER BY paise DESC LIMIT :limit",
    )
    fun observeTopCategories(start: LocalDate, endInclusive: LocalDate, limit: Int): Flow<List<CategoryTotal>>

    /** One category's entries in an inclusive range, newest first. */
    @Query(
        "SELECT * FROM expense WHERE categoryId = :categoryId AND date BETWEEN :start AND :endInclusive " +
            "ORDER BY date DESC, createdAt DESC, id DESC",
    )
    fun observeCategoryExpenses(categoryId: Long, start: LocalDate, endInclusive: LocalDate): Flow<List<Expense>>

    /** Past descriptions per category with how often and how recently they were used, for suggestions. */
    @Query(
        "SELECT description, categoryId, COUNT(*) AS uses, MAX(createdAt) AS lastUsed FROM expense " +
            "WHERE description != '' GROUP BY description, categoryId",
    )
    fun observeDescriptionCounts(): Flow<List<DescriptionCount>>

    @Query("SELECT categoryId, COUNT(*) AS uses FROM expense GROUP BY categoryId")
    fun observeCategoryUsage(): Flow<List<CategoryUse>>

    /** One card's purchases in an inclusive range (a billing cycle), newest first. */
    @Query(
        "SELECT * FROM expense WHERE cardId = :cardId AND date BETWEEN :start AND :endInclusive " +
            "ORDER BY date DESC, createdAt DESC, id DESC",
    )
    fun observeCardExpenses(cardId: Long, start: LocalDate, endInclusive: LocalDate): Flow<List<Expense>>

    /** Per card, per day purchase totals: enough to total any billing cycle in the range. */
    @Query(
        "SELECT cardId, date, SUM(amountPaise) AS paise FROM expense " +
            "WHERE cardId IS NOT NULL AND date BETWEEN :start AND :endInclusive GROUP BY cardId, date",
    )
    fun observeCardDayTotals(start: LocalDate, endInclusive: LocalDate): Flow<List<CardDayTotal>>

    /** Per card, per day bill payments made to it. */
    @Query(
        "SELECT paysCardId AS cardId, date, SUM(amountPaise) AS paise FROM expense " +
            "WHERE paysCardId IS NOT NULL AND date BETWEEN :start AND :endInclusive GROUP BY paysCardId, date",
    )
    fun observeCardPaymentDayTotals(start: LocalDate, endInclusive: LocalDate): Flow<List<CardDayTotal>>

    @Query(
        "SELECT paysCardId AS cardId, date, SUM(amountPaise) AS paise FROM expense " +
            "WHERE paysCardId IS NOT NULL AND date BETWEEN :start AND :endInclusive GROUP BY paysCardId, date",
    )
    suspend fun cardPaymentDayTotals(start: LocalDate, endInclusive: LocalDate): List<CardDayTotal>

    @Query(
        "SELECT cardId, date, SUM(amountPaise) AS paise FROM expense " +
            "WHERE cardId IS NOT NULL AND date BETWEEN :start AND :endInclusive GROUP BY cardId, date",
    )
    suspend fun cardDayTotals(start: LocalDate, endInclusive: LocalDate): List<CardDayTotal>

    /** Sum in paise over an inclusive range, leaving out categories excluded from totals. */
    @Query(
        "SELECT COALESCE(SUM(e.amountPaise), 0) FROM expense e JOIN category c ON c.id = e.categoryId " +
            "WHERE c.excludeFromTotals = 0 AND e.date BETWEEN :start AND :endInclusive",
    )
    suspend fun countedTotal(start: LocalDate, endInclusive: LocalDate): Long

    /** Put into investments over an inclusive range. */
    @Query(
        "SELECT COALESCE(SUM(e.amountPaise), 0) FROM expense e JOIN category c ON c.id = e.categoryId " +
            "WHERE c.isInvestment = 1 AND e.date BETWEEN :start AND :endInclusive",
    )
    fun observeInvested(start: LocalDate, endInclusive: LocalDate): Flow<Long>

    /** Every investment entry, newest first. */
    @Query(
        "SELECT e.* FROM expense e JOIN category c ON c.id = e.categoryId WHERE c.isInvestment = 1 " +
            "ORDER BY e.date DESC, e.createdAt DESC, e.id DESC",
    )
    fun observeInvestments(): Flow<List<Expense>>

    @Query("SELECT * FROM expense WHERE id = :id")
    suspend fun get(id: Long): Expense?

    @Insert
    suspend fun insert(expense: Expense): Long

    @Insert
    suspend fun insertAll(expenses: List<Expense>)

    @Update
    suspend fun update(expense: Expense)

    @Delete
    suspend fun delete(expense: Expense)
}

@Dao
interface IncomeDao {
    /** Inclusive range, newest first. */
    @Query("SELECT * FROM income WHERE date BETWEEN :start AND :endInclusive ORDER BY date DESC, createdAt DESC, id DESC")
    fun observeRange(start: LocalDate, endInclusive: LocalDate): Flow<List<Income>>

    /** The most recent entries, newest first. */
    @Query("SELECT * FROM income ORDER BY date DESC, createdAt DESC, id DESC LIMIT :limit")
    fun observeRecent(limit: Int): Flow<List<Income>>

    /** The latest salary on or before [date]: it decides when the current pay period started. */
    @Query("SELECT MAX(date) FROM income WHERE isSalary = 1 AND date <= :date")
    fun observeLastSalary(date: LocalDate): Flow<LocalDate?>

    @Query("SELECT MAX(date) FROM income WHERE isSalary = 1 AND date <= :date")
    suspend fun lastSalary(date: LocalDate): LocalDate?

    @Query("SELECT * FROM income ORDER BY date, createdAt, id")
    suspend fun getAll(): List<Income>

    @Insert
    suspend fun insert(income: Income): Long

    @Insert
    suspend fun insertAll(list: List<Income>)

    @Update
    suspend fun update(income: Income)

    @Delete
    suspend fun delete(income: Income)

    @Query("DELETE FROM income WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface CardDao {
    /** All cards, archived included (history needs them). */
    @Query("SELECT * FROM card ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<Card>>

    @Query("SELECT * FROM card ORDER BY sortOrder, id")
    suspend fun getAll(): List<Card>

    @Query("SELECT COALESCE(MAX(sortOrder), -1) FROM card")
    suspend fun maxSortOrder(): Int

    @Insert
    suspend fun insert(card: Card): Long

    @Update
    suspend fun update(card: Card)

    @Delete
    suspend fun delete(card: Card)

    @Query("SELECT COUNT(*) FROM expense WHERE cardId = :cardId OR paysCardId = :cardId")
    suspend fun expenseCount(cardId: Long): Int

    /** Deletes an unused card, otherwise archives it. @return true if deleted. */
    @Transaction
    suspend fun deleteOrArchive(card: Card): Boolean {
        return if (expenseCount(card.id) == 0) {
            delete(card)
            true
        } else {
            update(card.copy(archived = true))
            false
        }
    }
}
