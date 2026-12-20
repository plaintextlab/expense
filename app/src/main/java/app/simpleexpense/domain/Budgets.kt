package app.simpleexpense.domain

import app.simpleexpense.data.Category
import app.simpleexpense.data.CategoryTotal

/** One category's budget for the pay period and what has been spent against it. */
data class BudgetLine(val category: Category, val spentPaise: Long, val budgetPaise: Long) {
    /** What is left; negative when over budget. */
    val leftPaise: Long get() = budgetPaise - spentPaise
    val over: Boolean get() = spentPaise > budgetPaise
    /** Share of the budget used, 0 and up (above 1 when over), for a progress bar. */
    val used: Float get() = if (budgetPaise <= 0) 0f else spentPaise.toFloat() / budgetPaise
}

data class BudgetSummary(
    /** Over-budget categories first, then the most used. */
    val lines: List<BudgetLine>,
    val totalBudgetPaise: Long,
    /** Spent in categories that have a budget. */
    val budgetedSpentPaise: Long,
    /** Spent in counted categories without a budget. */
    val unbudgetedSpentPaise: Long,
) {
    val totalLeftPaise: Long get() = totalBudgetPaise - budgetedSpentPaise
    /** Sum of what is over, per category: overspending in one isn't hidden by room in another. */
    val overPaise: Long get() = lines.filter { it.over }.sumOf { -it.leftPaise }
}

object Budgets {
    /**
     * Budgets for the period from per-category totals. Categories excluded from totals (transfers)
     * and archived ones with no spending never get a line.
     */
    fun summarize(categories: List<Category>, totals: List<CategoryTotal>): BudgetSummary {
        val spent = totals.associate { it.categoryId to it.paise }
        val counted = categories.filter { !it.excludeFromTotals }
        val lines = counted
            .filter { (it.budgetPaise ?: 0) > 0 && (!it.archived || (spent[it.id] ?: 0) > 0) }
            .map { BudgetLine(it, spent[it.id] ?: 0, it.budgetPaise!!) }
            .sortedWith(compareByDescending<BudgetLine> { it.over }.thenByDescending { it.used }.thenBy { it.category.sortOrder })
        val budgetedIds = lines.map { it.category.id }.toSet()
        val countedIds = counted.map { it.id }.toSet()
        return BudgetSummary(
            lines = lines,
            totalBudgetPaise = lines.sumOf { it.budgetPaise },
            budgetedSpentPaise = lines.sumOf { it.spentPaise },
            unbudgetedSpentPaise = totals.filter { it.categoryId in countedIds && it.categoryId !in budgetedIds }.sumOf { it.paise },
        )
    }

    /** "₹1,800 left", "Nothing left", or "₹400 over". */
    fun status(leftPaise: Long): String = when {
        leftPaise > 0 -> "${Money.format(leftPaise)} left"
        leftPaise == 0L -> "Nothing left"
        else -> "${Money.format(-leftPaise)} over"
    }

    /** What can be spent per day for the rest of the period without going over; 0 when nothing is left. */
    fun perDay(leftPaise: Long, daysLeft: Long): Long = if (leftPaise <= 0 || daysLeft <= 0) 0 else leftPaise / daysLeft
}
