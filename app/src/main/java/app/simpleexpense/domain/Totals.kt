package app.simpleexpense.domain

import app.simpleexpense.data.Category
import app.simpleexpense.data.Expense
import java.time.LocalDate

data class CategoryShare(
    val category: Category,
    val amountPaise: Long,
    /** Share of the period total, 0..100. Null for excluded categories. */
    val percent: Double?,
)

data class DayGroup(
    val date: LocalDate,
    /** Excluded categories are not counted, same as the period total. */
    val subtotalPaise: Long,
    /** Newest first, as they come from the database. */
    val entries: List<Expense>,
)

data class PeriodSummary(
    /** Sum of every expense whose category is not excluded from totals. */
    val totalPaise: Long,
    /** Sum of transfers (cash withdrawals, card bills), shown separately. */
    val excludedPaise: Long,
    /** Counted categories by amount (largest first), then excluded categories by amount. */
    val breakdown: List<CategoryShare>,
    /** Newest day first. */
    val days: List<DayGroup>,
)

object Totals {

    fun summarize(expenses: List<Expense>, categories: List<Category>): PeriodSummary {
        val byId = categories.associateBy { it.id }
        fun excluded(e: Expense) = byId[e.categoryId]?.excludeFromTotals == true

        val (excludedList, countedList) = expenses.partition(::excluded)
        val total = countedList.sumOf { it.amountPaise }
        val excludedTotal = excludedList.sumOf { it.amountPaise }

        fun shares(list: List<Expense>, withPercent: Boolean) =
            list.groupBy { it.categoryId }
                .mapNotNull { (id, items) ->
                    val category = byId[id] ?: return@mapNotNull null
                    val amount = items.sumOf { it.amountPaise }
                    val percent = if (withPercent && total != 0L) amount * 100.0 / total else if (withPercent) 0.0 else null
                    CategoryShare(category, amount, percent)
                }
                .sortedWith(compareByDescending<CategoryShare> { it.amountPaise }.thenBy { it.category.sortOrder })

        val days = expenses.groupBy { it.date }
            .map { (date, items) ->
                DayGroup(
                    date = date,
                    subtotalPaise = items.filterNot(::excluded).sumOf { it.amountPaise },
                    entries = items.sortedWith(compareByDescending<Expense> { it.createdAt }.thenByDescending { it.id }),
                )
            }
            .sortedByDescending { it.date }

        return PeriodSummary(
            totalPaise = total,
            excludedPaise = excludedTotal,
            breakdown = shares(countedList, withPercent = true) + shares(excludedList, withPercent = false),
            days = days,
        )
    }
}
