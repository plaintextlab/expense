package app.simpleexpense.domain

import java.time.LocalDate
import java.time.format.DateTimeParseException

/** Names and retention for backup files; pure so it can be tested without a device. */
object BackupFiles {
    const val KEEP_DAYS = 14

    private const val EXPENSES_PREFIX = "expense-backup-"
    private const val CATEGORIES_PREFIX = "expense-categories-"
    private const val CARDS_PREFIX = "expense-cards-"
    private const val INCOME_PREFIX = "expense-income-"
    private const val SUFFIX = ".csv"

    fun expensesName(day: LocalDate) = "$EXPENSES_PREFIX$day$SUFFIX"
    fun categoriesName(day: LocalDate) = "$CATEGORIES_PREFIX$day$SUFFIX"
    fun cardsName(day: LocalDate) = "$CARDS_PREFIX$day$SUFFIX"
    fun incomeName(day: LocalDate) = "$INCOME_PREFIX$day$SUFFIX"

    /** The date in one of our backup file names, or null for any other file. */
    fun dateOf(name: String): LocalDate? {
        val prefix = listOf(EXPENSES_PREFIX, CATEGORIES_PREFIX, CARDS_PREFIX, INCOME_PREFIX).firstOrNull { name.startsWith(it) } ?: return null
        if (!name.endsWith(SUFFIX)) return null
        return try {
            LocalDate.parse(name.removePrefix(prefix).removeSuffix(SUFFIX))
        } catch (e: DateTimeParseException) {
            null
        }
    }

    /** Our backup files older than the newest [KEEP_DAYS] days that have one. Other files are never listed. */
    fun toDelete(names: List<String>, today: LocalDate): List<String> {
        val dated = names.mapNotNull { n -> dateOf(n)?.let { n to it } }
        val keep = dated.map { it.second }.filter { !it.isAfter(today) }.distinct().sortedDescending().take(KEEP_DAYS).toSet()
        return dated.filter { it.second !in keep }.map { it.first }
    }
}
